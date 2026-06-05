package com.hhxs.novelagent.common.utils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.*;
import org.redisson.client.RedisException;
import org.redisson.client.codec.StringCodec;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Redis 统一操作服务
 * <p>封装所有 Redis 操作（Stream 消息队列 + 通用 Key-Value），
 * 底层使用 RedissonClient API。项目中一切 Redis 交互均通过此类。</p>
 *
 * @author NovelAgent
 * @since 2026-06-04
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RedisService {

    private final RedissonClient redissonClient;

    // ==================== Stream 操作 ====================

    /**
     * 添加消息到 Stream 并自动裁剪
     *
     * @param streamKey Stream Key
     * @param message   消息内容（键值对）
     * @param maxLen    Stream 最大消息数量（超出则裁剪）
     * @return 消息 ID
     */
    public StreamMessageId addToStream(String streamKey, Map<String, String> message, long maxLen) {
        RStream<String, String> stream = getStream(streamKey);
        // addAll(Map, maxLen, trimStrict) — maxLen 为最大长度，false 表示近似裁剪（性能更好）
        StreamMessageId messageId = stream.addAll(message, (int) maxLen, false);
        log.debug("消息已添加到 Stream: key={}, id={}", streamKey, messageId);
        return messageId;
    }

    /**
     * 创建消费者组（幂等：组已存在则忽略）
     *
     * @param streamKey Stream Key
     * @param groupName 消费者组名称
     */
    public void createConsumerGroup(String streamKey, String groupName) {
        RStream<String, String> stream = getStream(streamKey);
        try {
            stream.createGroup(groupName);
            log.info("消费者组已创建: streamKey={}, group={}", streamKey, groupName);
        } catch (RedisException e) {
            if (e.getMessage() != null && e.getMessage().contains("BUSYGROUP")) {
                log.debug("消费者组已存在: streamKey={}, group={}", streamKey, groupName);
            } else {
                throw e;
            }
        }
    }

    /**
     * 初始化 Stream 和消费者组（发送一条空消息确保 Stream 存在，再创建组）
     *
     * @param streamKey Stream Key
     * @param groupName 消费者组名称
     */
    public void initStreamAndGroup(String streamKey, String groupName) {
        // 先创建消费者组（消息首次发送时会自动创建 Stream）
        createConsumerGroup(streamKey, groupName);
        log.info("Stream 及消费者组初始化完成: streamKey={}, group={}", streamKey, groupName);
    }

    /**
     * 从消费者组读取新消息（非阻塞，读取未被其他消费者处理的消息）
     *
     * @param streamKey    Stream Key
     * @param groupName    消费者组名称
     * @param consumerName 消费者名称
     * @param count        最大拉取数量
     * @return 消息 ID → 消息内容 的映射
     */
    public Map<StreamMessageId, Map<String, String>> readGroup(
            String streamKey, String groupName, String consumerName, int count) {
        RStream<String, String> stream = getStream(streamKey);
        // NEVER_DELIVERED 对应 Redis 的 ">" 特殊 ID，表示只读取未被分配给其他消费者的新消息
        Map<StreamMessageId, Map<String, String>> messages =
                stream.readGroup(groupName, consumerName, count, StreamMessageId.NEVER_DELIVERED);
        return messages != null ? messages : Collections.emptyMap();
    }

    /**
     * 确认消息（从 Pending 列表中移除）
     *
     * @param streamKey  Stream Key
     * @param groupName  消费者组名称
     * @param messageIds 要确认的消息 ID
     */
    public void ackMessage(String streamKey, String groupName, StreamMessageId... messageIds) {
        RStream<String, String> stream = getStream(streamKey);
        stream.ack(groupName, messageIds);
        log.debug("消息已确认: streamKey={}, group={}, count={}", streamKey, groupName, messageIds.length);
    }

    /**
     * 获取待处理消息列表（未被 ACK 的消息）
     *
     * @param streamKey Stream Key
     * @param groupName 消费者组名称
     * @param startId   起始消息 ID
     * @param endId     结束消息 ID
     * @param count     最大返回数量
     * @return 待处理消息列表
     */
    public List<PendingEntry> getPendingMessages(
            String streamKey, String groupName,
            StreamMessageId startId, StreamMessageId endId, int count) {
        RStream<String, String> stream = getStream(streamKey);
        try {
            return stream.listPending(groupName, startId, endId, count);
        } catch (Exception e) {
            log.warn("获取 Pending 消息失败: streamKey={}, group={}", streamKey, groupName, e.getMessage());
            return Collections.emptyList();
        }
    }

    /**
     * 获取待处理消息概要信息
     *
     * @param streamKey Stream Key
     * @param groupName 消费者组名称
     * @return 待处理概要，Stream 不存在或组不存在时返回 null
     */
    public PendingResult getPendingInfo(String streamKey, String groupName) {
        RStream<String, String> stream = getStream(streamKey);
        try {
            return stream.getPendingInfo(groupName);
        } catch (Exception e) {
            log.debug("获取 Pending 概要失败（可能 Stream 或 Group 不存在）: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 认领超时消息（将空闲超过指定时间的消息转移给当前消费者）
     *
     * @param streamKey    Stream Key
     * @param groupName    消费者组名称
     * @param consumerName 认领消费者名称
     * @param minIdleTimeMs 最小空闲时间（毫秒）
     * @param messageIds   要认领的消息 ID
     * @return 认领成功的消息 ID → 消息内容
     */
    public Map<StreamMessageId, Map<String, String>> claimMessages(
            String streamKey, String groupName, String consumerName,
            long minIdleTimeMs, StreamMessageId... messageIds) {
        RStream<String, String> stream = getStream(streamKey);
        try {
            Map<StreamMessageId, Map<String, String>> claimed =
                    stream.claim(groupName, consumerName, minIdleTimeMs, TimeUnit.MILLISECONDS, messageIds);
            return claimed != null ? claimed : Collections.emptyMap();
        } catch (Exception e) {
            log.warn("认领消息失败: streamKey={}, group={}", streamKey, groupName, e.getMessage());
            return Collections.emptyMap();
        }
    }

    /**
     * 裁剪 Stream（移除旧消息，保留最新 N 条）
     *
     * @param streamKey Stream Key
     * @param maxLen    保留的最大消息数量
     */
    public void trimStream(String streamKey, long maxLen) {
        RStream<String, String> stream = getStream(streamKey);
        try {
            stream.trimNonStrict((int) maxLen);
            log.debug("Stream 已裁剪: key={}, maxLen={}", streamKey, maxLen);
        } catch (Exception e) {
            log.warn("裁剪 Stream 失败: key={}, error={}", streamKey, e.getMessage());
        }
    }

    // ==================== 通用 Key-Value 操作 ====================

    /**
     * 获取字符串值
     *
     * @param key Redis Key
     * @return 值，key 不存在时返回 null
     */
    public String get(String key) {
        RBucket<String> bucket = redissonClient.getBucket(key, StringCodec.INSTANCE);
        return bucket.get();
    }

    /**
     * 设置字符串值（无过期时间）
     *
     * @param key   Redis Key
     * @param value 字符串值
     */
    public void set(String key, String value) {
        RBucket<String> bucket = redissonClient.getBucket(key, StringCodec.INSTANCE);
        bucket.set(value);
    }

    /**
     * 设置字符串值并指定过期时间
     *
     * @param key     Redis Key
     * @param value   字符串值
     * @param timeout 过期时长
     * @param unit    时间单位
     */
    public void set(String key, String value, long timeout, TimeUnit unit) {
        RBucket<String> bucket = redissonClient.getBucket(key, StringCodec.INSTANCE);
        bucket.set(value, timeout, unit);
    }

    /**
     * 自增并返回新值（key 不存在时自动创建并设为 1）
     *
     * @param key Redis Key
     * @return 自增后的值
     */
    public long increment(String key) {
        RAtomicLong atomicLong = redissonClient.getAtomicLong(key);
        return atomicLong.incrementAndGet();
    }

    /**
     * 设置 key 的过期时间
     *
     * @param key     Redis Key
     * @param timeout 过期时长
     * @param unit    时间单位
     */
    public void expire(String key, long timeout, TimeUnit unit) {
        RBucket<String> bucket = redissonClient.getBucket(key, StringCodec.INSTANCE);
        bucket.expire(timeout, unit);
    }

    /**
     * 删除 key
     *
     * @param key Redis Key
     */
    public void delete(String key) {
        redissonClient.getKeys().delete(key);
    }

    // ==================== 内部辅助方法 ====================

    /**
     * 获取 RStream 实例
     */
    private RStream<String, String> getStream(String streamKey) {
        return redissonClient.getStream(streamKey, StringCodec.INSTANCE);
    }
}
