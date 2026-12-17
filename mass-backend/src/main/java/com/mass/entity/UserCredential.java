package com.mass.entity;

import com.baomidou.mybatisplus.annotation.*;
import java.time.Instant;
import lombok.Data;

/** 持久化实体：本地登录用户名及强密码哈希。 */
@Data
@TableName("mass_user_credential")
public class UserCredential {

  @TableId(value = "user_id", type = IdType.INPUT)
  private Long userId;

  private String username;

  private String passwordHash;

  @TableField(updateStrategy = FieldStrategy.NEVER)
  private Instant createdAt;

  @TableField(insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
  private Instant updatedAt;
}
