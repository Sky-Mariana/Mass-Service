package com.mass.dto;

/** 批量审批单条结果，包含需求标识、成功标志、失败原因和成功响应。 */
public record BatchApprovalItemResponse(
    Long requirementId,
    boolean success,
    int code,
    String message,
    RequirementActionResponse result) {}
