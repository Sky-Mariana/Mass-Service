package com.mass.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mass.config.MassProperties;
import com.mass.dto.OrganizationSnapshot;
import java.nio.file.*;
import lombok.RequiredArgsConstructor;

/** 读取管理员指定的公司组织快照文件，不自动生成模拟数据。 */
@RequiredArgsConstructor
public class FileOrganizationProvider implements OrganizationProvider {

  private final MassProperties properties;

  private final ObjectMapper json;

  /** 所属类：FileOrganizationProvider。 用途：从配置的 HTTPS 公司网关获取组织快照。 */
  @Override
  public OrganizationSnapshot fetch() {
    Path file =
        Path.of(properties.getOrganization().getSnapshotFile()).toAbsolutePath().normalize();
    try (var input = Files.newInputStream(file)) {
      return json.readValue(input, OrganizationSnapshot.class);
    } catch (java.io.IOException e) {
      throw new IllegalStateException("组织快照读取失败", e);
    }
  }
}
