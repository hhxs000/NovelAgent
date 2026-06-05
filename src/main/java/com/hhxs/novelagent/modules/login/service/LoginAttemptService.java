package com.hhxs.novelagent.modules.login.service;

import com.hhxs.novelagent.common.utils.RedisService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

/**
 * 登录尝试限制服务
 * <p>基于 IP 的登录频率限制，防止暴力破解攻击。
 * 底层 Redis 操作统一使用 {@link RedisService}。</p>
 *
 * @author NovelAgent
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LoginAttemptService {

    private final RedisService redisService;

    /** 最大尝试次数 */
    private static final int MAX_ATTEMPTS = 5;

    /** 锁定时间（分钟） */
    private static final int LOCK_DURATION = 5;

    /** Redis key 前缀 */
    private static final String KEY_PREFIX = "login:attempts:";

    /**
     * 检查 IP 是否被锁定
     *
     * @param ip 客户端 IP
     * @return 是否被锁定
     */
    public boolean isLocked(String ip) {
        if (ip == null || ip.isEmpty()) {
            return false;
        }
        String key = buildKey(ip);
        String attempts = redisService.get(key);
        if (attempts == null) {
            return false;
        }
        try {
            return Integer.parseInt(attempts) >= MAX_ATTEMPTS;
        } catch (NumberFormatException e) {
            log.error("解析登录尝试次数失败: ip={}, attempts={}", ip, attempts);
            return false;
        }
    }

    /**
     * 记录登录失败
     *
     * @param ip 客户端 IP
     */
    public void loginFailed(String ip) {
        if (ip == null || ip.isEmpty()) {
            return;
        }
        String key = buildKey(ip);
        long attempts = redisService.increment(key);
        if (attempts == 1) {
            // 首次失败，设置过期时间
            redisService.expire(key, LOCK_DURATION, TimeUnit.SECONDS);
        }
        log.warn("登录失败: ip={}, attempts={}", ip, attempts);
    }

    /**
     * 登录成功后清除尝试次数
     *
     * @param ip 客户端 IP
     */
    public void loginSucceeded(String ip) {
        if (ip == null || ip.isEmpty()) {
            return;
        }
        String key = buildKey(ip);
        redisService.delete(key);
        log.info("登录成功，清除尝试次数: ip={}", ip);
    }

    /**
     * 获取剩余尝试次数
     *
     * @param ip 客户端 IP
     * @return 剩余尝试次数
     */
    public int getRemainingAttempts(String ip) {
        if (ip == null || ip.isEmpty()) {
            return MAX_ATTEMPTS;
        }
        String key = buildKey(ip);
        String attempts = redisService.get(key);
        if (attempts == null) {
            return MAX_ATTEMPTS;
        }
        try {
            return Math.max(0, MAX_ATTEMPTS - Integer.parseInt(attempts));
        } catch (NumberFormatException e) {
            log.error("解析登录尝试次数失败: ip={}, attempts={}", ip, attempts);
            return MAX_ATTEMPTS;
        }
    }

    /**
     * 构建 Redis key
     *
     * @param ip 客户端 IP
     * @return Redis key
     */
    private String buildKey(String ip) {
        return KEY_PREFIX + ip;
    }
}
