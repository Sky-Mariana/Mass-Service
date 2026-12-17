package com.mass.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import java.util.Set;

/** 公司组织同步快照，包含部门、用户及角色、产线及成员，完整标记决定缺失数据停用。 */
public record OrganizationSnapshot(
    boolean complete,
    @NotNull List<@Valid DepartmentItem> departments,
    @NotNull List<@Valid UserItem> users,
    @NotNull List<@Valid LineItem> productLines) {

  /** 源系统部门、不可变标识与父部门关系。 */
  public record DepartmentItem(
      @NotBlank @Size(max = 128) String externalId,
      @Size(max = 128) String parentExternalId,
      @NotBlank @Size(max = 200) String name,
      boolean active) {}

  /** 源系统用户、主要部门、有效状态和 Mass 固定角色映射。 */
  public record UserItem(
      @NotBlank @Size(max = 128) String externalId,
      @NotBlank @Size(max = 128) String accountName,
      @NotBlank @Size(max = 100) String displayName,
      @Size(max = 128) String departmentExternalId,
      @Size(max = 2048) String avatarUrl,
      boolean active,
      @NotNull
          Set<@Pattern(regexp = "PRODUCT_MANAGER|PRODUCT_LEADER|DEVELOPER|TESTER") String> roles) {}

  /** 产线、唯一 Leader 及完整产品成员集合。 */
  public record LineItem(
      @NotBlank @Size(max = 40) @Pattern(regexp = "[A-Za-z0-9._:-]+") String code,
      @NotBlank @Size(max = 100) String name,
      @NotBlank String leaderExternalUserId,
      boolean active,
      @NotNull Set<String> memberExternalUserIds) {}
}
