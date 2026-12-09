package com.se.lsrs.user.dto;

/**
 * US-03 비밀번호 변경 요청 DTO
 */
public record ChangePasswordRequest(
        String currentPassword,
        String newPassword
) {
}
