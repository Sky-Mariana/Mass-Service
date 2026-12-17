package com.mass.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mass.entity.Notification;
import com.mass.entity.NotificationDelivery;
import com.mass.entity.Requirement;
import com.mass.entity.RequirementEvent;
import com.mass.mapper.NotificationDeliveryMapper;
import com.mass.mapper.NotificationMapper;
import com.mass.mapper.RequirementEventMapper;
import com.mass.service.RequirementEventService;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 服务实现类，实现 RequirementEventService。 在调用方事务内生成唯一事件、接收人消息与 Outbox 投递任务。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RequirementEventServiceImpl implements RequirementEventService {

  private final RequirementEventMapper events;

  private final NotificationMapper notifications;

  private final NotificationDeliveryMapper deliveries;

  private final ObjectMapper json;

  private final com.mass.mapper.UserMapper users;

  /** 所属类：RequirementEventServiceImpl。 用途：在业务事务内写入唯一事件、各接收人消息及 Outbox；任一写入失败整体回滚。 */
  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public RequirementEvent record(
      Requirement r,
      String eventKey,
      String type,
      Long actorId,
      String before,
      Integer round,
      Map<String, ?> detail,
      Instant now,
      Long... recipients) {
    RequirementEvent event = new RequirementEvent();
    event.setRequirementId(r.getId());
    event.setSubmissionNo(r.getCurrentSubmissionNo());
    event.setReviewRoundNo(round);
    event.setEventKey(eventKey);
    event.setEventType(type);
    event.setActorUserId(actorId);
    event.setStatusBefore(before);
    event.setStatusAfter(r.getStatus());
    event.setOccurredAt(now);
    try {
      event.setDetail(json.writeValueAsString(detail));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
    events.insert(event);
    for (Long recipient : new LinkedHashSet<>(Arrays.asList(recipients))) {
      if (recipient == null) continue;
      Notification n = new Notification();
      n.setEventId(event.getId());
      n.setRecipientUserId(recipient);
      n.setTitle(title(type));
      n.setBody(body(type, r, recipient, detail));
      n.setCreatedAt(now);
      // 不检查在线状态；消息必须与业务一起落库，只有用户显式调用已读接口才能更新 read_at。
      n.setReadAt(null);
      notifications.insert(n);
      NotificationDelivery delivery = new NotificationDelivery();
      delivery.setNotificationId(n.getId());
      delivery.setDispatchStatus("QUEUED");
      delivery.setAttemptCount(0);
      delivery.setNextAttemptAt(now);
      deliveries.insert(delivery);
    }
    log.info(
        "Business event requirementId={} submissionNo={} roundNo={} eventId={} type={}",
        r.getId(),
        r.getCurrentSubmissionNo(),
        round,
        event.getId(),
        type);
    return event;
  }

  /** 所属类：RequirementEventServiceImpl。 用途：根据业务事件生成通知标题。 */
  private String title(String type) {
    return switch (type) {
      case "SUBMITTED", "RESUBMITTED" -> "需求确认邮件";
      case "APPROVED" -> "需求审批通过";
      case "REJECTED" -> "需求已驳回";
      case "URGED" -> "需求加急提醒";
      case "APPROVAL_OVERDUE" -> "需求审批超时提醒";
      default -> "需求状态更新";
    };
  }

  /** 所属类：RequirementEventServiceImpl。 用途：从业务快照生成不含凭据的通知正文。 */
  private String body(String type, Requirement r, Long recipient, Map<String, ?> detail) {
    if ("APPROVAL_OVERDUE".equals(type)) {
      Object configured = detail.get("approvalTimeoutSeconds");
      long seconds = configured instanceof Number number ? number.longValue() : 21600;
      String threshold = seconds % 3600 == 0 ? (seconds / 3600) + "小时" : seconds + "秒";
      return recipient.equals(r.getApplicantUserId())
          ? "需求已超" + threshold + "未审批，请线下通知 leader"
          : r.getRequirementNo() + " " + r.getTitle() + "：需求已超" + threshold + "未审批，请及时处理";
    }
    if (Set.of("SUBMITTED", "RESUBMITTED").contains(type))
      return "需求："
          + r.getTitle()
          + "；提需人："
          + users.selectById(r.getApplicantUserId()).getDisplayName()
          + "；业务方："
          + r.getBusinessParty()
          + "；需求文档："
          + r.getDocumentUrl()
          + "；业务诉求："
          + r.getBusinessDemand();
    return r.getRequirementNo() + " " + r.getTitle() + "：" + title(type);
  }
}
