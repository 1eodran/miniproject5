package com.team14.re_view.service;

import com.team14.re_view.exception.BusinessException;
import com.team14.re_view.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class CoverGeneratorTest {
    static final String URL = "https://api.openai.com/v1/images/generations";

    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    CoverGenerator generator = new CoverGenerator(" sk-test ", builder);

    String generate() {
        return generator.generate("데미안", " 헤르만 헤세 ", "새는 알에서 나오려고 투쟁한다.", "low");
    }

    void respond(HttpStatus status, String json) {
        server.expect(requestTo(URL)).andRespond(withStatus(status).contentType(MediaType.APPLICATION_JSON).body(json));
    }

    void assertError(ErrorCode code) {
        assertThatThrownBy(this::generate).isInstanceOfSatisfying(BusinessException.class,
                ex -> assertThat(ex.getErrorCode()).isEqualTo(code));
        server.verify();
    }

    @Test
    void 키와_모델_옵션을_보내고_base64_PNG를_돌려준다() {
        server.expect(requestTo(URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer sk-test"))
                .andExpect(jsonPath("$.model").value("gpt-image-2"))
                .andExpect(jsonPath("$.size").value("1024x1536"))
                .andExpect(jsonPath("$.quality").value("low"))
                .andExpect(jsonPath("$.output_format").value("png"))
                .andExpect(jsonPath("$.prompt").value(org.hamcrest.Matchers.containsString("저자 이름: 헤르만 헤세\n")))
                .andRespond(withSuccess("{\"created\":1,\"data\":[{\"b64_json\":\"iVBORw0\"}],\"usage\":{}}", MediaType.APPLICATION_JSON));

        assertThat(generate()).isEqualTo("iVBORw0");
        server.verify();
    }

    @Test
    void 키가_없으면_OpenAI를_부르지_않고_503() {
        CoverGenerator unconfigured = new CoverGenerator("", builder);

        assertThatThrownBy(() -> unconfigured.generate("t", "", "c", "low"))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.AI_NOT_CONFIGURED));
        server.verify();
    }

    @Test
    void 안전_필터는_400_AI_SAFETY_REJECTED() {
        respond(HttpStatus.BAD_REQUEST, "{\"error\":{\"code\":\"moderation_blocked\",\"message\":\"blocked\"}}");
        assertError(ErrorCode.AI_SAFETY_REJECTED);
    }

    @Test
    void 사용_한도는_429_AI_RATE_LIMITED() {
        respond(HttpStatus.TOO_MANY_REQUESTS, "{\"error\":{\"code\":\"rate_limit_exceeded\"}}");
        assertError(ErrorCode.AI_RATE_LIMITED);
    }

    @Test
    void 키_권한_오류는_로그인_만료로_보이지_않게_503() {
        respond(HttpStatus.UNAUTHORIZED, "{\"error\":{\"code\":\"invalid_api_key\"}}");
        assertError(ErrorCode.AI_NOT_CONFIGURED);
    }

    @Test
    void 그_밖의_실패와_이미지_없는_응답은_502() {
        server.expect(requestTo(URL)).andRespond(withServerError().body("upstream down"));
        assertError(ErrorCode.AI_GENERATION_FAILED);

        server.reset();
        respond(HttpStatus.OK, "{\"data\":[]}");
        assertError(ErrorCode.AI_GENERATION_FAILED);
    }
}
