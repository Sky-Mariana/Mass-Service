package com.mass.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mass.entity.RequirementSubmission;

/** 访问提交审批轮次、内容快照、指派审批人及超时阈值对应数据表。 */
public interface RequirementSubmissionMapper extends BaseMapper<RequirementSubmission> {

  /** 所属类：RequirementSubmissionMapper。 用途：执行 SELECT FOR UPDATE 获取记录行锁，调用方负责统一锁顺序。 */
  @org.apache.ibatis.annotations.Select(
      "SELECT * FROM mass_requirement_submission WHERE requirement_id = #{id} AND submission_no ="
          + " #{submissionNo} FOR UPDATE")
  public RequirementSubmission lock(long id, int submissionNo);
}
