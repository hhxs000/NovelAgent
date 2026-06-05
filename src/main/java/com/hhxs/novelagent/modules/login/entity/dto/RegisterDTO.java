package com.hhxs.novelagent.modules.login.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 注册请求DTO
 *
 * @author NovelAgent
 * @since 2026-06-05 改造为 record
 */
@Schema(description = "注册请求参数")
public record RegisterDTO(
        @NotBlank(message = "用户名不能为空")
        @Size(min = 4, max = 20, message = "用户名长度4-20个字符")
        @Pattern(regexp = "^[a-zA-Z0-9_]+$", message = "用户名只能包含字母、数字和下划线")
        @Schema(description = "用户名（4-20个字符，只能包含字母、数字和下划线）", requiredMode = Schema.RequiredMode.REQUIRED)
        String username,

        @NotBlank(message = "密码不能为空")
        @Size(min = 6, max = 50, message = "密码长度6-50个字符")
        @Schema(description = "密码（6-50个字符）", requiredMode = Schema.RequiredMode.REQUIRED)
        String password,

        @Email(message = "邮箱格式不正确")
        @Schema(description = "邮箱")
        String email,

        @Size(max = 30, message = "昵称长度不能超过30个字符")
        @Schema(description = "昵称（最多30个字符）")
        String nickname
) {}
