package com.team14.re_view.controller;

import com.team14.re_view.dto.CoverGenerateRequest;
import com.team14.re_view.dto.CoverGenerateResponse;
import com.team14.re_view.service.CoverGenerator;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/covers")
public class CoverController {
    private final CoverGenerator coverGenerator;

    // 6.6 AI 표지 생성 (로그인 필요: OpenAI 요금 보호). 저장은 PATCH /user-books/{id}의 coverImageUrl로
    @PostMapping("/generate")
    public CoverGenerateResponse generate(@Valid @RequestBody CoverGenerateRequest request) {
        String quality = request.quality() != null ? request.quality() : "medium";
        return new CoverGenerateResponse(
                coverGenerator.generate(request.title(), request.author(), request.content(), quality));
    }
}
