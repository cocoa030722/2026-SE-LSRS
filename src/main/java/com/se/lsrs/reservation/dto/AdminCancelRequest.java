package com.se.lsrs.reservation.dto;

import com.se.lsrs.reservation.domain.CancelReason;

import jakarta.validation.constraints.NotNull;

/**
 * 관리자 강제 취소 요청 (FR-X-21·22, US-14 AC2·3).
 * 사유가 없으면 처리하지 않는다 (AC2). 패널티 부여 여부도 명시해야 한다.
 */
public record AdminCancelRequest(@NotNull(message = "강제 취소 사유를 선택해 주세요.") CancelReason reason,
		@NotNull(message = "노쇼 패널티 부여 여부를 선택해 주세요.") Boolean applyPenalty) {

}
