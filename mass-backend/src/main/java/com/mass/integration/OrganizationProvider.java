package com.mass.integration;

import com.mass.dto.OrganizationSnapshot;

/** 隔离公司组织接口差异，提供已成功获取的快照。 */
public interface OrganizationProvider {

  /** 所属类：OrganizationProvider。 用途：从配置的 HTTPS 公司网关获取组织快照。 */
  public OrganizationSnapshot fetch();
}
