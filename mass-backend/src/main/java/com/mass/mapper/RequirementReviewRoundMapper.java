package com.mass.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mass.entity.RequirementReviewRound;

/** 访问提交批次中的一轮评审排期与结果对应数据表。 */
public interface RequirementReviewRoundMapper extends BaseMapper<RequirementReviewRound> {

  /** 所属类：RequirementReviewRoundMapper。 用途：执行 SELECT FOR UPDATE 获取记录行锁，调用方负责统一锁顺序。 */
  @org.apache.ibatis.annotations.Select(
      "SELECT * FROM mass_requirement_review_round WHERE requirement_id = #{id} AND submission_no ="
          + " #{submissionNo} AND round_no = #{roundNo} FOR UPDATE")
  public RequirementReviewRound lock(long id, int submissionNo, int roundNo);
}
