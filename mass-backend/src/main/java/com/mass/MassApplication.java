package com.mass;

import com.mass.config.MassProperties;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Mass 后端启动入口，统一 UTC 时区并装配配置、Mapper 和业务任务。 */
@SpringBootApplication(
    exclude =
        org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration
            .class)
@EnableScheduling
@MapperScan("com.mass.mapper")
@EnableConfigurationProperties(MassProperties.class)
public class MassApplication {

  /** 所属类：MassApplication。 用途：统一默认 UTC 时区并启动应用。 */
  public static void main(String[] args) {
    java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"));
    SpringApplication.run(MassApplication.class, args);
  }
}
