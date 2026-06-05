package com.hhxs.novelagent.modules.login.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 登录请求DTO
 * <p>支持同端互斥登录，通过 device 字段区分设备类型</p>
 *
 * @author NovelAgent
 * @since 2026-06-05 改造为 record
 */
@Schema(description = "登录请求参数")
public record LoginDTO(
        @NotBlank(message = "用户名不能为空")
        @Size(min = 4, max = 20, message = "用户名长度4-20个字符")
        @Pattern(regexp = "^[a-zA-Z0-9_]+$", message = "用户名只能包含字母、数字和下划线")
        @Schema(description = "用户名（4-20个字符，只能包含字母、数字和下划线）", requiredMode = Schema.RequiredMode.REQUIRED)
        String username,

        @NotBlank(message = "密码不能为空")
        @Size(min = 6, max = 50, message = "密码长度6-50个字符")
        @Schema(description = "密码（6-50个字符）", requiredMode = Schema.RequiredMode.REQUIRED)
        String password,

        /**
         * 设备标识（用于同端互斥登录）
         * 可选值：web、app、mini
         * 默认值：web（由 Controller 层处理默认值逻辑）
         */
        @Pattern(regexp = "^(web|app|mini)$", message = "设备标识只能是 web、app 或 mini")
        @Schema(description = "设备标识（web/app/mini），默认web")
        String device
) {}
