package com.mass.config;

import io.swagger.v3.oas.models.*;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.*;
import java.util.List;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.*;

/** 定义接口版本与 Bearer 认证文档，登录接口采用匿名契约。 */
@Configuration
public class OpenApiConfiguration {

  /** 所属类：OpenApiConfiguration。 用途：执行 massOpenApi 操作，供当前模块或测试场景使用。 */
  @Bean
  public OpenAPI massOpenApi() {
    return new OpenAPI()
        .info(new Info().title("Mass 产品侧 API").version("0.0.1"))
        .components(
            new Components()
                .addSecuritySchemes(
                    "bearerAuth",
                    new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer")))
        .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
  }

  /** 所属类：OpenApiConfiguration。 用途：执行 anonymousLogin 操作，供当前模块或测试场景使用。 */
  @Bean
  public OpenApiCustomizer anonymousLogin() {
    return api -> {
      var login = api.getPaths().get("/api/v1/auth/login");
      if (login != null && login.getPost() != null) login.getPost().setSecurity(List.of());
    };
  }
}
