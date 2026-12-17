package com.mass.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mass.common.exception.BusinessException;
import com.mass.common.util.DigestUtils;
import com.mass.config.MassProperties;
import com.mass.dto.RequirementActionResponse;
import com.mass.dto.RequirementRequests;
import com.mass.entity.ProductLine;
import com.mass.entity.ProductLineMember;
import com.mass.entity.Requirement;
import com.mass.entity.RequirementEvent;
import com.mass.entity.RequirementReviewRound;
import com.mass.entity.RequirementSubmission;
import com.mass.entity.RequirementUrgeLog;
import com.mass.entity.User;
import com.mass.entity.UserRole;
import com.mass.mapper.ProductLineMapper;
import com.mass.mapper.ProductLineMemberMapper;
import com.mass.mapper.RequirementEventMapper;
import com.mass.mapper.RequirementMapper;
import com.mass.mapper.RequirementReviewRoundMapper;
import com.mass.mapper.RequirementSubmissionMapper;
import com.mass.mapper.RequirementUrgeLogMapper;
import com.mass.mapper.UserMapper;
import com.mass.mapper.UserRoleMapper;
import com.mass.model.AuthenticatedUser;
import com.mass.policy.RequirementPolicy;
import com.mass.service.RequirementCommandService;
import com.mass.service.RequirementEventService;
import java.time.*;
import java.util.*;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** 服务实现类，实现 RequirementCommandService。 用行锁、版本校验、事件幂等和单事务编排需求写操作及通知。 */
@Service
@RequiredArgsConstructor
public class RequirementCommandServiceImpl implements RequirementCommandService {

  private final RequirementMapper requirements;

  private final RequirementSubmissionMapper submissions;

  private final RequirementReviewRoundMapper reviews;

  private final RequirementUrgeLogMapper urges;

  private final RequirementEventMapper events;

  private final ProductLineMapper lines;

  private final ProductLineMemberMapper members;

  private final UserMapper users;

  private final UserRoleMapper roles;

  private final RequirementEventService eventService;

  private final RequirementPolicy policy;

  private final MassProperties properties;

  private final ObjectMapper json;

  private final TransactionTemplate transactions;

  private final Clock clock;

  /**
   * 所属类：RequirementCommandServiceImpl。 用途：校验产品经理及产线成员，创建需求、审批快照、SUBMITTED 事件及 Leader 消息；所有写入共用一个事务。
   */
  @Override
  public RequirementActionResponse create(
      AuthenticatedUser actor, RequirementRequests.Create input) {
    policy.content(input.content());
    return execute(
        actor,
        "CREATE",
        null,
        input.operationKey(),
        input,
        () -> {
          Long leader = eligible(actor, input.content().productLineId());
          Instant now = clock.instant();
          Requirement r = new Requirement();
          r.setRequirementNo("M" + UUID.randomUUID().toString().replace("-", ""));
          r.setApplicantUserId(actor.userId());
          apply(r, input.content());
          r.setStatus("PENDING_APPROVAL");
          r.setCurrentSubmissionNo(1);
          r.setCurrentReviewRoundNo(0);
          r.setLatestSubmittedAt(now);
          r.setRowVersion(0L);
          requirements.insert(r);
          submit(r, actor, leader, now);
          return complete(
              actor,
              "CREATE",
              null,
              input.operationKey(),
              input,
              r,
              "SUBMITTED",
              null,
              now,
              null,
              leader);
        });
  }

  /** 所属类：RequirementCommandServiceImpl。 用途：仅允许本人重提已驳回需求；保留 ID、编号和加急时间，增加批次并重新快照 Leader 和审批期限。 */
  @Override
  public RequirementActionResponse resubmit(
      AuthenticatedUser actor, long id, RequirementRequests.Resubmit input) {
    policy.content(input.content());
    return execute(
        actor,
        "RESUBMIT",
        id,
        input.operationKey(),
        input,
        () -> {
          Requirement r = locked(id);
          policy.owner(actor, r);
          policy.revision(r, input.submissionNo(), input.rowVersion());
          policy.state(r, "REJECTED");
          Long leader = eligible(actor, input.content().productLineId());
          Instant now = clock.instant();
          String before = r.getStatus();
          apply(r, input.content());
          r.setCurrentSubmissionNo(r.getCurrentSubmissionNo() + 1);
          r.setCurrentReviewRoundNo(0);
          r.setStatus("PENDING_APPROVAL");
          r.setLatestSubmittedAt(now);
          save(r);
          submit(r, actor, leader, now);
          return complete(
              actor,
              "RESUBMIT",
              id,
              input.operationKey(),
              input,
              r,
              "RESUBMITTED",
              before,
              now,
              null,
              leader);
        });
  }

