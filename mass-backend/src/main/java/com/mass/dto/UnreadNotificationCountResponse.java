package com.mass.dto;

/** 当前登录用户的持久化未读消息计数，按对接约定返回 count 字段。 */
public record UnreadNotificationCountResponse(int count) {}
