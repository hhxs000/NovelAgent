package com.hhxs.novelagent.modules.document.listener;

import com.hhxs.novelagent.common.AbstractStreamProducer;
import com.hhxs.novelagent.common.utils.RedisService;
import com.hhxs.novelagent.common.entity.enums.DocumentType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * 向量化任务 Stream 生产者
 * <p>继承 {@link AbstractStreamProducer}，负责将向量化任务发送到 Redis Stream。
 * 具体业务只需构建消息内容，发送和裁剪由基类模板方法完成。</p>
 *
 * @author NovelAgent
 * @since 2026-06-03
 */
@Slf4j
@Component
public class VectorStreamProducer extends AbstractStreamProducer {

    /** 向量化任务 Stream Key */
    private static final String VECTOR_STREAM_KEY = "novel:vector:stream";

    /** Stream 最大消息数量 */
    private static final long MAX_STREAM_LENGTH = 1000L;

    public VectorStreamProducer(RedisService redisService) {
        super(redisService);
    }

    @Override
    protected String getStreamKey() {
        return VECTOR_STREAM_KEY;
    }

    @Override
    protected long getMaxStreamLength() {
        return MAX_STREAM_LENGTH;
    }

    /**
     * 发送向量化任务到 RedisStream
     *
     * @param docId       文档 ID
     * @param docType     文档类型（CHAPTER / SETTING）
     * @param userId      用户 ID
     * @param contentPath RustFS 存储路径
     */
    public void sendVectorizationTask(Long docId, DocumentType docType, Long userId, String contentPath) {
        Map<String, String> message = new HashMap<>();
        message.put("docId", docId.toString());
        message.put("docType", String.valueOf(docType.getValue()));
        message.put("userId", userId.toString());
        message.put("contentPath", contentPath);
        message.put("retryCount", "0");
        message.put("timestamp", String.valueOf(System.currentTimeMillis()));

        sendMessage(message);
        log.info("向量化任务已发送: docId={}, docType={}", docId, docType);
    }
}
