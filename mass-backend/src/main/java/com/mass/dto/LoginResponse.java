package com.mass.dto;

import java.time.Instant;

/** 登录响应，包含随机 Token、过期时间及用户展示信息。 */
public record LoginResponse(String token, Instant expiresAt, AuthenticatedUserResponse user) {}
