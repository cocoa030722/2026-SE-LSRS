package com.se.lsrs.user.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;

import com.se.lsrs.user.security.DeviceKeyFilter;
import com.se.lsrs.user.repository.UserRepository;
import com.se.lsrs.user.security.JwtAuthenticationFilter;
import com.se.lsrs.user.security.JwtProvider;

import jakarta.servlet.http.HttpServletResponse;


@Configuration
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
	    HttpSecurity http,
            JwtProvider jwtProvider,
            UserRepository userRepository,
        @Value("${app.device.key:}") String deviceKey) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)
            .formLogin(AbstractHttpConfigurer::disable)
            .sessionManagement(session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/auth/**").permitAll()
                    // 처리하지 못한 예외는 /error 로 다시 보내진다. 막으면 500 이 401 "로그인이 필요합니다"로 바뀌고,
                    // 화면은 401 을 받으면 로그아웃시킨다. 오류 응답은 원래 상태 코드 그대로 보낸다.
                    .requestMatchers("/error").permitAll()
                    // US-09: 단말기 인증을 통과한 요청만 체크인 허용
                    .requestMatchers(HttpMethod.POST, "/api/check-ins")
                    .hasRole("DEVICE")

                    // 그 외 체크인 경로는 차단
                    .requestMatchers("/api/check-ins", "/api/check-ins/**")
                    .denyAll()

                    .requestMatchers("/api/admin/**").hasRole("ADMIN")

                    // FR-U-12·US-02 AC4: 좌석 예약 기능은 학생 전용이다. 관리자 토큰은 403.
                    // (화면도 같은 기준으로 막는다: routes.jsx 의 RequireAuth STUDENT)
                    .requestMatchers("/api/seats", "/api/seats/**",
                            "/api/reservations", "/api/reservations/**")
                    .hasRole("STUDENT")
                .anyRequest().authenticated()
	)
            .exceptionHandling(exception -> exception
                .authenticationEntryPoint((request, response, e) -> {
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    response.setContentType("application/json;charset=UTF-8");
                    response.getWriter().write(
                        "{\"code\":\"UNAUTHENTICATED\",\"message\":\"로그인이 필요합니다.\"}"
                    );
                })
                .accessDeniedHandler((request, response, e) -> {
                    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    response.setContentType("application/json;charset=UTF-8");
                    response.getWriter().write(
                        "{\"code\":\"ACCESS_DENIED\",\"message\":\"접근 권한이 없습니다.\"}"
                    );
                })
            )
            .addFilterBefore(
                new JwtAuthenticationFilter(jwtProvider, userRepository),
                UsernamePasswordAuthenticationFilter.class
            )
                .addFilterBefore(
                        new DeviceKeyFilter(deviceKey),
                        UsernamePasswordAuthenticationFilter.class
            );

        return http.build();
    }
}
