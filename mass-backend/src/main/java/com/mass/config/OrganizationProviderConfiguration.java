package com.mass.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mass.integration.FileOrganizationProvider;
import com.mass.integration.HttpOrganizationProvider;
import com.mass.integration.OrganizationProvider;
import org.springframework.context.annotation.*;
import org.springframework.web.client.RestClient;

/** 按配置选择 HTTPS 网关或管理员指定的快照文件适配器。 */
@Configuration
public class OrganizationProviderConfiguration {

  /** 所属类：OrganizationProviderConfiguration。 用途：执行 organizationProvider 操作，供当前模块或测试场景使用。 */
  @Bean
  public OrganizationProvider organizationProvider(
      MassProperties properties, ObjectMapper json, RestClient.Builder builder) {
    if (properties.getOrganization().getSnapshotFile() != null
        && !properties.getOrganization().getSnapshotFile().isBlank())
      return new FileOrganizationProvider(properties, json);
    return new HttpOrganizationProvider(builder, properties);
  }
}
