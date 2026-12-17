package com.mass.config;

import java.time.Duration;
import java.util.Set;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** 绑定审批、加急、会话、组织同步与通知任务的服务端配置。 */
@Data
@ConfigurationProperties("mass")
public class MassProperties {

  private String redisKeyPrefix = "mass:";

  private Duration approvalTimeout = Duration.ofHours(6);

  private Duration urgeCooldown = Duration.ofSeconds(30);

  private Duration sessionTtl = Duration.ofHours(8);

  private Duration loginWindow = Duration.ofMinutes(15);

  private int loginMaxAttempts = 10;

  private String[] allowedOrigins = {"http://localhost:3000"};

  private boolean jobsEnabled = true;

  private int jobBatchSize = 200;

  private int deliveryMaxAttempts = 5;

  private Duration deliveryLease = Duration.ofSeconds(30);

  private Set<String> urgeStatuses = Set.of("PENDING_APPROVAL");

  private Duration urgePinDuration = Duration.ofMinutes(30);

  private boolean batchSharedRejectionReason = true;

  private boolean reviewNoteRequiredOnFailure = false;

  private Organization organization = new Organization();

  /** 公司组织接口地址、鉴权和源系统配置。 */
  @Data
  public static class Organization {

    private boolean enabled;

    private String url;

    private String bearerToken;

    private String snapshotFile;

    private String sourceSystem = "company";
  }
}
