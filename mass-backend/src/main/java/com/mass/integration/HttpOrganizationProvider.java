package com.mass.integration;

import com.mass.config.MassProperties;
import com.mass.dto.OrganizationSnapshot;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** 从配置的 HTTPS 公司网关拉取组织快照。 */
public class HttpOrganizationProvider implements OrganizationProvider {

  private final RestClient client;

  private final MassProperties properties;

  /** 所属类：HttpOrganizationProvider。 用途：初始化该类型依赖及内部状态。 */
  public HttpOrganizationProvider(RestClient.Builder builder, MassProperties properties) {
    this.properties = properties;
    var factory =
        new JdkClientHttpRequestFactory(
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
    factory.setReadTimeout(Duration.ofSeconds(20));
    client = builder.requestFactory(factory).build();
  }

  /** 所属类：HttpOrganizationProvider。 用途：从配置的 HTTPS 公司网关获取组织快照。 */
  @Override
  public OrganizationSnapshot fetch() {
    var settings = properties.getOrganization();
    if (settings.getUrl() == null || !settings.getUrl().startsWith("https://"))
      throw new IllegalStateException("组织接口必须配置 HTTPS 地址");
    return client
        .get()
        .uri(settings.getUrl())
        .headers(
            h -> {
              if (settings.getBearerToken() != null && !settings.getBearerToken().isBlank())
                h.setBearerAuth(settings.getBearerToken());
            })
        .retrieve()
        .body(OrganizationSnapshot.class);
  }
}
