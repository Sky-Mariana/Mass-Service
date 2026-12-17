package com.mass.job;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.mass.config.MassProperties;
import com.mass.dto.NotificationResponse;
import com.mass.entity.Notification;
import com.mass.entity.NotificationDelivery;
import com.mass.entity.RequirementEvent;
import com.mass.mapper.NotificationDeliveryMapper;
import com.mass.mapper.NotificationMapper;
import com.mass.mapper.RequirementEventMapper;
import com.mass.websocket.NotificationWebSocketHandler;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** 用租约认领 Outbox 任务，在事务外发送并以令牌确认或重试。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationDeliveryJob {

  private final NotificationDeliveryMapper deliveries;

  private final NotificationMapper notifications;

  private final RequirementEventMapper events;

  private final NotificationWebSocketHandler socket;

  private final TransactionTemplate transactions;

  private final MassProperties properties;

  private final Clock clock;

  /** 所属类：NotificationDeliveryJob。 用途：由调度器触发，按配置开关执行业务任务。 */
  @Scheduled(fixedDelayString = "${mass.dispatch-scan-ms:2000}")
  public void scheduled() {
    if (properties.isJobsEnabled()) dispatch();
  }

  /**
   * 所属类：NotificationDeliveryJob。 用途：短事务认领任务，在事务外调用 NotificationWebSocketHandler 发送，最后按租约确认或退避重试。
   */
  public int dispatch() {
    var claimed = claim();
    for (NotificationDelivery task : claimed) {
      try {
        Notification n = notifications.selectById(task.getNotificationId());
        RequirementEvent e = events.selectById(n.getEventId());
        boolean sent = socket.send(n.getRecipientUserId(), NotificationResponse.from(n, e));
        finish(task, sent, sent ? null : "接收人离线，请通过消息接口补偿");
      } catch (Exception e) {
        finish(task, false, "客户端通道投递失败");
        log.warn("Notification dispatch failed notificationId={}", task.getNotificationId());
      }
    }
    return claimed.size();
  }

  /** 所属类：NotificationDeliveryJob。 用途：使用 FOR UPDATE SKIP LOCKED 认领可发送或租约过期任务，生成本次令牌并增加尝试次数。 */
  public List<NotificationDelivery> claim() {
    return transactions.execute(
        status -> {
          Instant now = clock.instant();
          List<NotificationDelivery> ready =
              deliveries.selectList(
                  new QueryWrapper<NotificationDelivery>()
                      .and(
                          q ->
                              q.eq("dispatch_status", "QUEUED")
                                  .le("next_attempt_at", now)
                                  .or(
                                      x ->
                                          x.eq("dispatch_status", "IN_FLIGHT")
                                              .le("lease_expires_at", now)))
                      .orderByAsc("next_attempt_at", "notification_id")
                      .last("LIMIT " + properties.getJobBatchSize() + " FOR UPDATE SKIP LOCKED"));
          List<NotificationDelivery> result = new ArrayList<>();
          for (NotificationDelivery task : ready) {
            if (task.getAttemptCount() >= properties.getDeliveryMaxAttempts()) {
              task.setDispatchStatus("FAILED");
              task.setLockedBy(null);
              task.setLeaseExpiresAt(null);
              task.setLastError("重试次数已耗尽");
              deliveries.updateById(task);
              continue;
            }
            task.setDispatchStatus("IN_FLIGHT");
            task.setAttemptCount(task.getAttemptCount() + 1);
            // Per-claim random token also distinguishes successive claims by the same server.
            task.setLockedBy(UUID.randomUUID().toString());
            task.setLeaseExpiresAt(now.plus(properties.getDeliveryLease()));
            deliveries.updateById(task);
            result.add(task);
          }
          return result;
        });
  }

  /** 所属类：NotificationDeliveryJob。 用途：按任务、状态、认领令牌及有效租约更新结果，防止旧工作者覆盖新的认领。 */
  public void finish(NotificationDelivery task, boolean sent, String error) {
    Instant now = clock.instant();
    String state =
        sent
            ? "SENT"
            : task.getAttemptCount() >= properties.getDeliveryMaxAttempts() ? "FAILED" : "QUEUED";
    deliveries.update(
        null,
        new UpdateWrapper<NotificationDelivery>()
            .eq("notification_id", task.getNotificationId())
            .eq("dispatch_status", "IN_FLIGHT")
            .eq("locked_by", task.getLockedBy())
            .gt("lease_expires_at", now)
            .set("dispatch_status", state)
            .set("locked_by", null)
            .set("lease_expires_at", null)
            .set("dispatched_at", sent ? now : null)
            .set("last_error", error)
            .set(
                "next_attempt_at",
                now.plusSeconds(Math.min(300, 1L << Math.min(task.getAttemptCount(), 8)))));
  }
}
