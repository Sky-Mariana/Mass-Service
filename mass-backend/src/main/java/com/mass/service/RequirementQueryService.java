package com.mass.service;

import com.mass.common.response.PageResult;
import com.mass.dto.RequirementQueryRequest;
import com.mass.dto.RequirementViewResponse;
import com.mass.entity.Requirement;
import com.mass.entity.RequirementEvent;
import com.mass.entity.RequirementReviewRound;
import com.mass.entity.RequirementSubmission;
import com.mass.model.AuthenticatedUser;
import java.util.List;
import java.util.Map;

/** 业务接口：负责带数据权限的需求列表、详情、历史及统计查询。 */
public interface RequirementQueryService {

  /** 所属类：RequirementQueryService。 用途：执行当前用户数据范围内的分页查询。 */
  public PageResult<RequirementViewResponse> list(
      AuthenticatedUser actor, RequirementQueryRequest filter, String mode);

  /** 所属类：RequirementQueryService。 用途：查询可见需求详情及允许操作。 */
  public RequirementViewResponse detail(AuthenticatedUser actor, long id);

  /** 所属类：RequirementQueryService。 用途：在数据库查询时同时限定需求 ID 和当前用户数据范围。 */
  public Requirement visible(AuthenticatedUser actor, long id);

  /** 所属类：RequirementQueryService。 用途：校验可见性后读取历次提交审批快照。 */
  public List<RequirementSubmission> submissions(AuthenticatedUser actor, long id);

  /** 所属类：RequirementQueryService。 用途：校验可见性后读取历次评审记录。 */
  public List<RequirementReviewRound> reviews(AuthenticatedUser actor, long id);

  /** 所属类：RequirementQueryService。 用途：校验可见性后读取事件历史，并移除内部幂等摘要与事件键。 */
  public List<RequirementEvent> events(AuthenticatedUser actor, long id);

  /** 所属类：RequirementQueryService。 用途：按与需求列表一致的权限统计状态和待办。 */
  public Map<String, Integer> summary(AuthenticatedUser actor);
}
