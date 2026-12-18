package com.team14.re_view.service;

import com.team14.re_view.domain.*;
import com.team14.re_view.dto.CalendarCreateRequest;
import com.team14.re_view.dto.CalendarResponse;
import com.team14.re_view.dto.CalendarUpdateRequest;
import com.team14.re_view.exception.BusinessException;
import com.team14.re_view.exception.ErrorCode;
import com.team14.re_view.repository.BookCalendarRepository;
import com.team14.re_view.repository.BookRepository;
import com.team14.re_view.repository.BookReviewRepository;
import com.team14.re_view.repository.MemberRepository;
import com.team14.re_view.repository.UserBookRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class BookCalendarServiceTest {
    BookCalendarRepository calendarRepository = mock(BookCalendarRepository.class);
    UserBookRepository userBookRepository = mock(UserBookRepository.class);
    // 서재 권한 확인은 UserBookService.getOwnedUserBook이 하므로 실제 객체를 씀
    UserBookService userBookService = new UserBookService(userBookRepository, mock(BookReviewRepository.class),
            mock(BookRepository.class), mock(MemberRepository.class), calendarRepository, mock(SupabaseCoverStorage.class), mock(SnsNotifier.class));
    SupabaseCoverStorage storage = mock(SupabaseCoverStorage.class);
    BookCalendarService service = new BookCalendarService(calendarRepository, userBookRepository, userBookService, storage);

    UserBook userBook(Long ownerId, ReadingStatus status) {
        Member member = new Member();
        member.setId(ownerId);
        Book book = new Book();
        book.setTitle("데미안");
        UserBook userBook = new UserBook();
        userBook.setId(10L);
        userBook.setMember(member);
        userBook.setBook(book);
        userBook.setReadingStatus(status);
        when(userBookRepository.findById(10L)).thenReturn(Optional.of(userBook));
        when(calendarRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        return userBook;
    }

    @Test
    void 읽고_싶은_책에_첫_기록을_남기면_읽는_중으로_바뀌고_시작일이_채워진다() {
        UserBook userBook = userBook(1L, ReadingStatus.WANT_TO_READ);
        LocalDate date = LocalDate.of(2026, 12, 4);

        CalendarResponse res = service.create(1L, 10L, new CalendarCreateRequest(date, 32, null, null));

        assertThat(userBook.getReadingStatus()).isEqualTo(ReadingStatus.READING);
        assertThat(userBook.getStartedAt()).isEqualTo(date);
        assertThat(res.readingMinutes()).isZero(); // 독서 시간을 비우면 0
        assertThat(res.title()).isEqualTo("데미안");
        assertThat(res.aiImageStatus()).isEqualTo(AiImageStatus.NOT_GENERATED);
    }

    @Test
    void 이미_읽는_중이거나_완독한_책은_상태와_시작일을_바꾸지_않는다() {
        UserBook userBook = userBook(1L, ReadingStatus.COMPLETED);
        LocalDate started = LocalDate.of(2026, 11, 1);
        userBook.setStartedAt(started);

        service.create(1L, 10L, new CalendarCreateRequest(LocalDate.of(2026, 12, 4), 10, 30, "메모"));

        assertThat(userBook.getReadingStatus()).isEqualTo(ReadingStatus.COMPLETED);
        assertThat(userBook.getStartedAt()).isEqualTo(started);
    }

    @Test
    void 다른_회원의_서재에는_기록할_수_없다() {
        userBook(2L, ReadingStatus.READING);

        assertThatThrownBy(() -> service.create(1L, 10L, new CalendarCreateRequest(LocalDate.now(), 1, null, null)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
        verify(calendarRepository, never()).save(any());
    }

    @Test
    void 없는_기록은_404() {
        when(calendarRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findById(1L, 99L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CALENDAR_NOT_FOUND));
    }

    @Test
    void 수정은_보낸_필드만_바꾼다() {
        UserBook userBook = userBook(1L, ReadingStatus.READING);
        BookCalendar calendar = new BookCalendar();
        calendar.setId(5L);
        calendar.setUserBook(userBook);
        calendar.setReadingDate(LocalDate.of(2026, 12, 1));
        calendar.setPagesRead(20);
        calendar.setReadingMinutes(40);
        calendar.setMemo("원래 메모");
        when(calendarRepository.findForUpdate(5L)).thenReturn(Optional.of(calendar));

        CalendarResponse res = service.update(1L, 5L, new CalendarUpdateRequest(null, 35, null, null, null));

        assertThat(res.pagesRead()).isEqualTo(35);
        assertThat(res.readingDate()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(res.readingMinutes()).isEqualTo(40);
        assertThat(res.memo()).isEqualTo("원래 메모");
        assertThat(res.aiImageStatus()).isEqualTo(AiImageStatus.NOT_GENERATED);
        verifyNoInteractions(storage);
    }

    BookCalendar storedCalendar(Long ownerId) {
        BookCalendar calendar = new BookCalendar();
        calendar.setId(5L);
        calendar.setUserBook(userBook(ownerId, ReadingStatus.READING));
        calendar.setReadingDate(LocalDate.of(2026, 12, 1));
        calendar.setAiImageUrl("old-url");
        when(calendarRepository.findForUpdate(5L)).thenReturn(Optional.of(calendar));
        return calendar;
    }

    @Test
    void 기록_이미지는_본인_기록만_저장하고_COMPLETED로() {
        storedCalendar(2L);
        CalendarUpdateRequest request = new CalendarUpdateRequest(null, null, null, null, "data:image/png;base64,AAAA");

        assertThatThrownBy(() -> service.update(1L, 5L, request))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
        verifyNoInteractions(storage);

        storedCalendar(1L);
        when(storage.upload("calendars/5", "data:image/png;base64,AAAA", "old-url")).thenReturn("new-url");
        CalendarResponse res = service.update(1L, 5L, request);

        assertThat(res.aiImageUrl()).isEqualTo("new-url");
        assertThat(res.aiImageStatus()).isEqualTo(AiImageStatus.COMPLETED);
    }

    @Test
    void 기록을_지우면_이미지는_커밋_후_정리한다() {
        BookCalendar calendar = storedCalendar(1L);

        service.delete(1L, 5L);

        verify(storage).deleteAfterCommit("calendars/5", "old-url");
        verify(calendarRepository).delete(calendar);
    }
}