  /** 所属类：RequirementCommandServiceImpl。 用途：按需求到提交批次顺序加锁，校验指派审批人、状态、版本；通过则创建首轮评审，驳回则保存原因。 */
  @Override
  public RequirementActionResponse decide(
      AuthenticatedUser actor, long id, RequirementRequests.Decision input, boolean approve) {
    String action = approve ? "APPROVE" : "REJECT";
    if (!approve && (input.rejectionReason() == null || input.rejectionReason().isBlank()))
      throw BusinessException.bad("驳回原因不能为空");
    if (approve && input.rejectionReason() != null) throw BusinessException.bad("审批通过不能填写驳回原因");
    return execute(
        actor,
        action,
        id,
        input.operationKey(),
        input,
        () -> {
          Requirement r = locked(id);
          RequirementSubmission s = submissions.lock(id, r.getCurrentSubmissionNo());
          policy.approver(actor, s);
          policy.revision(r, input.submissionNo(), input.rowVersion());
          policy.state(r, "PENDING_APPROVAL");
          if (!"PENDING".equals(s.getDecision())) throw BusinessException.conflict("此批次已完成审批");
          Instant now = clock.instant();
          String before = r.getStatus();
          s.setDecision(approve ? "APPROVED" : "REJECTED");
          s.setDecidedByUserId(actor.userId());
          s.setDecidedAt(now);
          s.setRejectionReason(approve ? null : input.rejectionReason());
          s.setApprovalOperationKey(input.operationKey());
          submissions.updateById(s);
          r.setStatus(approve ? "PENDING_REVIEW" : "REJECTED");
          if (approve) {
            r.setCurrentReviewRoundNo(1);
            reviews.insert(round(r, 1, r.getReviewScheduledAt()));
          }
          save(r);
          return complete(
              actor,
              action,
              id,
              input.operationKey(),
              input,
              r,
              approve ? "APPROVED" : "REJECTED",
              before,
              now,
              null,
              r.getApplicantUserId());
        });
  }

  /** 所属类：RequirementCommandServiceImpl。 用途：仅允许提需人录入当前未完成轮次；失败新增下一轮，通过进入已评审终态。 */
  @Override
  public RequirementActionResponse review(
      AuthenticatedUser actor, long id, RequirementRequests.Review input) {
    if (input.result() == RequirementRequests.ReviewResult.FAILED
        && properties.isReviewNoteRequiredOnFailure()
        && (input.resultNote() == null || input.resultNote().isBlank()))
      throw BusinessException.bad("评审不通过说明不能为空");
    return execute(
        actor,
        "REVIEW",
        id,
        input.operationKey(),
        input,
        () -> {
          Requirement r = locked(id);
          policy.owner(actor, r);
          policy.revision(r, input.submissionNo(), input.rowVersion());
          policy.state(r, "PENDING_REVIEW", "PENDING_RE_REVIEW");
          RequirementSubmission s = submissions.lock(id, r.getCurrentSubmissionNo());
          if (!"APPROVED".equals(s.getDecision())) throw BusinessException.conflict("提交批次尚未审批通过");
          if (r.getCurrentReviewRoundNo() != input.roundNo())
            throw BusinessException.conflict("评审轮次已变化");
          RequirementReviewRound round = reviews.lock(id, input.submissionNo(), input.roundNo());
          if (round == null || round.getResult() != null)
            throw BusinessException.conflict("本轮评审已录入或不存在");
          Instant now = clock.instant();
          String before = r.getStatus();
          round.setResult(input.result().name());
          round.setResultNote(input.resultNote());
          round.setResultRecordedAt(now);
          round.setResultRecordedByUserId(actor.userId());
          round.setOperationKey(input.operationKey());
          reviews.updateById(round);
          boolean passed = input.result() == RequirementRequests.ReviewResult.PASSED;
          r.setStatus(passed ? "REVIEWED" : "PENDING_RE_REVIEW");
          if (!passed) {
            r.setCurrentReviewRoundNo(input.roundNo() + 1);
            reviews.insert(round(r, r.getCurrentReviewRoundNo(), null));
          }
          save(r);
          // Review notifications have no confirmed recipient rule in V0.0.1. Preserve the event
          // only.
          return complete(
              actor,
              "REVIEW",
              id,
              input.operationKey(),
              input,
              r,
              passed ? "REVIEW_PASSED" : "REVIEW_FAILED",
              before,
              now,
              null);
        });
  }

