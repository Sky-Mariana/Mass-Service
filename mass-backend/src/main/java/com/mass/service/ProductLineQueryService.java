package com.mass.service;

import com.mass.entity.ProductLine;
import com.mass.model.AuthenticatedUser;
import java.util.List;

/** 业务接口：按产品经理有效成员关系及 Leader 有效性查询可提报产线。 */
public interface ProductLineQueryService {

  /** 所属类：ProductLineQueryService。 用途：查询当前用户可提报且 Leader 有效的产线。 */
  public List<ProductLine> available(AuthenticatedUser user);
}
