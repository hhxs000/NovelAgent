package com.hhxs.novelagent.common.utils;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 密码加密工具类
 * 使用 BCrypt 算法进行密码加密和验证
 *
 * BCrypt 优势：
 * - 内置盐值（自动随机生成）
 * - 可配置计算强度（cost factor）
 * - 专为密码存储设计
 * - 抗彩虹表攻击
 */
@Component
public class PasswordEncoder {

    /**
     * BCrypt 密码编码器
     * 默认强度为 10，可根据需要调整
     */
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    /**
     * 加密密码
     *
     * @param rawPassword 原始密码
     * @return 加密后的密码（包含盐值）
     */
    public String encode(String rawPassword) {
        return encoder.encode(rawPassword);
    }

    /**
     * 验证密码是否匹配
     *
     * @param rawPassword     原始密码
     * @param encodedPassword 加密后的密码
     * @return 是否匹配
     */
    public boolean matches(String rawPassword, String encodedPassword) {
        return encoder.matches(rawPassword, encodedPassword);
    }

    /**
     * 检查密码是否为 BCrypt 格式
     *
     * @param password 密码字符串
     * @return 是否为 BCrypt 格式
     */
    public boolean isBCryptFormat(String password) {
        return password != null && (password.startsWith("$2a$") || password.startsWith("$2b$") || password.startsWith("$2y$"));
    }
}
