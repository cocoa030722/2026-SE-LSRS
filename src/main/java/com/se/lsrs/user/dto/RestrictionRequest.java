package com.se.lsrs.user.dto;

import java.time.LocalDateTime;

import jakarta.validation.constraints.NotNull;

/**
 * 이용 제한 수동 설정 {until} (US-13 AC2). 현재 이후인지는 AdminStudentService 가 검사한다 (AC3).
 *
 * @param until 제한 해제 시각 (yyyy-MM-ddTHH:mm:ss)
 */
public record RestrictionRequest(@NotNull(message = "해제일을 입력해 주세요.") LocalDateTime until) {

}
