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
@RequestMapping("/api/admin/checkins")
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
     * POST /api/admin/checkins/qr
     */
    @PostMapping("/qr")
    public CheckInResponse checkIn(
            @Valid @RequestBody CheckInRequest request) {

        return checkInService.checkIn(request.qrToken());
    }
}
