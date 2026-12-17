package com.mass.entity;

import com.baomidou.mybatisplus.annotation.*;
import java.time.Instant;
import lombok.Data;

/** 持久化实体：消息实时投递任务、重试次数及租约。 */
@Data
@TableName("mass_notification_delivery")
public class NotificationDelivery {

  @TableId(value = "notification_id", type = IdType.INPUT)
  private Long notificationId;

  private String dispatchStatus;

  private Integer attemptCount;

  private Instant nextAttemptAt;

  private String lockedBy;

  private Instant leaseExpiresAt;

  private Instant dispatchedAt;

  private String lastError;

  @TableField(updateStrategy = FieldStrategy.NEVER)
  private Instant createdAt;

  @TableField(insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
  private Instant updatedAt;
}
