package com.se.lsrs.user.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.se.lsrs.user.service.AuthService;
import com.se.lsrs.user.service.AuthSessionService;
import com.se.lsrs.user.service.VerificationMailService;
import com.se.lsrs.user.dto.AuthTokensResponse;
import org.springframework.http.HttpStatus;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final AuthSessionService authSessionService;
    private final VerificationMailService verificationMailService;

    public AuthController(AuthService authService, AuthSessionService authSessionService,
            VerificationMailService verificationMailService) {
        this.authService = authService;
        this.authSessionService = authSessionService;
        this.verificationMailService = verificationMailService;
    }

    @PostMapping("/signup")
    public ResponseEntity<String> signup(@RequestBody Map<String, String> request) {
        String loginId = request.get("loginId");
        String email = request.get("email");
        String password = request.get("password");

        verificationMailService.signupAndSend(loginId, email, password);

        return ResponseEntity.ok("회원가입이 완료되었습니다. 이메일로 받은 링크를 열어 인증을 진행해주세요.");
    }

    @GetMapping("/verify-email")
    public ResponseEntity<String> verifyEmail(@RequestParam String token) {
        authService.verifyEmail(token);

        return ResponseEntity.ok("이메일 인증이 완료되었습니다.");
    }

    @PostMapping("/login")
    public ResponseEntity<AuthTokensResponse> login(@RequestBody Map<String, String> request) {
        return ResponseEntity.ok(authSessionService.login(
                request.get("loginId"), request.get("password")));
    }

    /** US-02 AC1: 이전 Refresh Token을 소진하고 새 Access/Refresh 쌍 발급. */
    @PostMapping("/token/refresh")
    public ResponseEntity<AuthTokensResponse> refresh(@RequestBody Map<String, String> request) {
        return ResponseEntity.ok(authSessionService.refresh(request.get("refreshToken")));
    }

    /** US-02 AC3: 현재 세션의 Refresh Token을 서버에서 폐기. */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestBody Map<String, String> request) {
        authSessionService.logout(request.get("refreshToken"));
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }
}
