package com.mass.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mass.entity.Requirement;

/** 访问需求当前状态、批次、轮次、加急时间及版本对应数据表。 */
public interface RequirementMapper extends BaseMapper<Requirement> {

  /** 所属类：RequirementMapper。 用途：执行 SELECT FOR UPDATE 获取记录行锁，调用方负责统一锁顺序。 */
  @org.apache.ibatis.annotations.Select(
      "SELECT * FROM mass_requirement WHERE id = #{id} FOR UPDATE")
  public Requirement lock(long id);
}
