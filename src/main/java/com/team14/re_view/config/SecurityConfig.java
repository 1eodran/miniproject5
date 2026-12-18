package com.team14.re_view.config;

import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;

import java.util.List;

// 회원가입·로그인·재발급(/api/v1/auth/**)을 뺀 모든 요청은 Authorization: Bearer {accessToken} 필요.
// 컨트롤러에서는 @AuthenticationPrincipal Long memberId 로 로그인한 회원 ID를 받는다.
@Configuration
public class SecurityConfig {
    private static final String AUTH_PATH = "/api/v1/auth/";

    // 명세 1.1 에러 형식
    private static final AuthenticationEntryPoint UNAUTHORIZED = (request, response, ex) -> {
        response.setStatus(401);
        response.setHeader("WWW-Authenticate", "Bearer");
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"status\":401,\"code\":\"UNAUTHORIZED\",\"message\":\"로그인이 필요합니다.\"}");
    };

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtDecoder jwtDecoder) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // 컨트롤러가 던진 404·409 등이 /error로 넘어갈 때 401로 바뀌지 않도록
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(AUTH_PATH + "**").permitAll()
                        // 헬스체크는 토큰 없이: liveness는 ALB(DB 장애로 인스턴스를 갈아 끼우지 않도록 DB 제외), health는 배포 검증(DB 포함)
                        .requestMatchers("/actuator/health", "/actuator/health/liveness").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth -> oauth
                        .bearerTokenResolver(skipAuthPaths())
                        .jwt(jwt -> jwt
                                .decoder(accessTokenOnly(jwtDecoder))
                                .jwtAuthenticationConverter(SecurityConfig::toAuthentication))
                        .authenticationEntryPoint(UNAUTHORIZED))
                .exceptionHandling(e -> e.authenticationEntryPoint(UNAUTHORIZED));
        return http.build();
    }

    // 프론트가 만료된 액세스 토큰을 붙인 채 재발급·로그인을 불러도 401이 나지 않도록 인증 경로에서는 토큰을 읽지 않음
    private static BearerTokenResolver skipAuthPaths() {
        DefaultBearerTokenResolver resolver = new DefaultBearerTokenResolver();
        return request -> request.getRequestURI().startsWith(AUTH_PATH) ? null : resolver.resolve(request);
    }

    // 리프레시 토큰은 재발급에만 쓰고 API 호출에는 받지 않음
    private static JwtDecoder accessTokenOnly(JwtDecoder decoder) {
        return token -> {
            Jwt jwt = decoder.decode(token);
            if (!"access".equals(jwt.getClaimAsString("token_type"))) {
                throw new BadJwtException("access token이 아닙니다.");
            }
            return jwt;
        };
    }

    private static AbstractAuthenticationToken toAuthentication(Jwt jwt) {
        return new UsernamePasswordAuthenticationToken(Long.valueOf(jwt.getSubject()), jwt, List.of());
    }
}
