package com.mass.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** 集中定义需求写操作及批量审批的校验请求。 */
public final class RequirementRequests {

  /** 所属类：RequirementRequests。 用途：初始化该类型依赖及内部状态。 */
  private RequirementRequests() {}

  /** 需求业务内容，包括产线、诉求、文档、上线范围和首次评审排期。 */
  public record Content(
      @NotNull @Positive Long productLineId,
      @NotBlank @Size(max = 200) String title,
      @NotBlank @Size(max = 200) String businessParty,
      @NotBlank @Size(max = 10000) String businessDemand,
      @NotBlank @Size(max = 2048) String documentUrl,
      @NotNull LocalDate expectedLaunchStartDate,
      @NotNull LocalDate expectedLaunchEndDate,
      @NotNull OffsetDateTime reviewScheduledAt) {}

  /** 首次提报请求及客户端幂等键。 */
  public record Create(
      @NotNull @Valid Content content,
      @NotBlank @Size(max = 100) @Pattern(regexp = "[A-Za-z0-9._:-]+") String operationKey) {}

  /** 驳回重提请求，包含原批次、版本和修改后的业务内容。 */
  public record Resubmit(
      @NotNull @Valid Content content,
      @Positive int submissionNo,
      @NotNull @PositiveOrZero Long rowVersion,
      @NotBlank @Size(max = 100) @Pattern(regexp = "[A-Za-z0-9._:-]+") String operationKey) {}

  /** 单条审批请求，包含批次、版本、操作键和驳回原因。 */
  public record Decision(
      @Positive int submissionNo,
      @NotNull @PositiveOrZero Long rowVersion,
      @NotBlank @Size(max = 100) @Pattern(regexp = "[A-Za-z0-9._:-]+") String operationKey,
      @Size(max = 10000) String rejectionReason) {}

  /** 加急请求，包含当前提交批次和操作键。 */
  public record Urge(
      @Positive int submissionNo,
      @NotBlank @Size(max = 100) @Pattern(regexp = "[A-Za-z0-9._:-]+") String operationKey) {}

  /** 评审录入请求，包含批次、轮次、版本、结果和说明。 */
  public record Review(
      @Positive int submissionNo,
      @Positive int roundNo,
      @NotNull @PositiveOrZero Long rowVersion,
      @NotBlank @Size(max = 100) @Pattern(regexp = "[A-Za-z0-9._:-]+") String operationKey,
      @NotNull ReviewResult result,
      @Size(max = 10000) String resultNote) {}

  /** 限定评审结果为通过或不通过。 */
  public enum ReviewResult {
    PASSED,
    FAILED
  }

  /** 批量审批中的单条需求与审批参数。 */
  public record BatchItem(
      @NotNull @Positive Long requirementId, @NotNull @Valid Decision decision) {}

  /** 批量审批请求及可配置的共用驳回原因。 */
  public record Batch(
      @NotEmpty @Size(max = 100) List<@Valid BatchItem> items,
      @Size(max = 10000) String sharedRejectionReason) {}
}
