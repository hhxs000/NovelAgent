package com.hhxs.novelagent;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@OpenAPIDefinition(
        info = @Info(
                title = "智能小说生成平台",
                version = "0.0.1-SNAPSHOT",
                description = "智能小说生成平台API文档"
        )
)
@SpringBootApplication
public class NovelAgentApplication {

    public static void main(String[] args) {
        SpringApplication.run(NovelAgentApplication.class, args);
    }

}
