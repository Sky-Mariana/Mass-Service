package com.mass.job;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.mass.config.MassProperties;
import com.mass.entity.Requirement;
import com.mass.entity.RequirementSubmission;
import com.mass.mapper.RequirementMapper;
import com.mass.mapper.RequirementSubmissionMapper;
import com.mass.service.RequirementEventService;
import java.time.Clock;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** 扫描超时审批，按需求和提交顺序加锁，每批次只提醒一次并通知双方。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ApprovalOverdueJob {

  private final RequirementMapper requirements;

  private final RequirementSubmissionMapper submissions;

  private final RequirementEventService events;

  private final TransactionTemplate transactions;

  private final MassProperties properties;

  private final Clock clock;

  /** 所属类：ApprovalOverdueJob。 用途：由调度器触发，按配置开关执行业务任务。 */
  @Scheduled(fixedDelayString = "${mass.overdue-scan-ms:30000}")
  public void scheduled() {
    if (properties.isJobsEnabled()) scan();
  }

  /** 所属类：ApprovalOverdueJob。 用途：扫描超时批次，逐条按需求到提交顺序加锁复核；原子创建唯一超时事件、双方消息和标记。 */
  public int scan() {
    var candidates =
        submissions.selectList(
            new QueryWrapper<RequirementSubmission>()
                .eq("decision", "PENDING")
                .isNull("overdue_event_created_at")
                .lt("approval_due_at", clock.instant())
                .orderByAsc("approval_due_at", "id")
                .last("LIMIT " + properties.getJobBatchSize()));
    int count = 0;
    for (RequirementSubmission candidate : candidates) {
      try {
        Boolean created =
            transactions.execute(
                status -> {
                  Requirement r = requirements.lock(candidate.getRequirementId());
                  RequirementSubmission s =
                      submissions.lock(candidate.getRequirementId(), candidate.getSubmissionNo());
                  var now = clock.instant();
                  if (r == null
                      || !"PENDING_APPROVAL".equals(r.getStatus())
                      || r.getCurrentSubmissionNo() != s.getSubmissionNo()
                      || !"PENDING".equals(s.getDecision())
                      || s.getOverdueEventCreatedAt() != null
                      || !now.isAfter(s.getApprovalDueAt())) return false;
                  events.record(
                      r,
                      "overdue:" + s.getId(),
                      "APPROVAL_OVERDUE",
                      null,
                      r.getStatus(),
                      null,
                      Map.of("approvalTimeoutSeconds", s.getApprovalTimeoutSeconds()),
                      now,
                      s.getAssignedApproverUserId(),
                      r.getApplicantUserId());
                  s.setOverdueEventCreatedAt(now);
                  submissions.updateById(s);
                  return true;
                });
        if (Boolean.TRUE.equals(created)) count++;
      } catch (Exception e) {
        log.error("Overdue scan failed submissionId={}", candidate.getId(), e);
      }
    }
    return count;
  }
}
