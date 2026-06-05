package com.hhxs.novelagent.common;

import com.hhxs.novelagent.common.utils.RedisService;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;

/**
 * Stream 生产者抽象基类（模板方法模式）
 * <p>子类只需实现 {@link #getStreamKey()} 和 {@link #getMaxStreamLength()}，
 * 然后调用 {@link #sendMessage(Map)} 即可发送消息到 Redis Stream。</p>
 *
 * @author NovelAgent
 * @since 2026-06-04
 */
@Slf4j
public abstract class AbstractStreamProducer {

    /** Redis 统一操作服务 */
    protected final RedisService redisService;

    protected AbstractStreamProducer(RedisService redisService) {
        this.redisService = redisService;
    }

    /**
     * 模板方法：发送消息到 Stream 并自动裁剪
     * <p>由子类在具体业务方法中调用，基类负责与 Redis 的交互细节。</p>
     *
     * @param message 消息内容（键值对格式）
     */
    protected final void sendMessage(Map<String, String> message) {
        try {
            redisService.addToStream(getStreamKey(), message, getMaxStreamLength());
            log.debug("消息已发送到 Stream: key={}", getStreamKey());
        } catch (Exception e) {
            log.error("发送 Stream 消息失败: key={}", getStreamKey(), e);
        }
    }

    /**
     * 子类提供 Stream Key
     *
     * @return Redis Stream 的键名
     */
    protected abstract String getStreamKey();

    /**
     * 子类提供 Stream 最大消息数量（超出后自动裁剪旧消息）
     *
     * @return 最大保留消息数
     */
    protected abstract long getMaxStreamLength();
}
