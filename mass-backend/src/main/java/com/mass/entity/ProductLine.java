package com.mass.entity;

import com.baomidou.mybatisplus.annotation.*;
import java.time.Instant;
import lombok.Data;

/** 持久化实体：产线和唯一当前产品 Leader。 */
@Data
@TableName("mass_product_line")
public class ProductLine {

  @TableId(value = "id", type = IdType.AUTO)
  private Long id;

  private String lineCode;

  private String lineName;

  private Long leaderUserId;

  private Integer isActive;

  @TableField(updateStrategy = FieldStrategy.NEVER)
  private Instant createdAt;

  @TableField(insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
  private Instant updatedAt;
}
