package com.mass.dto;

import jakarta.validation.constraints.*;

/** 用户名密码登录请求，用户名区分大小写。 */
public record LoginRequest(
    @NotBlank @Size(max = 128) @Pattern(regexp = "\\S(?:.*\\S)?") String username,
    @NotBlank @Size(max = 200) String password) {}
