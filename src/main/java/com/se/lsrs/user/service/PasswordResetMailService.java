package com.se.lsrs.user.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

@Service
public class PasswordResetMailService {

    private static final Logger log =
            LoggerFactory.getLogger(PasswordResetMailService.class);

    private final PasswordResetService passwordResetService;
    private final JavaMailSender mailSender;
    private final String frontendBaseUrl;
    private final String fromAddress;

    public PasswordResetMailService(
            PasswordResetService passwordResetService,
            JavaMailSender mailSender,
            @Value("${app.frontend-base-url}") String frontendBaseUrl,
            @Value("${app.mail.from}") String fromAddress) {

        this.passwordResetService = passwordResetService;
        this.mailSender = mailSender;
        this.frontendBaseUrl = frontendBaseUrl;
        this.fromAddress = fromAddress;
    }

    /**
     * US-03: 비밀번호 재설정 이메일 발송
     */
    public void requestReset(String email) {

        passwordResetService.requestPasswordReset(email)
                .ifPresent(resetMail -> {

                    // 재설정 페이지 링크 생성
                    String resetUrl = UriComponentsBuilder
                            .fromUriString(frontendBaseUrl)
                            .path("/password-reset/confirm")
                            .queryParam("token", resetMail.token())
                            .build()
                            .toUriString();

                    SimpleMailMessage message =
                            new SimpleMailMessage();

                    message.setFrom(fromAddress);
                    message.setTo(resetMail.email());
                    message.setSubject("[LSRS] 비밀번호 재설정");
                    message.setText(
                            "비밀번호를 재설정하려면 아래 링크를 클릭하세요.\n\n"
                                    + resetUrl
                                    + "\n\n이 링크는 30분 동안 유효하며 "
                                    + "한 번만 사용할 수 있습니다.\n\n"
                                    + "본인이 요청하지 않았다면 무시하세요."
                    );

                    try {
                        mailSender.send(message);
                    } catch (MailException e) {
                        // 이메일 존재 여부가 응답으로 노출되지 않도록 한다.
                        // 운영 환경에서는 별도 발송 실패 모니터링이 필요하다.
                        log.error("비밀번호 재설정 이메일 발송 실패", e);
                    }
                });
    }
}
