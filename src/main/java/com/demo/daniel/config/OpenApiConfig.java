package com.demo.daniel.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 接口文档全局信息:默认标题是 "OpenAPI definition" 且没有认证方案,
 * 这里补上项目名、版本和 JWT bearer,让原生 Swagger UI 也能直接 Authorize 调试
 */
@Configuration
public class OpenApiConfig {

    private static final String BEARER_AUTH = "bearerAuth";

    @Bean
    public OpenAPI demoOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("My SpringBoot 接口文档")
                        .description("权限、任务、文件、日志、监控与 AI 助手等模块的 REST 接口")
                        .version("1.0.0"))
                // springdoc 会往同一个 Components 里继续追加 schema,不会覆盖
                .components(new Components().addSecuritySchemes(BEARER_AUTH, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH));
    }
}
