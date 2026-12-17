package com.mass.service;

import com.mass.dto.OrganizationSnapshot;

/** 业务接口：在事务内同步公司组织及角色、产线映射，仅完整快照停用缺失用户。 */
public interface OrganizationSyncService {

  /** 所属类：OrganizationSyncService。 用途：通过 OrganizationProvider 拉取公司组织快照，交给 synchronize 校验及应用。 */
  public void syncConfiguredSource();

  /** 所属类：OrganizationSyncService。 用途：校验快照字段和唯一标识，串行执行同步事务；提交后关闭停用或角色变化用户的连接并撤销会话。 */
  public void synchronize(OrganizationSnapshot snapshot);
}
