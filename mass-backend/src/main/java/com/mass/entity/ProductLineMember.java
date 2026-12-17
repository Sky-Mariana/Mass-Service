package com.mass.entity;

import com.baomidou.mybatisplus.annotation.*;
import java.time.Instant;
import lombok.Data;

/** 持久化实体：产线与产品经理联合主键成员映射。 */
@Data
@TableName("mass_product_line_member")
public class ProductLineMember {

  private Long productLineId;

  private Long userId;

  private Integer isActive;

  @TableField(updateStrategy = FieldStrategy.NEVER)
  private Instant createdAt;

  @TableField(insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
  private Instant updatedAt;
}
