package com.team14.re_view.config;

import com.team14.re_view.controller.BookCalendarController;
import com.team14.re_view.controller.CoverController;
import com.team14.re_view.controller.MemberController;
import com.team14.re_view.controller.UserBookController;
import com.team14.re_view.dto.UserBookUpdateRequest;
import com.team14.re_view.dto.auth.ReissueResponse;
import com.team14.re_view.service.BookCalendarService;
import com.team14.re_view.service.CoverGenerator;
import com.team14.re_view.service.MemberService;
import com.team14.re_view.service.UserBookService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({BookCalendarController.class, CoverController.class, MemberController.class, UserBookController.class})
@Import({SecurityConfig.class, JwtConfig.class, WebConfig.class})
@TestPropertySource(properties = {"JWT_SECRET=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "CORS_ALLOWED_ORIGINS=http://localhost:5173,https://d1234.cloudfront.net"})
class SecurityConfigTest {
    @Autowired MockMvc mockMvc;
    @Autowired JwtEncoder jwtEncoder;
    @MockitoBean BookCalendarService bookCalendarService;
    @MockitoBean MemberService memberService;
    @MockitoBean UserBookService userBookService;
    @MockitoBean CoverGenerator coverGenerator;

    String token(String tokenType, Instant expiresAt) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject("7")
                .issuedAt(expiresAt.minus(Duration.ofMinutes(30)))
                .expiresAt(expiresAt)
                .claim("token_type", tokenType)
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    @Test
    void 액세스_토큰의_회원ID가_컨트롤러로_전달된다() throws Exception {
        when(bookCalendarService.findDaily(7L, LocalDate.of(2026, 12, 4))).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/calendars/daily?date=2026-12-04")
                        .header("Authorization", "Bearer " + token("access", Instant.now().plusSeconds(60))))
                .andExpect(status().isOk());

        verify(bookCalendarService).findDaily(7L, LocalDate.of(2026, 12, 4));
    }

    @Test
    void 토큰이_없거나_잘못되면_401_UNAUTHORIZED() throws Exception {
        String refresh = token("refresh", Instant.now().plusSeconds(60));
        String expired = token("access", Instant.now().minus(Duration.ofHours(1)));

        mockMvc.perform(get("/api/v1/calendars/1"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        for (String bad : List.of(refresh, expired, "not-a-jwt")) {
            mockMvc.perform(get("/api/v1/calendars/1").header("Authorization", "Bearer " + bad))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        }
        verifyNoInteractions(bookCalendarService);
    }

    @Test
    void 표지_PATCH는_인증된_회원과_Data_URL을_서비스에_전달한다() throws Exception {
        String data = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAIAAACQd1PeAAAADElEQVR4nGNwzHwIAAJ6AYyVbL89AAAAAElFTkSuQmCC";
        String body = "{\"coverImageUrl\":\"" + data + "\"}";
        String path = "/api/v1/user-books/12";
        mockMvc.perform(patch(path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch(path).contentType(MediaType.APPLICATION_JSON).content(body)
                        .header("Authorization", "Bearer " + token("access", Instant.now().plusSeconds(60))))
                .andExpect(status().isOk());
        verify(userBookService).update(7L, 12L, new UserBookUpdateRequest(null, null, null, data));
    }

    @Test
    void 표지_생성은_로그인한_회원만_품질을_생략하면_medium() throws Exception {
        String path = "/api/v1/covers/generate";
        String body = "{\"title\":\"데미안\",\"author\":\"헤르만 헤세\",\"content\":\"새는 알에서 나온다\"}";
        String auth = "Bearer " + token("access", Instant.now().plusSeconds(60));
        when(coverGenerator.generate("데미안", "헤르만 헤세", "새는 알에서 나온다", "medium")).thenReturn("iVBORw0");

        mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body).header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.b64Json").value("iVBORw0"));
        mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).header("Authorization", auth)
                        .content("{\"title\":\"데미안\",\"content\":\" \",\"quality\":\"ultra\"}"))
                .andExpect(status().isBadRequest());
        verify(coverGenerator).generate(any(), any(), any(), any());
    }

    @Test
    void 인증_경로는_만료된_토큰이_붙어_있어도_통과한다() throws Exception {
        when(memberService.reissue(any())).thenReturn(new ReissueResponse("Bearer", "a", 1800, "r"));

        mockMvc.perform(post("/api/v1/auth/reissue")
                        .header("Authorization", "Bearer " + token("access", Instant.now().minus(Duration.ofHours(1))))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"r\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void 프론트_CORS_사전요청은_토큰_없이_통과한다() throws Exception {
        mockMvc.perform(options("/api/v1/calendars/1")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "PATCH")
                        .header("Access-Control-Request-Headers", "authorization,content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }

    @Test
    void CloudFront_주소에서_온_요청은_Host가_ALB_주소여도_CORS로_막지_않는다() throws Exception {
        // CloudFront가 Host를 ALB 주소로 바꿔 보내므로 Spring은 같은 화면의 로그인 POST도 CORS 요청으로 검사함
        mockMvc.perform(post("/api/v1/auth/login")
                        .header("Host", "re-view-alb-1.ap-northeast-2.elb.amazonaws.com")
                        .header("Origin", "https://d1234.cloudfront.net")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"reader@example.com\",\"password\":\"bookLover123\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/auth/login")
                        .header("Host", "re-view-alb-1.ap-northeast-2.elb.amazonaws.com")
                        .header("Origin", "https://evil.example.com")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"reader@example.com\",\"password\":\"bookLover123\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void 회원_API는_토큰이_필요하고_me는_토큰의_회원으로() throws Exception {
        mockMvc.perform(get("/api/v1/members/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/members/3")).andExpect(status().isUnauthorized());

        String access = "Bearer " + token("access", Instant.now().plus(Duration.ofMinutes(30)));
        mockMvc.perform(get("/api/v1/members/me").header("Authorization", access)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/members/3").header("Authorization", access)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/members/3/user-books").header("Authorization", access)).andExpect(status().isOk());
        verify(memberService).getMe(7L);
        verify(memberService).getProfile(3L);
        verify(memberService).getUserBooks(3L);
    }

    @Test
    void 공개_서재는_user_books_public으로_가고_size는_100까지() throws Exception {
        String access = "Bearer " + token("access", Instant.now().plus(Duration.ofMinutes(30)));
        mockMvc.perform(get("/api/v1/user-books/public")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/user-books/public").header("Authorization", access)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/user-books/public?page=2&size=100").header("Authorization", access)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/user-books/public?size=101").header("Authorization", access)).andExpect(status().isBadRequest());
        verify(userBookService).findPublic(0, 20);
        verify(userBookService).findPublic(2, 100);
        verify(userBookService, never()).findById(any(), any());
    }
}
