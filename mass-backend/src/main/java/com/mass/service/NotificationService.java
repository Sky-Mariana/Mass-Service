package com.mass.service;

import com.mass.common.response.PageResult;
import com.mass.dto.NotificationResponse;
import com.mass.model.AuthenticatedUser;

/** 业务接口：管理接收人独立的站内消息和首次已读时间，所有操作限定到当前用户。 */
public interface NotificationService {

  /** 所属类：NotificationService。用途：查询当前接收人的持久化历史或未读通知，返回前后端约定的消息 DTO，不自动已读。 */
  public PageResult<NotificationResponse> list(
      AuthenticatedUser user, int page, int pageSize, boolean unread);

  /** 所属类：NotificationService。 用途：统计当前用户未读消息数量。 */
  public int unreadCount(AuthenticatedUser user);

  /** 所属类：NotificationService。 用途：校验接收人，只更新尚未读消息的首次已读时间。 */
  public void markRead(AuthenticatedUser user, long id);

  /** 所属类：NotificationService。 用途：仅更新当前用户尚未读消息。 */
  public void markAllRead(AuthenticatedUser user);
}
