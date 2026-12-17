package com.mass.mapper;

import com.mass.dto.RequirementQueryRequest;
import com.mass.entity.Requirement;
import com.mass.model.AuthenticatedUser;
import java.time.Instant;
import java.util.List;
import org.apache.ibatis.annotations.Param;

/** 定义带数据权限、过滤和排序的需求联表查询。 */
public interface RequirementQueryMapper {

  /** 所属类：RequirementQueryMapper。 用途：执行当前用户数据范围内的分页查询。 */
  public List<Requirement> list(
      @Param("actor") AuthenticatedUser actor,
      @Param("filter") RequirementQueryRequest filter,
      @Param("mode") String mode,
      @Param("id") Long id,
      @Param("pinSince") Instant pinSince,
      @Param("now") Instant now);

  /** 所属类：RequirementQueryMapper。 用途：执行 count 操作，供当前模块或测试场景使用。 */
  public int count(
      @Param("actor") AuthenticatedUser actor,
      @Param("filter") RequirementQueryRequest filter,
      @Param("mode") String mode,
      @Param("id") Long id,
      @Param("pinSince") Instant pinSince,
      @Param("now") Instant now);
}
