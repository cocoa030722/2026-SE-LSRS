package com.se.lsrs.user.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * US-01 AC1: 회원가입 후 이메일 인증 링크를 보낸다.
 *
 * 가입(AuthService.signup)의 트랜잭션이 끝난 뒤 보낸다. 메일 서버가 느리거나 실패해도
 * 가입 트랜잭션을 붙잡지 않는다. 비밀번호 재설정 메일(PasswordResetMailService)과 같은 구조다.
 * 발송에 실패하면 계정은 PENDING 으로 남고 오류를 기록한다.
 */
@Service
public class VerificationMailService {

    private static final Logger log = LoggerFactory.getLogger(VerificationMailService.class);

    private final AuthService authService;
    private final JavaMailSender mailSender;
    private final String frontendBaseUrl;
    private final String fromAddress;

    public VerificationMailService(
            AuthService authService,
            JavaMailSender mailSender,
            @Value("${app.frontend-base-url}") String frontendBaseUrl,
            @Value("${app.mail.from}") String fromAddress) {
        this.authService = authService;
        this.mailSender = mailSender;
        this.frontendBaseUrl = frontendBaseUrl;
        this.fromAddress = fromAddress;
    }

    public void signupAndSend(String loginId, String email, String rawPassword) {
        String token = authService.signup(loginId, email, rawPassword);

        // 화면의 이메일 인증 페이지가 ?token= 값을 미리 채운다 (VerifyEmailPage)
        String verifyUrl = UriComponentsBuilder
                .fromUriString(frontendBaseUrl)
                .path("/verify-email")
                .queryParam("token", token)
                .build()
                .toUriString();

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(email.trim());
        message.setSubject("[LSRS] 이메일 인증");
        message.setText("도서관 좌석 예약 시스템 가입을 완료하려면 아래 링크를 열어 인증해 주세요.\n\n"
                + verifyUrl
                + "\n\n이 링크는 24시간 동안 유효합니다.\n\n"
                + "본인이 가입하지 않았다면 이 메일을 무시하세요.");

        try {
            mailSender.send(message);
        } catch (MailException e) {
            log.error("이메일 인증 메일 발송 실패: loginId={}", loginId, e);
        }
    }
}
