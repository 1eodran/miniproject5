package com.team14.re_view.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// ERD.md 8장 AI 표지 생성 입력 (React가 길이에 맞춰 잘라 보냄)
public record CoverGenerateRequest(
        @NotBlank(message = "도서 제목과 내용을 확인해 주세요.")
        @Size(max = 300, message = "제목은 300자까지 보낼 수 있습니다.")
        String title,

        @Size(max = 200, message = "저자는 200자까지 보낼 수 있습니다.")
        String author,

        @NotBlank(message = "도서 제목과 내용을 확인해 주세요.")
        @Size(max = 3000, message = "내용은 3,000자까지 보낼 수 있습니다.")
        String content,

        @Pattern(regexp = "low|medium|high", message = "이미지 품질은 LOW, MEDIUM, HIGH 중에서 선택해 주세요.")
        String quality
) {
}
