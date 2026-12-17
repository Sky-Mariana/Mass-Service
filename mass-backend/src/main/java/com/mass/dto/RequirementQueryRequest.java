package com.mass.dto;

import com.mass.enums.RequirementStatus;
import jakarta.validation.constraints.*;
import lombok.Data;

/** 需求过滤分页参数，限制页大小并检查偏移溢出。 */
@Data
public class RequirementQueryRequest {

  @Min(1)
  private int page = 1;

  @Min(1)
  @Max(100)
  private int pageSize = 20;

  @Size(max = 200)
  private String keyword;

  private RequirementStatus status;

  @Positive private Long productLineId;

  /** 所属类：RequirementQueryRequest。 用途：在溢出检查下计算分页偏移。 */
  public int getOffset() {
    try {
      return Math.multiplyExact(page - 1, pageSize);
    } catch (ArithmeticException e) {
      throw com.mass.common.exception.BusinessException.bad("分页范围过大");
    }
  }
}
