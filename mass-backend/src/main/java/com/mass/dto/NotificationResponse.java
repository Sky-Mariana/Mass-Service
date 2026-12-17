package com.mass.dto;

import com.mass.entity.Notification;
import com.mass.entity.RequirementEvent;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** 通知对接 DTO，统一 REST 列表与实时推送字段，已读标志只由持久化 read_at 推导。 */
public record NotificationResponse(
    @Schema(type = "string", description = "通知主键，按字符串传输以保留 BIGINT 精度") Long notificationId,
    @Schema(type = "string", description = "关联需求主键，按字符串传输") Long requirementId,
    String eventType,
    String title,
    String body,
    Instant createdAt,
    boolean read) {

  /** 所属类：NotificationResponse。用途：将已落库的消息及其业务事件映射为客户端协议，不改变已读状态。 */
  public static NotificationResponse from(Notification notification, RequirementEvent event) {
    return new NotificationResponse(
        notification.getId(),
        event.getRequirementId(),
        event.getEventType(),
        notification.getTitle(),
        notification.getBody(),
        notification.getCreatedAt(),
        notification.getReadAt() != null);
  }
}
