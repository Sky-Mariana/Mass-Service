package com.mass.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mass.dto.NotificationResponse;
import com.mass.entity.Notification;
import java.util.List;
import org.apache.ibatis.annotations.Param;

/** 访问接收人独立站内消息及首次已读时间对应数据表。 */
public interface NotificationMapper extends BaseMapper<Notification> {

  /** 所属类：NotificationMapper。用途：限定接收人联查事件，按创建时间和消息 ID 倒序稳定分页，不修改消息状态。 */
  public List<NotificationResponse> selectForRecipient(
      @Param("recipientUserId") Long recipientUserId,
      @Param("unread") boolean unread,
      @Param("pageSize") int pageSize,
      @Param("offset") int offset);
}
