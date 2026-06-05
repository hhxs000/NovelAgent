package com.hhxs.novelagent.modules.login.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 登录响应VO
 *
 * @author NovelAgent
 * @since 2026-06-05 改造为 record
 */
@Schema(description = "登录响应数据")
public record LoginVO(
        /** Token令牌 */
        @Schema(description = "Token令牌")
        String token,

        /** Token过期时间（秒） */
        @Schema(description = "Token过期时间（秒）")
        Long tokenExpire
) {}
