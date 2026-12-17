package com.mass.dto;

import java.time.Instant;

/** 需求操作响应与幂等快照，包含状态、版本、批次、轮次和服务端时间。 */
public record RequirementActionResponse(
    Long requirementId,
    String requirementNo,
    String status,
    Long rowVersion,
    int submissionNo,
    int roundNo,
    Instant serverTime,
    Instant nextAllowedAt) {}
