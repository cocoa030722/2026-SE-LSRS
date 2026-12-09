package com.se.lsrs.user.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.se.lsrs.user.service.PasswordResetMailService;
import com.se.lsrs.user.service.PasswordResetService;

@RestController
@RequestMapping("/api/auth/password-reset")
public class PasswordResetController {

    private final PasswordResetMailService mailService;
    private final PasswordResetService resetService;

    public PasswordResetController(
            PasswordResetMailService mailService,
            PasswordResetService resetService) {

        this.mailService = mailService;
        this.resetService = resetService;
    }

    /**
     * US-03 AC3, AC4
     * 비밀번호 재설정 이메일 요청
     */
    @PostMapping
    public ResponseEntity<String> requestPasswordReset(
            @RequestBody Map<String, String> request) {

        mailService.requestReset(request.get("email"));

        // 계정 존재 여부와 관계없이 동일한 응답
        return ResponseEntity.ok(
                "해당 이메일로 등록된 계정이 있다면 "
                        + "비밀번호 재설정 안내 메일을 발송했습니다."
        );
    }

    /**
     * US-03 AC3
     * 재설정 토큰으로 새 비밀번호 설정
     */
    @PutMapping
    public ResponseEntity<String> resetPassword(
            @RequestBody Map<String, String> request) {

        resetService.resetPassword(
                request.get("token"),
                request.get("newPassword")
        );

        return ResponseEntity.ok(
                "비밀번호가 재설정되었습니다. 다시 로그인해주세요."
        );
    }
}
