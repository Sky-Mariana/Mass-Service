package com.mass.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mass.entity.UserRole;

/** 访问用户与固定业务角色联合主键映射对应数据表。联合主键操作必须同时限定全部键列。 */
public interface UserRoleMapper extends BaseMapper<UserRole> {}
