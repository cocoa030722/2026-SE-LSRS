package com.se.lsrs.user.dto;

/** 로그인 및 재발급 응답: Access Token 1시간, Refresh Token 7일. */
public record AuthTokensResponse(String accessToken, String refreshToken) { }
