package com.team14.re_view.service;

import com.team14.re_view.domain.AiImageStatus;
import com.team14.re_view.domain.Book;
import com.team14.re_view.domain.BookCalendar;
import com.team14.re_view.domain.BookReview;
import com.team14.re_view.domain.Member;
import com.team14.re_view.domain.ReadingStatus;
import com.team14.re_view.domain.UserBook;
import com.team14.re_view.dto.PublicUserBookResponse;
import com.team14.re_view.dto.UserBookCreateRequest;
import com.team14.re_view.dto.UserBookResponse;
import com.team14.re_view.dto.UserBookUpdateRequest;
import com.team14.re_view.exception.BookNotFoundException;
import com.team14.re_view.exception.BusinessException;
import com.team14.re_view.exception.ErrorCode;
import com.team14.re_view.repository.BookCalendarRepository;
import com.team14.re_view.repository.BookRepository;
import com.team14.re_view.repository.BookReviewRepository;
import com.team14.re_view.repository.MemberRepository;
import com.team14.re_view.repository.UserBookRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class UserBookService {
    private final UserBookRepository userBookRepository;
    private final BookReviewRepository bookReviewRepository;
    private final BookRepository bookRepository;
    private final MemberRepository memberRepository;
    // 캘린더는 이 서비스의 getOwnedUserBook을 쓰므로, 여기서는 서비스가 아닌 저장소를 직접 씀 (순환 참조 방지)
    private final BookCalendarRepository bookCalendarRepository;

    private final SupabaseCoverStorage coverStorage;
    private final SnsNotifier notifier;

    // 6.1 책 꽂기 (9.6.2)
    @Transactional
    public UserBookResponse create(Long memberId, UserBookCreateRequest request) {
        // 토큰은 유효하지만 회원이 없으면 4.4와 같이 401
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        Book book = request.bookId() != null
                ? bookRepository.findById(request.bookId())
                        .orElseThrow(BookNotFoundException::new)
                : findOrCreateBook(request.newBook());
        if (userBookRepository.findByMember_IdAndBook_Id(memberId, book.getId()).isPresent()) {
            throw new BusinessException(ErrorCode.DUPLICATE_USER_BOOK);
        }

        UserBook userBook = new UserBook();
        userBook.setMember(member);
        userBook.setBook(book);
        applyStatusAndDates(userBook, request.readingStatus() != null ? request.readingStatus() : ReadingStatus.COMPLETED,
                request.startedAt(), request.completedAt());
        try {
            userBookRepository.save(userBook);
        } catch (DataIntegrityViolationException ex) {
            // 동시 요청이 위 검사를 함께 통과한 경우 UNIQUE (member_id, book_id)가 막아준다 (IDENTITY라 save에서 바로 INSERT)
            throw new BusinessException(ErrorCode.DUPLICATE_USER_BOOK);
        }

        BookReview review = new BookReview();
        review.setUserBook(userBook);
        review.setRating(request.rating());
        review.setContent(request.content());
        bookReviewRepository.save(review);

        return UserBookResponse.from(userBook, review);
    }

    // 6.2 서가 목록: 리뷰·서재·도서를 쿼리 한 번으로
    @Transactional(readOnly = true)
    public List<UserBookResponse> findAll(Long memberId) {
        return bookReviewRepository.findByUserBook_Member_IdOrderByUserBook_CreatedAtDesc(memberId).stream()
                .map(review -> UserBookResponse.from(review.getUserBook(), review))
                .toList();
    }

    // 4.8 공개 서재(홈): 모든 회원(나 포함)의 읽는 중·완독 책, 서재에 꽂은 순으로 최신부터
    @Transactional(readOnly = true)
    public PublicUserBookResponse findPublic(int page, int size) {
        Sort newest = Sort.by(Sort.Order.desc("userBook.createdAt"), Sort.Order.desc("id"));
        return PublicUserBookResponse.from(bookReviewRepository.findByUserBook_ReadingStatusIn(
                List.of(ReadingStatus.READING, ReadingStatus.COMPLETED), PageRequest.of(page, size, newest)));
    }

    // 6.3 책 상세: 독서 기록 통계 포함
    @Transactional(readOnly = true)
    public UserBookResponse findById(Long memberId, Long userBookId) {
        UserBook userBook = getOwnedUserBook(memberId, userBookId);
        return UserBookResponse.from(userBook, getReview(userBookId), bookCalendarRepository.findStatsByUserBookId(userBookId));
    }

    // 6.4 수정: 보낸 필드만 바꿈
    @Transactional
    public UserBookResponse update(Long memberId, Long userBookId, UserBookUpdateRequest request) {
        UserBook userBook = getOwnedUserBookForUpdate(memberId, userBookId);
        BookReview review = getReview(userBookId);

        if (request.rating() != null) {
            review.setRating(request.rating());
        }
        if (request.content() != null) {
            review.setContent(request.content());
        }
        if (request.readingStatus() == ReadingStatus.WANT_TO_READ && bookCalendarRepository.existsByUserBook_Id(userBookId)) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION);
        }
        if (request.readingStatus() != null || request.startedAt() != null || request.completedAt() != null) {
            applyStatusAndDates(userBook, request.readingStatus(), request.startedAt(), request.completedAt());
        }
        // 6.6 표지 저장: 내 서재의 PNG를 업로드하고 user_book에 공개 URL과 COMPLETED 상태를 반영한다.
        // shortcut: 업로드(최대 25초)가 행 잠금·DB 연결(풀 3개)을 쥔 채 실행됨, 동시 업로드가 잦아지면 업로드를 트랜잭션 밖으로 빼고 URL만 짧은 트랜잭션으로 저장
        if (request.coverImageUrl() != null) {
            String publicUrl = coverStorage.upload(String.valueOf(userBookId), request.coverImageUrl(), userBook.getCoverImageUrl());
            userBook.setCoverImageUrl(publicUrl);
            userBook.setCoverImageStatus(AiImageStatus.COMPLETED);
        }
        bookReviewRepository.flush(); // updatedAt이 응답에 반영되도록 먼저 UPDATE
        return UserBookResponse.from(userBook, review);
    }

    // 6.5 삭제: 리뷰·독서 기록은 DB CASCADE로 함께 삭제됨
    // 독서 기록은 DB CASCADE로 지워져 캘린더 쪽은 삭제를 알 수 없으므로, 기록 이미지(7.8) 파일도 여기서 정리
    @Transactional
    public void delete(Long memberId, Long userBookId) {
        UserBook userBook = getOwnedUserBookForUpdate(memberId, userBookId);
        coverStorage.deleteAfterCommit(String.valueOf(userBookId), userBook.getCoverImageUrl());
        for (BookCalendar calendar : bookCalendarRepository.findByUserBook_IdAndAiImageUrlIsNotNull(userBookId)) {
            coverStorage.deleteAfterCommit("calendars/" + calendar.getId(), calendar.getAiImageUrl());
        }
        userBookRepository.delete(userBook);
    }

    // 9.6.2 새 도서: ISBN이 있으면 같은 ISBN 책을 재사용(입력한 제목·저자는 버림), 없으면 항상 새로 만듦
    private Book findOrCreateBook(UserBookCreateRequest.NewBook newBook) {
        String title = newBook.title().strip();
        String author = newBook.author().strip();
        if (newBook.isbn() == null || newBook.isbn().isBlank()) {
            return bookRepository.save(new Book(null, null, title, author, newBook.category(), null));
        }
        String isbn = Book.normalizeIsbn(newBook.isbn());
        if (isbn == null) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "ISBN 형식이 올바르지 않습니다.");
        }
        bookRepository.insertIfIsbnAbsent(isbn, title, author, newBook.category().name());
        return bookRepository.findByIsbn(isbn).orElseThrow();
    }

    // 서재 항목 권한 확인 (내 서재·캘린더 공용): 없으면 404, 다른 회원의 서재면 403
    public UserBook getOwnedUserBook(Long memberId, Long userBookId) {
        return requireOwner(memberId, userBookRepository.findById(userBookId));
    }

    private UserBook getOwnedUserBookForUpdate(Long memberId, Long userBookId) {
        return requireOwner(memberId, userBookRepository.findForUpdate(userBookId));
    }

    private UserBook requireOwner(Long memberId, Optional<UserBook> result) {
        UserBook userBook = result.orElseThrow(() -> new BusinessException(ErrorCode.USER_BOOK_NOT_FOUND));
        if (!userBook.getMember().getId().equals(memberId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "다른 회원의 서재에는 접근할 수 없습니다.");
        }
        return userBook;
    }

    // 리뷰는 책을 꽂을 때 반드시 만들어지므로 없으면 데이터 오류(500)
    private BookReview getReview(Long userBookId) {
        return bookReviewRepository.findByUserBook_Id(userBookId).orElseThrow();
    }

    // 명세 6.1·6.4 독서 상태와 날짜
    // - status: 바꿀 상태 (null이면 지금 상태 그대로 두고 보낸 날짜만 바꿈)
    // - startedAt, completedAt: 보낸 날짜 (null이면 날짜 규칙대로). 미래 날짜는 DTO의 @PastOrPresent가 막음
    private void applyStatusAndDates(UserBook userBook, ReadingStatus status, LocalDate startedAt, LocalDate completedAt) {
        ReadingStatus target = status != null ? status : userBook.getReadingStatus();
        if (target == ReadingStatus.WANT_TO_READ && (startedAt != null || completedAt != null)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "읽고 싶은 책에는 읽은 날짜를 넣을 수 없습니다.");
        }
        if (target == ReadingStatus.READING && completedAt != null) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "완독한 책에만 완독한 날을 넣을 수 있습니다.");
        }
        boolean newlyCompleted = target == ReadingStatus.COMPLETED && userBook.getReadingStatus() != ReadingStatus.COMPLETED;
        changeStatus(userBook, target, status != null, startedAt, completedAt);
        if (userBook.getStartedAt() != null && userBook.getCompletedAt() != null
                && userBook.getCompletedAt().isBefore(userBook.getStartedAt())) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "완독한 날은 읽기 시작한 날보다 빠를 수 없습니다.");
        }
        // 이미 완독한 책의 날짜만 고칠 때는 알리지 않음
        if (newlyCompleted) {
            notifier.bookCompleted(userBook.getMember().getId(), userBook.getBook().getTitle());
        }
    }

    // 명세 6.4 날짜 규칙 (보낸 날짜가 있으면 그 날짜가 먼저)
    // - statusSent: 상태를 보냈는지 (재독 판단용. 상태 없이 날짜만 고칠 때는 재독이 아님)
    private void changeStatus(UserBook userBook, ReadingStatus status, boolean statusSent, LocalDate startedAt, LocalDate completedAt) {
        LocalDate today = LocalDate.now();
        boolean reread = statusSent && userBook.getReadingStatus() == ReadingStatus.COMPLETED && status == ReadingStatus.READING;
        userBook.setReadingStatus(status);
        if (status == ReadingStatus.WANT_TO_READ) {
            userBook.setStartedAt(null);
            userBook.setCompletedAt(null);
        } else if (status == ReadingStatus.READING) {
            // 재독(완독 → 읽는 중)은 새로 시작: 7.3 캘린더의 읽은 기간이 처음 시작일부터 이어지지 않게
            if (startedAt != null) {
                userBook.setStartedAt(startedAt);
            } else if (reread || userBook.getStartedAt() == null) {
                userBook.setStartedAt(today);
            }
            userBook.setCompletedAt(null);
        } else {
            if (completedAt != null) {
                userBook.setCompletedAt(completedAt);
            } else if (userBook.getCompletedAt() == null) {
                userBook.setCompletedAt(today);
            }
            // 시작일: 보냈으면 그 날, 없거나 완독일보다 늦으면 완독일과 같은 날
            // (예: 오늘 읽는 중으로 꽂은 책을 지난주에 다 읽었다고 고치면 시작일도 지난주로)
            if (startedAt != null) {
                userBook.setStartedAt(startedAt);
            } else if (userBook.getStartedAt() == null || userBook.getStartedAt().isAfter(userBook.getCompletedAt())) {
                userBook.setStartedAt(userBook.getCompletedAt());
            }
        }
    }
}
