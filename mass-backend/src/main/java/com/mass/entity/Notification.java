package com.mass.entity;

import com.baomidou.mybatisplus.annotation.*;
import java.time.Instant;
import lombok.Data;

/** 持久化实体：接收人独立站内消息及首次已读时间。 */
@Data
@TableName("mass_notification")
public class Notification {

  @TableId(value = "id", type = IdType.AUTO)
  private Long id;

  private Long eventId;

  private Long recipientUserId;

  private String title;

  private String body;

  private Instant readAt;

  @TableField(updateStrategy = FieldStrategy.NEVER)
  private Instant createdAt;
}
