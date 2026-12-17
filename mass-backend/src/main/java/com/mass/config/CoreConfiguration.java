package com.mass.config;

import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import java.time.Clock;
import java.util.Map;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/** 配置统一时钟、强密码编码器和 BIGINT 序列化规则。 */
@Configuration
public class CoreConfiguration {

  /** 所属类：CoreConfiguration。 用途：注册 UTC 业务时钟。 */
  @Bean
  public Clock clock() {
    return Clock.tickMillis(java.time.ZoneOffset.UTC);
  }

  /** 所属类：CoreConfiguration。 用途：注册带算法标识的 BCrypt 强密码编码器。 */
  @Bean
  public PasswordEncoder passwordEncoder() {
    return new DelegatingPasswordEncoder("bcrypt", Map.of("bcrypt", new BCryptPasswordEncoder(12)));
  }

  /** 所属类：CoreConfiguration。 用途：将 BIGINT 对应 Long 序列化为字符串，避免客户端精度丢失。 */
  @Bean
  public Jackson2ObjectMapperBuilderCustomizer longAsString() {
    return builder ->
        builder
            .serializerByType(Long.class, ToStringSerializer.instance)
            .serializerByType(Long.TYPE, ToStringSerializer.instance);
  }
}
