package com.hhxs.novelagent.modules.login.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 用户信息VO
 *
 * @author NovelAgent
 * @since 2026-06-05 改造为 record
 */
@Schema(description = "用户信息")
public record UserVO(
        /** 用户ID */
        @Schema(description = "用户ID")
        Long id,

        /** 用户名 */
        @Schema(description = "用户名")
        String username,

        /** 昵称 */
        @Schema(description = "昵称")
        String nickname,

        /** 头像URL */
        @Schema(description = "头像URL")
        String avatar,

        /** 邮箱 */
        @Schema(description = "邮箱")
        String email
) {}
