package com.mass.dto;

import com.mass.entity.Requirement;
import java.util.List;

/** 需求当前业务信息及服务端计算的可执行操作。 */
public record RequirementViewResponse(Requirement requirement, List<String> availableActions) {}
