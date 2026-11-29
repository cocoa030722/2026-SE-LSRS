package com.se.lsrs.user.dto;

import com.se.lsrs.user.domain.Role;

import jakarta.validation.constraints.NotNull;

/** 권한 부여·회수 요청 {role} (설계서 4장, US-16). ADMIN 이면 부여, STUDENT 면 회수다. */
public record RoleChangeRequest(@NotNull(message = "변경할 역할을 선택해 주세요.") Role role) {

}
