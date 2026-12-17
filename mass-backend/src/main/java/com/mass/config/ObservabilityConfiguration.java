package com.mass.config;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.mass.entity.NotificationDelivery;
import com.mass.mapper.NotificationDeliveryMapper;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.context.annotation.*;

/** 配置通知投递积压及失败状态的 Prometheus 聚合指标。 */
@Configuration
public class ObservabilityConfiguration {

  /** 所属类：ObservabilityConfiguration。 用途：执行 notificationMetrics 操作，供当前模块或测试场景使用。 */
  @Bean
  public MeterBinder notificationMetrics(NotificationDeliveryMapper deliveries) {
    return registry -> {
      for (String state : java.util.List.of("QUEUED", "IN_FLIGHT", "FAILED")) {
        Gauge.builder(
                "mass.notification.delivery",
                () ->
                    deliveries.selectCount(
                        new QueryWrapper<NotificationDelivery>().eq("dispatch_status", state)))
            .tag("status", state)
            .description("Number of notification delivery tasks")
            .register(registry);
      }
    };
  }
}
