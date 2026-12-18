package com.team14.re_view.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

// 명세 1.4 에러 코드
@Getter
@RequiredArgsConstructor
public enum ErrorCode {
    INVALID_INPUT(HttpStatus.BAD_REQUEST, "입력값이 올바르지 않습니다."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않습니다."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "접근 권한이 없습니다."),
    MEMBER_NOT_FOUND(HttpStatus.NOT_FOUND, "회원을 찾을 수 없습니다."),
    BOOK_NOT_FOUND(HttpStatus.NOT_FOUND, "도서를 찾을 수 없습니다."),
    USER_BOOK_NOT_FOUND(HttpStatus.NOT_FOUND, "서재에 없는 책입니다."),
    CALENDAR_NOT_FOUND(HttpStatus.NOT_FOUND, "독서 기록을 찾을 수 없습니다."),
    DUPLICATE_EMAIL(HttpStatus.CONFLICT, "이미 가입된 이메일입니다."),
    DUPLICATE_USER_BOOK(HttpStatus.CONFLICT, "이미 서재에 있는 책입니다."),
    INVALID_STATUS_TRANSITION(HttpStatus.UNPROCESSABLE_CONTENT, "독서 기록이 있는 책은 읽고 싶은 책으로 되돌릴 수 없습니다."),
    COVER_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE, "표지 파일은 6 MiB까지 저장할 수 있습니다."),
    COVER_UPLOAD_FAILED(HttpStatus.BAD_GATEWAY, "표지를 저장소에 업로드하지 못했습니다."),
    COVER_STORAGE_NOT_CONFIGURED(HttpStatus.SERVICE_UNAVAILABLE, "표지 저장소 설정이 필요합니다."),
    AI_SAFETY_REJECTED(HttpStatus.BAD_REQUEST, "AI 안전 필터에 걸렸습니다. 내용을 바꿔 다시 시도해 주세요."),
    AI_RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "AI 사용 한도를 넘었습니다. 잠시 후 다시 시도해 주세요."),
    AI_GENERATION_FAILED(HttpStatus.BAD_GATEWAY, "AI 이미지 생성에 실패했습니다. 다시 시도해 주세요."),
    AI_NOT_CONFIGURED(HttpStatus.SERVICE_UNAVAILABLE, "서버에 AI 설정이 없습니다."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버 오류가 발생했습니다.");

    private final HttpStatus status;
    private final String message;
}
