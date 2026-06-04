package com.hhxs.novelagent.modules.login.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 登录响应VO
 */
@Data
@Schema(description = "登录响应数据")
public class LoginVO {

    /** Token令牌 */
    @Schema(description = "Token令牌")
    private String token;

    /** Token过期时间（秒） */
    @Schema(description = "Token过期时间（秒）")
    private Long tokenExpire;
}
