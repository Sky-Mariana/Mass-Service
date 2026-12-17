package com.mass.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.mass.common.exception.BusinessException;
import com.mass.common.response.PageResult;
import com.mass.config.MassProperties;
import com.mass.dto.RequirementQueryRequest;
import com.mass.dto.RequirementViewResponse;
import com.mass.entity.Requirement;
import com.mass.entity.RequirementEvent;
import com.mass.entity.RequirementReviewRound;
import com.mass.entity.RequirementSubmission;
import com.mass.enums.RequirementStatus;
import com.mass.mapper.RequirementEventMapper;
import com.mass.mapper.RequirementQueryMapper;
import com.mass.mapper.RequirementReviewRoundMapper;
import com.mass.mapper.RequirementSubmissionMapper;
import com.mass.model.AuthenticatedUser;
import com.mass.policy.RequirementPolicy;
import com.mass.service.RequirementQueryService;
import java.time.Clock;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 服务实现类，实现 RequirementQueryService。 负责带数据权限的需求列表、详情、历史及统计查询。 */
@Service
@RequiredArgsConstructor
public class RequirementQueryServiceImpl implements RequirementQueryService {

  private final RequirementQueryMapper queries;

  private final RequirementSubmissionMapper submissions;

  private final RequirementReviewRoundMapper reviews;

  private final RequirementEventMapper events;

  private final RequirementPolicy policy;

  private final MassProperties properties;

  private final Clock clock;

  /** 所属类：RequirementQueryServiceImpl。 用途：执行当前用户数据范围内的分页查询。 */
  @Override
  public PageResult<RequirementViewResponse> list(
      AuthenticatedUser actor, RequirementQueryRequest filter, String mode) {
    var now = clock.instant();
    var pinSince = now.minus(properties.getUrgePinDuration());
    return new PageResult<>(
        filter.getPage(),
        filter.getPageSize(),
        queries.count(actor, filter, mode, null, pinSince, now),
        queries.list(actor, filter, mode, null, pinSince, now).stream()
            .map(r -> view(actor, r))
            .toList());
  }

  /** 所属类：RequirementQueryServiceImpl。 用途：查询可见需求详情及允许操作。 */
  @Override
  public RequirementViewResponse detail(AuthenticatedUser actor, long id) {
    return view(actor, visible(actor, id));
  }

  /** 所属类：RequirementQueryServiceImpl。 用途：在数据库查询时同时限定需求 ID 和当前用户数据范围。 */
  @Override
  public Requirement visible(AuthenticatedUser actor, long id) {
    var now = clock.instant();
    List<Requirement> result =
        queries.list(
            actor,
            new RequirementQueryRequest(),
            "ALL",
            id,
            now.minus(properties.getUrgePinDuration()),
            now);
    if (result.isEmpty()) throw BusinessException.hidden();
    return result.get(0);
  }

  /** 所属类：RequirementQueryServiceImpl。 用途：根据当前提交记录计算可执行操作。 */
  private RequirementViewResponse view(AuthenticatedUser actor, Requirement r) {
    RequirementSubmission s =
        submissions.selectOne(
            new QueryWrapper<RequirementSubmission>()
                .eq("requirement_id", r.getId())
                .eq("submission_no", r.getCurrentSubmissionNo()));
    return new RequirementViewResponse(r, policy.actions(actor, r, s));
  }

  /** 所属类：RequirementQueryServiceImpl。 用途：校验可见性后读取历次提交审批快照。 */
  @Override
  public List<RequirementSubmission> submissions(AuthenticatedUser actor, long id) {
    visible(actor, id);
    return submissions.selectList(
        new QueryWrapper<RequirementSubmission>()
            .eq("requirement_id", id)
            .orderByDesc("submission_no"));
  }

  /** 所属类：RequirementQueryServiceImpl。 用途：校验可见性后读取历次评审记录。 */
  @Override
  public List<RequirementReviewRound> reviews(AuthenticatedUser actor, long id) {
    visible(actor, id);
    return reviews.selectList(
        new QueryWrapper<RequirementReviewRound>()
            .eq("requirement_id", id)
            .orderByAsc("submission_no", "round_no"));
  }

  /** 所属类：RequirementQueryServiceImpl。 用途：校验可见性后读取事件历史，并移除内部幂等摘要与事件键。 */
  @Override
  public List<RequirementEvent> events(AuthenticatedUser actor, long id) {
    visible(actor, id);
    List<RequirementEvent> result =
        events.selectList(
            new QueryWrapper<RequirementEvent>()
                .eq("requirement_id", id)
                .orderByAsc("occurred_at", "id"));
    // Idempotency hashes and stored response snapshots are internal implementation data.
    result.forEach(
        e -> {
          e.setDetail(null);
          e.setEventKey(null);
        });
    return result;
  }

  /** 所属类：RequirementQueryServiceImpl。 用途：按与需求列表一致的权限统计状态和待办。 */
  @Override
  public Map<String, Integer> summary(AuthenticatedUser actor) {
    Map<String, Integer> result = new LinkedHashMap<>();
    var now = clock.instant();
    var pin = now.minus(properties.getUrgePinDuration());
    for (RequirementStatus status : RequirementStatus.values()) {
      RequirementQueryRequest f = new RequirementQueryRequest();
      f.setStatus(status);
      result.put(status.name(), queries.count(actor, f, "ALL", null, pin, now));
    }
    result.put(
        "pendingApprovals",
        queries.count(actor, new RequirementQueryRequest(), "APPROVAL", null, pin, now));
    result.put(
        "pendingReviews",
        queries.count(actor, new RequirementQueryRequest(), "REVIEW", null, pin, now));
    return result;
  }
}
