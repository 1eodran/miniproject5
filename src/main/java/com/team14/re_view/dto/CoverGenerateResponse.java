package com.team14.re_view.dto;

// PNG base64 (React가 data:image/png;base64, 를 붙여 PATCH /user-books/{id}의 coverImageUrl로 저장)
public record CoverGenerateResponse(String b64Json) {
}
