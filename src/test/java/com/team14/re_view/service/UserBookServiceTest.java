package com.team14.re_view.service;

import com.team14.re_view.domain.*;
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
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class UserBookServiceTest {
    UserBookRepository userBookRepository = mock(UserBookRepository.class);
    BookReviewRepository reviewRepository = mock(BookReviewRepository.class);
    BookRepository bookRepository = mock(BookRepository.class);
    MemberRepository memberRepository = mock(MemberRepository.class);
    BookCalendarRepository calendarRepository = mock(BookCalendarRepository.class);
    SupabaseCoverStorage storage = mock(SupabaseCoverStorage.class);
    SnsNotifier notifier = mock(SnsNotifier.class);
    UserBookService service = new UserBookService(
            userBookRepository, reviewRepository, bookRepository, memberRepository, calendarRepository, storage, notifier);

    LocalDate today = LocalDate.now();
    Instant created = Instant.parse("2026-12-01T00:00:00Z");

    // 저장된 서재 항목(id 10, 회원 1)과 그 리뷰를 만들어 저장소가 돌려주게 함
    UserBook stored(ReadingStatus status, LocalDate startedAt, LocalDate completedAt) {
        Member member = new Member();
        member.setId(1L);
        UserBook userBook = new UserBook();
        userBook.setId(10L);
        userBook.setMember(member);
        userBook.setBook(new Book());
        userBook.setReadingStatus(status);
        userBook.setStartedAt(startedAt);
        userBook.setCompletedAt(completedAt);
        BookReview review = new BookReview();
        review.setUserBook(userBook);
        stamp(userBook, created);
        stamp(review, created);
        when(userBookRepository.findForUpdate(10L)).thenReturn(Optional.of(userBook));
        when(userBookRepository.findById(10L)).thenReturn(Optional.of(userBook));
        when(reviewRepository.findByUserBook_Id(10L)).thenReturn(Optional.of(review));
        return userBook;
    }

    // @CreationTimestamp·@UpdateTimestamp는 DB 저장 때 채워지므로 테스트에서 직접 넣음
    static void stamp(Object entity, Instant time) {
        ReflectionTestUtils.setField(entity, "createdAt", time);
        ReflectionTestUtils.setField(entity, "updatedAt", time);
    }

    UserBookResponse patchStatus(ReadingStatus status) {
        return service.update(1L, 10L, new UserBookUpdateRequest(status, null, null, null));
    }

    @Test
    void 읽는_중인_책을_완독하면_시작일은_두고_완독일을_오늘로() {
        LocalDate started = LocalDate.of(2026, 11, 1);
        stored(ReadingStatus.READING, started, null);

        UserBookResponse res = patchStatus(ReadingStatus.COMPLETED);

        assertThat(res.startedAt()).isEqualTo(started);
        assertThat(res.completedAt()).isEqualTo(today);
        verify(notifier).bookCompleted(1L, null);
    }

    @Test
    void 읽고_싶은_책을_바로_완독하면_시작일도_완독일과_같은_날() {
        stored(ReadingStatus.WANT_TO_READ, null, null);

        UserBookResponse res = patchStatus(ReadingStatus.COMPLETED);

        assertThat(res.startedAt()).isEqualTo(today);
        assertThat(res.completedAt()).isEqualTo(today);
    }

    @Test
    void 완독한_책을_다시_읽으면_시작일을_오늘로_완독일을_비운다() {
        stored(ReadingStatus.COMPLETED, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 20));

        UserBookResponse res = patchStatus(ReadingStatus.READING);

        assertThat(res.startedAt()).isEqualTo(today);
        assertThat(res.completedAt()).isNull();
    }

    @Test
    void 읽는_중인_책에_읽는_중을_다시_보내면_시작일은_그대로() {
        LocalDate started = LocalDate.of(2026, 11, 1);
        stored(ReadingStatus.READING, started, null);

        assertThat(patchStatus(ReadingStatus.READING).startedAt()).isEqualTo(started);
    }

    // 날짜를 함께 보내는 PATCH
    UserBookResponse patch(ReadingStatus status, LocalDate startedAt, LocalDate completedAt) {
        return service.update(1L, 10L, new UserBookUpdateRequest(status, null, null, null, startedAt, completedAt));
    }

    static void assertInvalid(Runnable call, String message) {
        assertThatThrownBy(call::run)
                .isInstanceOfSatisfying(BusinessException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT);
                    assertThat(e.getMessage()).isEqualTo(message);
                });
    }

    @Test
    void 완독할_때_완독일을_보내면_그_날짜로_시작일은_그대로() {
        stored(ReadingStatus.READING, LocalDate.of(2026, 11, 1), null);

        UserBookResponse res = patch(ReadingStatus.COMPLETED, null, LocalDate.of(2026, 11, 20));

        assertThat(res.startedAt()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(res.completedAt()).isEqualTo(LocalDate.of(2026, 11, 20));
    }

    @Test
    void 오늘_시작한_책을_지난날_완독으로_고치면_시작일도_완독일로_맞춘다() {
        stored(ReadingStatus.READING, today, null);

        UserBookResponse res = patch(ReadingStatus.COMPLETED, null, today.minusDays(7));

        assertThat(res.startedAt()).isEqualTo(today.minusDays(7));
        assertThat(res.completedAt()).isEqualTo(today.minusDays(7));
    }

    @Test
    void 시작일과_완독일을_함께_보내면_둘_다_그_날짜로() {
        stored(ReadingStatus.WANT_TO_READ, null, null);

        UserBookResponse res = patch(ReadingStatus.COMPLETED, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 20));

        assertThat(res.startedAt()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(res.completedAt()).isEqualTo(LocalDate.of(2026, 11, 20));
    }

    @Test
    void 상태_없이_날짜만_보내면_지금_상태에서_날짜만_바꾼다() {
        stored(ReadingStatus.COMPLETED, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 20));

        UserBookResponse res = patch(null, null, LocalDate.of(2026, 11, 25));

        assertThat(res.readingStatus()).isEqualTo(ReadingStatus.COMPLETED);
        assertThat(res.startedAt()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(res.completedAt()).isEqualTo(LocalDate.of(2026, 11, 25));
        verify(notifier, never()).bookCompleted(any(), any());
    }

    @Test
    void 읽는_중인_책의_시작일만_고치면_재독으로_보지_않는다() {
        stored(ReadingStatus.READING, LocalDate.of(2026, 11, 1), null);

        UserBookResponse res = patch(null, LocalDate.of(2026, 10, 15), null);

        assertThat(res.startedAt()).isEqualTo(LocalDate.of(2026, 10, 15));
        assertThat(res.completedAt()).isNull();
    }

    @Test
    void 완독일이_시작일보다_빠르면_400() {
        UserBook userBook = stored(ReadingStatus.READING, LocalDate.of(2026, 11, 1), null);

        assertInvalid(() -> patch(ReadingStatus.COMPLETED, LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 10)),
                "완독한 날은 읽기 시작한 날보다 빠를 수 없습니다.");
        userBook.setReadingStatus(ReadingStatus.COMPLETED);
        userBook.setCompletedAt(LocalDate.of(2026, 11, 20));
        assertInvalid(() -> patch(null, LocalDate.of(2026, 11, 25), null), "완독한 날은 읽기 시작한 날보다 빠를 수 없습니다.");
    }

    @Test
    void 상태에_맞지_않는_날짜는_400() {
        stored(ReadingStatus.READING, LocalDate.of(2026, 11, 1), null);

        assertInvalid(() -> patch(ReadingStatus.WANT_TO_READ, LocalDate.of(2026, 11, 1), null), "읽고 싶은 책에는 읽은 날짜를 넣을 수 없습니다.");
        assertInvalid(() -> patch(ReadingStatus.READING, null, LocalDate.of(2026, 11, 20)), "완독한 책에만 완독한 날을 넣을 수 있습니다.");
        assertInvalid(() -> patch(null, null, LocalDate.of(2026, 11, 20)), "완독한 책에만 완독한 날을 넣을 수 있습니다.");
    }

    @Test
    void 독서_기록이_있는_책을_읽고_싶은_책으로_되돌리면_422() {
        UserBook userBook = stored(ReadingStatus.READING, LocalDate.of(2026, 11, 1), null);
        when(calendarRepository.existsByUserBook_Id(10L)).thenReturn(true);

        assertThatThrownBy(() -> patchStatus(ReadingStatus.WANT_TO_READ))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_STATUS_TRANSITION));
        assertThat(userBook.getReadingStatus()).isEqualTo(ReadingStatus.READING);
    }

    @Test
    void 기록이_없으면_읽고_싶은_책으로_되돌리고_날짜를_비운다() {
        stored(ReadingStatus.READING, LocalDate.of(2026, 11, 1), null);

        UserBookResponse res = patchStatus(ReadingStatus.WANT_TO_READ);

        assertThat(res.startedAt()).isNull();
        assertThat(res.completedAt()).isNull();
    }

    @Test
    void 리뷰만_고쳐도_응답의_updatedAt은_리뷰_수정_시각() {
        stored(ReadingStatus.COMPLETED, today, today);
        BookReview review = reviewRepository.findByUserBook_Id(10L).orElseThrow();
        Instant later = created.plusSeconds(3600);
        // flush 때 Hibernate가 리뷰의 updatedAt만 바꾸는 상황을 흉내 냄
        doAnswer(inv -> { ReflectionTestUtils.setField(review, "updatedAt", later); return null; })
                .when(reviewRepository).flush();

        UserBookResponse res = service.update(1L, 10L, new UserBookUpdateRequest(null, 5, null, null));

        assertThat(res.rating()).isEqualTo(5);
        assertThat(res.updatedAt()).isEqualTo(later);
    }

    @Test
    void 다른_회원의_서재는_403_없는_항목은_404() {
        stored(ReadingStatus.READING, today, null);
        when(userBookRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findById(2L, 10L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
        assertThatThrownBy(() -> service.delete(1L, 99L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.USER_BOOK_NOT_FOUND));
        verify(userBookRepository, never()).delete(any());
    }

    @Test
    void 책_꽂기는_상태를_보내면_그_상태로_안_보내면_완독으로() {
        Member member = new Member();
        member.setId(1L);
        Book book = new Book();
        book.setId(15L);
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));
        when(bookRepository.findById(15L)).thenReturn(Optional.of(book));
        when(userBookRepository.findByMember_IdAndBook_Id(1L, 15L)).thenReturn(Optional.empty());
        when(userBookRepository.save(any())).thenAnswer(inv -> { stamp(inv.getArgument(0), created); return inv.getArgument(0); });
        when(reviewRepository.save(any())).thenAnswer(inv -> { stamp(inv.getArgument(0), created); return inv.getArgument(0); });

        UserBookResponse want = service.create(1L, new UserBookCreateRequest(15L, null, ReadingStatus.WANT_TO_READ, 4, "읽고 싶은 책이라 등록했다."));
        UserBookResponse def = service.create(1L, new UserBookCreateRequest(15L, null, null, 4, "읽고 싶은 책이라 등록했다."));

        assertThat(want.readingStatus()).isEqualTo(ReadingStatus.WANT_TO_READ);
        assertThat(want.startedAt()).isNull();
        assertThat(def.readingStatus()).isEqualTo(ReadingStatus.COMPLETED);
        assertThat(def.completedAt()).isEqualTo(today);

        // 날짜를 보내면 그 날짜로 꽂음
        when(userBookRepository.findByMember_IdAndBook_Id(1L, 15L)).thenReturn(Optional.empty());
        UserBookResponse dated = service.create(1L, new UserBookCreateRequest(15L, null, ReadingStatus.COMPLETED, 4,
                "지난달에 다 읽은 책이다.", LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 20)));
        assertThat(dated.startedAt()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(dated.completedAt()).isEqualTo(LocalDate.of(2026, 11, 20));
    }

    @Test
    void 이미_서재에_있는_책을_꽂으면_409() {
        Book book = new Book();
        book.setId(15L);
        when(memberRepository.findById(1L)).thenReturn(Optional.of(new Member()));
        when(bookRepository.findById(15L)).thenReturn(Optional.of(book));
        when(userBookRepository.findByMember_IdAndBook_Id(1L, 15L)).thenReturn(Optional.of(new UserBook()));

        assertThatThrownBy(() -> service.create(1L, new UserBookCreateRequest(15L, null, null, 4, "열 글자 넘는 감상문입니다.")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.DUPLICATE_USER_BOOK));
        verify(userBookRepository, never()).save(any());
    }

    @Test
    void 동시에_같은_책을_꽂아_UNIQUE_위반이면_409() {
        Book book = new Book();
        book.setId(15L);
        when(memberRepository.findById(1L)).thenReturn(Optional.of(new Member()));
        when(bookRepository.findById(15L)).thenReturn(Optional.of(book));
        when(userBookRepository.findByMember_IdAndBook_Id(1L, 15L)).thenReturn(Optional.empty());
        when(userBookRepository.save(any())).thenThrow(new DataIntegrityViolationException("uk"));

        assertThatThrownBy(() -> service.create(1L, new UserBookCreateRequest(15L, null, null, 4, "열 글자 넘는 감상문입니다.")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.DUPLICATE_USER_BOOK));
    }

    @Test
    void 없는_도서를_꽂으면_BookNotFoundException() {
        when(memberRepository.findById(1L)).thenReturn(Optional.of(new Member()));
        when(bookRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(1L, new UserBookCreateRequest(99L, null, null, 4, "열 글자 넘는 감상문입니다.")))
                .isInstanceOfSatisfying(BookNotFoundException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.BOOK_NOT_FOUND));
    }

    @Test
    void 본인_책만_업로드하고_응답에는_저장소_URL을_담는다() {
        UserBook book = stored(ReadingStatus.COMPLETED, today, today);
        String dataUrl = SupabaseCoverStorageTest.DATA_URL;
        String publicUrl = "https://storage.example.test/public/book-covers/10/test.png";
        UserBookUpdateRequest request = new UserBookUpdateRequest(null, null, null, dataUrl);

        assertThatThrownBy(() -> service.update(2L, 10L, request))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
        verifyNoInteractions(storage);

        when(storage.upload("10", dataUrl, null)).thenReturn(publicUrl);
        UserBookResponse response = service.update(1L, 10L, request);
        assertThat(book.getCoverImageUrl()).isEqualTo(publicUrl);
        assertThat(response.coverImageUrl()).isEqualTo(publicUrl);
        assertThat(response.coverImageStatus()).isEqualTo(AiImageStatus.COMPLETED);

        assertThat(patchStatus(ReadingStatus.READING).coverImageUrl()).isEqualTo(publicUrl);
        verify(storage).upload("10", dataUrl, null);
        verifyNoMoreInteractions(storage);
    }

    @Test
    void 서재를_지우면_표지와_기록_이미지를_커밋_후_정리한다() {
        UserBook book = stored(ReadingStatus.READING, today, null);
        book.setCoverImageUrl("cover-url");
        BookCalendar calendar = new BookCalendar();
        calendar.setId(7L);
        calendar.setAiImageUrl("record-url");
        when(calendarRepository.findByUserBook_IdAndAiImageUrlIsNotNull(10L)).thenReturn(List.of(calendar));

        service.delete(1L, 10L);

        verify(storage).deleteAfterCommit("10", "cover-url");
        verify(storage).deleteAfterCommit("calendars/7", "record-url");
        verify(userBookRepository).delete(book);
    }

    UserBookResponse createNew(String isbn) {
        when(memberRepository.findById(1L)).thenReturn(Optional.of(new Member()));
        when(userBookRepository.findByMember_IdAndBook_Id(any(), any())).thenReturn(Optional.empty());
        when(userBookRepository.save(any())).thenAnswer(inv -> { stamp(inv.getArgument(0), created); return inv.getArgument(0); });
        when(reviewRepository.save(any())).thenAnswer(inv -> { stamp(inv.getArgument(0), created); return inv.getArgument(0); });
        var newBook = new UserBookCreateRequest.NewBook("  데미안 ", "헤르만 헤세", isbn, Category.소설);
        return service.create(1L, new UserBookCreateRequest(null, newBook, null, 4, "열 글자 넘는 감상문입니다."));
    }

    @Test
    void 새_도서_ISBN_없으면_항상_새로_만든다() {
        when(bookRepository.save(any())).thenAnswer(inv -> { Book b = inv.getArgument(0); b.setId(4L); return b; });

        UserBookResponse res = createNew(null);

        assertThat(res.bookId()).isEqualTo(4L);
        assertThat(res.title()).isEqualTo("데미안");
        verify(bookRepository, never()).insertIfIsbnAbsent(any(), any(), any(), any());
    }

    @Test
    void 새_도서_ISBN_있으면_정규화해서_있으면_그_책을_쓴다() {
        Book existing = new Book(7L, "9788937460449", "데미안(기존)", "헤세", Category.소설, created);
        when(bookRepository.findByIsbn("9788937460449")).thenReturn(Optional.of(existing));

        UserBookResponse res = createNew("978-89-374-6044-9");

        verify(bookRepository).insertIfIsbnAbsent("9788937460449", "데미안", "헤르만 헤세", "소설");
        assertThat(res.bookId()).isEqualTo(7L);
        assertThat(res.title()).isEqualTo("데미안(기존)");
        verify(bookRepository, never()).save(any());
    }

    @Test
    void 새_도서_ISBN_형식이_틀리면_400() {
        assertThatThrownBy(() -> createNew("1234"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT));
        verify(userBookRepository, never()).save(any());
    }

    @Test
    void 공개_서재는_읽는_중_완독만_꽂은_순_최신부터_작성자는_가린_이메일() {
        UserBook userBook = stored(ReadingStatus.READING, today, null);
        userBook.getMember().setEmail("reader@example.com");
        userBook.getBook().setTitle("데미안");
        BookReview review = reviewRepository.findByUserBook_Id(10L).orElseThrow();
        when(reviewRepository.findByUserBook_ReadingStatusIn(any(), any()))
                .thenAnswer(inv -> new PageImpl<>(List.of(review), inv.<Pageable>getArgument(1), 21));

        var res = service.findPublic(1, 20);

        verify(reviewRepository).findByUserBook_ReadingStatusIn(
                List.of(ReadingStatus.READING, ReadingStatus.COMPLETED),
                PageRequest.of(1, 20, Sort.by(Sort.Order.desc("userBook.createdAt"), Sort.Order.desc("id"))));
        assertThat(res.content()).hasSize(1);
        assertThat(res.content().get(0).memberId()).isEqualTo(1L);
        assertThat(res.content().get(0).displayName()).isEqualTo("rea***");
        assertThat(res.content().get(0).userBook().title()).isEqualTo("데미안");
        assertThat(res.page()).isEqualTo(1);
        assertThat(res.totalElements()).isEqualTo(21);
        assertThat(res.hasNext()).isFalse();
    }
}
