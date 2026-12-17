package com.mass.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.mass.entity.ProductLine;
import com.mass.mapper.ProductLineMapper;
import com.mass.model.AuthenticatedUser;
import com.mass.service.ProductLineQueryService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 服务实现类，实现 ProductLineQueryService。 按产品经理有效成员关系及 Leader 有效性查询可提报产线。 */
@Service
@RequiredArgsConstructor
public class ProductLineQueryServiceImpl implements ProductLineQueryService {

  private final ProductLineMapper lines;

  /** 所属类：ProductLineQueryServiceImpl。 用途：查询当前用户可提报且 Leader 有效的产线。 */
  @Override
  public List<ProductLine> available(AuthenticatedUser user) {
    if (!user.has("PRODUCT_MANAGER")) return List.of();
    return lines.selectList(
        new QueryWrapper<ProductLine>()
            .eq("is_active", 1)
            .inSql(
                "id",
                "SELECT product_line_id FROM mass_product_line_member WHERE is_active=1 AND"
                    + " user_id="
                    + user.userId())
            .inSql(
                "leader_user_id",
                "SELECT u.id FROM mass_user u JOIN mass_user_role ur ON u.id=ur.user_id WHERE"
                    + " u.is_active=1 AND ur.role_code='PRODUCT_LEADER'")
            .orderByAsc("id"));
  }
}
