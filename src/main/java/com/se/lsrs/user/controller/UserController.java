package com.se.lsrs.user.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.se.lsrs.user.dto.ChangePasswordRequest;
import com.se.lsrs.user.service.UserService;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    /**
     * US-03 비밀번호 변경
     */
    @PutMapping("/me/password")
    public ResponseEntity<String> changePassword(
            @AuthenticationPrincipal String loginId,
            @RequestBody ChangePasswordRequest request) {

        userService.changePassword(
                loginId,
                request.currentPassword(),
                request.newPassword()
        );

        return ResponseEntity.ok("비밀번호가 변경되었습니다. 다시 로그인해주세요.");
    }

    /**
     * US-04 회원 탈퇴
     */
    @DeleteMapping("/me")
    public ResponseEntity<String> withdraw(
            @AuthenticationPrincipal String loginId) {

        userService.withdraw(loginId);

        return ResponseEntity.ok("회원 탈퇴가 완료되었습니다.");
    }
}
