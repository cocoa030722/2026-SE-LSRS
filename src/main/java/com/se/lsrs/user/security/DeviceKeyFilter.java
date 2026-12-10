package com.se.lsrs.user.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * US-09: 체크인 단말기 인증 필터
 *
 * POST /api/check-ins 요청에 대해서만
 * X-Device-Key 헤더를 검증한다.
 */
public class DeviceKeyFilter extends OncePerRequestFilter {

    private static final String HEADER_NAME = "X-Device-Key";

    private final byte[] expectedKey;

    public DeviceKeyFilter(String deviceKey) {
        this.expectedKey = deviceKey == null
                ? new byte[0]
                : deviceKey.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * QR 체크인 요청이 아니면 필터 검사 생략
     */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !isCheckInRequest(request);
    }

    /**
     * POST /api/check-ins 인지. 서블릿 경로(getServletPath)는 서블릿 매핑·테스트 환경(MockMvc)에 따라
     * 빈 문자열일 수 있으므로, 요청 URI 에서 컨텍스트 경로를 뺀 값으로 비교한다.
     * JwtAuthenticationFilter 도 같은 판정으로 이 요청을 JWT 검사에서 뺀다.
     */
    static boolean isCheckInRequest(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return "POST".equals(request.getMethod()) && "/api/check-ins".equals(path);
    }

    /**
     * 단말기 키 검증 및 인증 처리
     */
    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        String providedKey = request.getHeader(HEADER_NAME);

        boolean validKey = expectedKey.length >= 32
                && providedKey != null
                && MessageDigest.isEqual(
                expectedKey,
                providedKey.getBytes(StandardCharsets.UTF_8)
        );

        if (validKey) {
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(
                            "kiosk-device",
                            null,
                            List.of(
                                    new SimpleGrantedAuthority("ROLE_DEVICE")
                            )
                    );

            SecurityContextHolder.getContext()
                    .setAuthentication(authentication);
        }

        // 잘못된 키는 인증되지 않은 상태로 전달되어
        // SecurityConfig에서 접근이 거부된다.
        filterChain.doFilter(request, response);
    }
}
