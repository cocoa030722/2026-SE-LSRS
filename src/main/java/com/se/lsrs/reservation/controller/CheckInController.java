package com.se.lsrs.reservation.controller;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.se.lsrs.reservation.dto.CheckInResponse;
import com.se.lsrs.reservation.service.CheckInService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

@RestController
@RequestMapping("/api/check-ins")
public class CheckInController {

    private final CheckInService checkInService;

    public CheckInController(CheckInService checkInService) {
        this.checkInService = checkInService;
    }

    public record CheckInRequest(
            @NotBlank String qrToken
    ) {
    }

    /**
     * POST /api/check-ins (설계서 4장, US-09).
     * 사용자 JWT가 아닌 단말기 키(X-Device-Key)로 인증한다. 검사는 DeviceKeyFilter·SecurityConfig가 한다.
     */
    @PostMapping
    public CheckInResponse checkIn(
            @Valid @RequestBody CheckInRequest request) {

        return checkInService.checkIn(request.qrToken());
    }
}
