package com.team14.re_view.service;

import com.team14.re_view.dto.MemberProfileResponse;
import com.team14.re_view.dto.MyInfoResponse;
import com.team14.re_view.dto.UserBookResponse;
import com.team14.re_view.exception.BusinessException;
import com.team14.re_view.exception.ErrorCode;
import com.team14.re_view.repository.MemberRepository;
import com.team14.re_view.repository.UserBookRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import com.team14.re_view.domain.Member;
import com.team14.re_view.dto.auth.SignupRequest;
import com.team14.re_view.dto.auth.SignupResponse;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import com.team14.re_view.dto.auth.LoginRequest;
import com.team14.re_view.dto.auth.LoginResponse;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import com.team14.re_view.dto.auth.ReissueRequest;
import com.team14.re_view.dto.auth.ReissueResponse;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MemberService {
    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final JwtDecoder jwtDecoder;
    private final UserBookRepository userBookRepository;
    private final UserBookService userBookService;
    private final SnsNotifier notifier;


    private static final Duration ACCESS_TOKEN_TTL = Duration.ofMinutes(30);
    private static final Duration REFRESH_TOKEN_TTL = Duration.ofDays(14);


    @Transactional
    public SignupResponse signup(SignupRequest request){
        String email = normalizeEmail(request.email());
        if(memberRepository.existsByEmail(email)){
            throw new BusinessException(ErrorCode.DUPLICATE_EMAIL);
        }

        Member member = new Member();
        member.setEmail(email);
        member.setPasswordHash(passwordEncoder.encode(request.password()));

        Member savedMember;
        try {
            savedMember = memberRepository.save(member);
        } catch (DataIntegrityViolationException ex) {
            // 동시 가입 요청이 exists 검사를 함께 통과한 경우 DB UNIQUE 제약이 막아준다
            throw new BusinessException(ErrorCode.DUPLICATE_EMAIL);
        }

        notifier.memberSignedUp(savedMember.getId());
        return new SignupResponse(savedMember.getId(), savedMember.getEmail());
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        Member member = authenticate(request);

        String accessToken = issueToken(member.getId(), "access", ACCESS_TOKEN_TTL);
        String refreshToken = issueToken(member.getId(), "refresh", REFRESH_TOKEN_TTL);

        return new LoginResponse(
                member.getId(),
                member.getEmail(),
                "Bearer",
                accessToken,
                ACCESS_TOKEN_TTL.toSeconds(),
                refreshToken
        );
    }
    @Transactional(readOnly = true)
    public ReissueResponse reissue(ReissueRequest request) {
        long memberId;
        try {
            Jwt jwt = jwtDecoder.decode(request.refreshToken());

            // 만료·서명 검사는 JwtDecoder 기본 검증기가 한다
            if (!"refresh".equals(jwt.getClaimAsString("token_type"))) {
                throw new BusinessException(ErrorCode.UNAUTHORIZED);
            }

            memberId = Long.parseLong(jwt.getSubject());
        } catch (BadJwtException | NumberFormatException ex) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }

        if (!memberRepository.existsById(memberId)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }

        return new ReissueResponse(
                "Bearer",
                issueToken(memberId, "access", ACCESS_TOKEN_TTL),
                ACCESS_TOKEN_TTL.toSeconds(),
                issueToken(memberId, "refresh", REFRESH_TOKEN_TTL)
        );
    }



    // 4.4 내 정보: 토큰은 유효하지만 탈퇴한 회원이면 401
    @Transactional(readOnly = true)
    public MyInfoResponse getMe(Long memberId) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        return new MyInfoResponse(member.getId(), member.getEmail(), userBookRepository.countByReadingStatus(memberId));
    }

    // 4.6 회원 프로필 (공개)
    @Transactional(readOnly = true)
    public MemberProfileResponse getProfile(Long memberId) {
        Member member = memberRepository.findById(memberId).orElseThrow(MemberService::memberNotFound);
        return new MemberProfileResponse(member.getId(), MemberProfileResponse.mask(member.getEmail()),
                userBookRepository.countByReadingStatus(memberId));
    }

    // 4.7 회원 서재 (공개): 6.2와 같은 쿼리, 독서 기록은 포함하지 않음
    @Transactional(readOnly = true)
    public List<UserBookResponse> getUserBooks(Long memberId) {
        if (!memberRepository.existsById(memberId)) {
            throw memberNotFound();
        }
        return userBookService.findAll(memberId);
    }

    private static BusinessException memberNotFound() {
        return new BusinessException(ErrorCode.MEMBER_NOT_FOUND);
    }

    private Member authenticate(LoginRequest request){
        Member member = memberRepository.findByEmail(normalizeEmail(request.email())).orElseThrow(() -> new BusinessException(ErrorCode.INVALID_CREDENTIALS));

        if(!passwordEncoder.matches(request.password(), member.getPasswordHash())){
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        }
        return member;
    }
    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String issueToken(Long memberId, String tokenType, Duration ttl) {
        Instant now = Instant.now();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(memberId.toString())
                .issuedAt(now)
                .expiresAt(now.plus(ttl))
                .id(UUID.randomUUID().toString())
                .claim("token_type", tokenType)
                .build();

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();

        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims))
                .getTokenValue();
    }


}