  /** 所属类：RequirementCommandServiceImpl。 用途：锁需求后读取服务端时间；检查本人、批次及三十秒冷却，再原子保存加急记录、事件及 Leader 强提醒。 */
  @Override
  public RequirementActionResponse urge(
      AuthenticatedUser actor, long id, RequirementRequests.Urge input) {
    return execute(
        actor,
        "URGE",
        id,
        input.operationKey(),
        input,
        () -> {
          Requirement r = locked(id);
          policy.owner(actor, r);
          if (r.getCurrentSubmissionNo() != input.submissionNo())
            throw BusinessException.conflict("提交批次已变化");
          if (!properties.getUrgeStatuses().contains(r.getStatus()))
            throw BusinessException.conflict("当前状态不可加急");
          RequirementSubmission s = submissions.lock(id, r.getCurrentSubmissionNo());
          Instant now = clock.instant();
          if (r.getLastUrgedAt() != null
              && now.isBefore(r.getLastUrgedAt().plus(properties.getUrgeCooldown())))
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "每30秒可加急一次");
          r.setLastUrgedAt(now);
          save(r);
          RequirementUrgeLog log = new RequirementUrgeLog();
          log.setRequirementId(id);
          log.setSubmissionNo(input.submissionNo());
          log.setActorUserId(actor.userId());
          log.setOperationKey(input.operationKey());
          log.setUrgedAt(now);
          urges.insert(log);
          return complete(
              actor,
              "URGE",
              id,
              input.operationKey(),
              input,
              r,
              "URGED",
              r.getStatus(),
              now,
              now.plus(properties.getUrgeCooldown()),
              s.getAssignedApproverUserId());
        });
  }

  /** 所属类：RequirementCommandServiceImpl。 用途：统一事务与幂等入口；先重放同一请求，再加锁执行业务；首次提报事件唯一键冲突时回滚并读取胜出结果。 */
  private RequirementActionResponse execute(
      AuthenticatedUser actor,
      String action,
      Long id,
      String operationKey,
      Object request,
      Supplier<RequirementActionResponse> body) {
    String key = key(actor, action, id, operationKey);
    RequirementActionResponse replay = replay(key, request);
    if (replay != null) return replay;
    try {
      return transactions.execute(
          status -> {
            // Updates on the same requirement serialize before replay/state checks.
            if (id != null) locked(id);
            RequirementActionResponse inside = replay(key, request);
            return inside != null ? inside : body.get();
          });
    } catch (DuplicateKeyException e) {
      RequirementActionResponse afterRace = replay(key, request);
      if (afterRace != null) return afterRace;
      throw e;
    }
  }

  /** 所属类：RequirementCommandServiceImpl。 用途：按事件键读取原响应，比较请求摘要，拒绝同一幂等键携带不同内容的请求。 */
  private RequirementActionResponse replay(String key, Object request) {
    RequirementEvent event =
        events.selectOne(new QueryWrapper<RequirementEvent>().eq("event_key", key));
    if (event == null) return null;
    try {
      var detail = json.readTree(event.getDetail());
      if (!Objects.equals(detail.path("requestHash").asText(), fingerprint(request)))
        throw BusinessException.conflict("幂等键已用于不同的请求内容");
      return json.treeToValue(detail.get("result"), RequirementActionResponse.class);
    } catch (BusinessException e) {
      throw e;
    } catch (Exception e) {
      throw new IllegalStateException("Invalid event result", e);
    }
  }

  /**
   * 所属类：RequirementCommandServiceImpl。 用途：保存请求摘要和响应快照，并调用 RequirementEventService
   * 将事件、消息、投递任务纳入当前事务。
   */
  private RequirementActionResponse complete(
      AuthenticatedUser actor,
      String action,
      Long originalId,
      String operationKey,
      Object request,
      Requirement r,
      String eventType,
      String before,
      Instant now,
      Instant next,
      Long... recipients) {
    RequirementActionResponse result =
        new RequirementActionResponse(
            r.getId(),
            r.getRequirementNo(),
            r.getStatus(),
            r.getRowVersion(),
            r.getCurrentSubmissionNo(),
            r.getCurrentReviewRoundNo(),
            now,
            next);
    Integer roundNo = request instanceof RequirementRequests.Review v ? v.roundNo() : null;
    eventService.record(
        r,
        key(actor, action, originalId, operationKey),
        eventType,
        actor.userId(),
        before,
        roundNo,
        Map.of("requestHash", fingerprint(request), "result", result),
        now,
        recipients);
    return result;
  }

  /** 所属类：RequirementCommandServiceImpl。 用途：按用户、动作、业务对象和客户端操作键生成固定长度唯一事件键。 */
  private String key(AuthenticatedUser actor, String action, Long id, String operationKey) {
    return "op:"
        + DigestUtils.sha256(actor.userId() + ":" + action + ":" + id + ":" + operationKey);
  }

  /** 所属类：RequirementCommandServiceImpl。 用途：计算请求内容的 SHA-256 摘要，检测操作键是否被用于不同参数。 */
  private String fingerprint(Object request) {
    try {
      return DigestUtils.sha256(json.writeValueAsString(request));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  /** 所属类：RequirementCommandServiceImpl。 用途：调用 RequirementMapper.lock 获取需求排他锁，不存在时返回业务错误。 */
  private Requirement locked(long id) {
    Requirement r = requirements.lock(id);
    if (r == null) throw BusinessException.hidden();
    return r;
  }

  /** 所属类：RequirementCommandServiceImpl。 用途：显式增加 rowVersion 并更新需求当前信息，防止旧页面覆盖新状态。 */
  private void save(Requirement r) {
    r.setRowVersion(r.getRowVersion() + 1);
    requirements.updateById(r);
  }

  /** 所属类：RequirementCommandServiceImpl。 用途：检查有效产线、产品成员关系、有效 Leader 及其角色，确定当前提交的指派审批人。 */
  private Long eligible(AuthenticatedUser actor, Long lineId) {
    if (!actor.has("PRODUCT_MANAGER")) throw BusinessException.forbidden();
    ProductLine line = lines.selectById(lineId);
    if (line == null || line.getIsActive() != 1) throw BusinessException.bad("产线不存在或已停用");
    if (members.selectCount(
            new QueryWrapper<ProductLineMember>()
                .eq("product_line_id", lineId)
                .eq("user_id", actor.userId())
                .eq("is_active", 1))
        == 0) throw BusinessException.forbidden();
    User leader = users.selectById(line.getLeaderUserId());
    if (leader == null
        || leader.getIsActive() != 1
        || roles.selectCount(
                new QueryWrapper<UserRole>()
                    .eq("user_id", leader.getId())
                    .eq("role_code", "PRODUCT_LEADER"))
            == 0) throw BusinessException.conflict("产线缺少有效的产品 Leader");
    return leader.getId();
  }

  /** 所属类：RequirementCommandServiceImpl。 用途：映射已校验的业务内容，并把带时区排期转换为 UTC Instant。 */
  private void apply(Requirement r, RequirementRequests.Content input) {
    r.setProductLineId(input.productLineId());
    r.setTitle(input.title());
    r.setBusinessParty(input.businessParty());
    r.setBusinessDemand(input.businessDemand());
    r.setDocumentUrl(input.documentUrl());
    r.setExpectedLaunchStartDate(input.expectedLaunchStartDate());
    r.setExpectedLaunchEndDate(input.expectedLaunchEndDate());
    r.setReviewScheduledAt(input.reviewScheduledAt().toInstant());
  }

  /** 所属类：RequirementCommandServiceImpl。 用途：保存当前审批批次、业务内容快照、指派审批人及提交时的超时阈值快照。 */
  private void submit(Requirement r, AuthenticatedUser actor, Long leader, Instant now) {
    RequirementSubmission s = new RequirementSubmission();
    s.setRequirementId(r.getId());
    s.setSubmissionNo(r.getCurrentSubmissionNo());
    s.setSubmittedByUserId(actor.userId());
    s.setAssignedApproverUserId(leader);
    s.setSubmittedAt(now);
    s.setApprovalTimeoutSeconds(Math.toIntExact(properties.getApprovalTimeout().toSeconds()));
    s.setApprovalDueAt(now.plus(properties.getApprovalTimeout()));
    s.setDecision("PENDING");
    try {
      var snapshot = new LinkedHashMap<String, Object>();
      snapshot.put("title", r.getTitle());
      snapshot.put("businessParty", r.getBusinessParty());
      snapshot.put("businessDemand", r.getBusinessDemand());
      snapshot.put("documentUrl", r.getDocumentUrl());
      snapshot.put("productLineId", r.getProductLineId());
      snapshot.put("expectedLaunchStartDate", r.getExpectedLaunchStartDate());
      snapshot.put("expectedLaunchEndDate", r.getExpectedLaunchEndDate());
      snapshot.put("reviewScheduledAt", r.getReviewScheduledAt());
      s.setContentSnapshot(json.writeValueAsString(snapshot));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
    submissions.insert(s);
  }

  /** 所属类：RequirementCommandServiceImpl。 用途：构造当前提交批次下尚未录入结果的评审轮次。 */
  private RequirementReviewRound round(Requirement r, int number, Instant schedule) {
    RequirementReviewRound round = new RequirementReviewRound();
    round.setRequirementId(r.getId());
    round.setSubmissionNo(r.getCurrentSubmissionNo());
    round.setRoundNo(number);
    round.setScheduledAt(schedule);
    return round;
  }
}
