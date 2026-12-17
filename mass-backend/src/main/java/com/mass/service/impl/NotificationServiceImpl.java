package com.mass.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.mass.common.exception.BusinessException;
import com.mass.common.response.PageResult;
import com.mass.dto.NotificationResponse;
import com.mass.entity.Notification;
import com.mass.mapper.NotificationMapper;
import com.mass.model.AuthenticatedUser;
import com.mass.service.NotificationService;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 服务实现类，实现 NotificationService。 管理接收人独立的站内消息和首次已读时间，所有操作限定到当前用户。 */
@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

  private final NotificationMapper notifications;

  private final Clock clock;

  /** 所属类：NotificationServiceImpl。用途：从数据库恢复当前账号的通知，联查事件并稳定分页；登录、轮询和重连补查均不改变已读状态。 */
  @Override
  public PageResult<NotificationResponse> list(
      AuthenticatedUser user, int page, int pageSize, boolean unread) {
    QueryWrapper<Notification> query =
        new QueryWrapper<Notification>()
            .eq("recipient_user_id", user.userId())
            .isNull(unread, "read_at");
    int count = Math.toIntExact(notifications.selectCount(query));
    return new PageResult<>(
        page,
        pageSize,
        count,
        notifications.selectForRecipient(user.userId(), unread, pageSize, (page - 1) * pageSize));
  }

  /** 所属类：NotificationServiceImpl。 用途：统计当前用户未读消息数量。 */
  @Override
  public int unreadCount(AuthenticatedUser user) {
    return Math.toIntExact(
        notifications.selectCount(
            new QueryWrapper<Notification>()
                .eq("recipient_user_id", user.userId())
                .isNull("read_at")));
  }

  /** 所属类：NotificationServiceImpl。 用途：校验接收人，只更新尚未读消息的首次已读时间。 */
  @Override
  public void markRead(AuthenticatedUser user, long id) {
    Notification n = notifications.selectById(id);
    if (n == null || !user.userId().equals(n.getRecipientUserId()))
      throw new BusinessException(org.springframework.http.HttpStatus.NOT_FOUND, "消息不存在");
    notifications.update(
        null,
        new UpdateWrapper<Notification>()
            .eq("id", id)
            .eq("recipient_user_id", user.userId())
            .isNull("read_at")
            .set("read_at", clock.instant()));
  }

  /** 所属类：NotificationServiceImpl。 用途：仅更新当前用户尚未读消息。 */
  @Override
  public void markAllRead(AuthenticatedUser user) {
    notifications.update(
        null,
        new UpdateWrapper<Notification>()
            .eq("recipient_user_id", user.userId())
            .isNull("read_at")
            .set("read_at", clock.instant()));
  }
}
