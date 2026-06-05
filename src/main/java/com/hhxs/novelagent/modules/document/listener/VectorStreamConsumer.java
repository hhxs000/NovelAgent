package com.hhxs.novelagent.modules.document.listener;

import com.hhxs.novelagent.common.AbstractStreamConsumer;
import com.hhxs.novelagent.common.utils.RedisService;
import com.hhxs.novelagent.common.entity.enums.DocumentType;
import com.hhxs.novelagent.modules.document.service.IDocumentService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Map;
import java.util.UUID;

/**
 * 向量化任务 Stream 消费者
 * <p>继承 {@link AbstractStreamConsumer}，负责从 Redis Stream 拉取向量化任务并处理。
 * 所有样板逻辑（轮询、重试、Pending 恢复、线程池、停机）均由基类提供。</p>
 *
 * @author NovelAgent
 * @since 2026-06-03
 */
@Slf4j
@Component
public class VectorStreamConsumer extends AbstractStreamConsumer {

    // ==================== Stream 配置 ====================

    private static final String VECTOR_STREAM_KEY = "novel:vector:stream";
    private static final String CONSUMER_GROUP = "vector-processing-group";
    private static final String CONSUMER_NAME = generateConsumerName();
    private static final int MAX_RETRY_COUNT = 3;
    private static final long MAX_STREAM_LENGTH = 1000L;
    private static final long PENDING_MESSAGE_TIMEOUT_MS = 300_000L; // 5 分钟

    // ==================== 业务依赖 ====================

    private final IDocumentService documentService;

    @Value("${novel.vector.consumer.pool-size:4}")
    private int poolSize;

    public VectorStreamConsumer(RedisService redisService, IDocumentService documentService) {
        super(redisService);
        this.documentService = documentService;
    }

    // ==================== 生命周期 ====================

    @PostConstruct
    public void start() {
        init();
    }

    @PreDestroy
    public void stop() {
        destroy();
    }

    // ==================== 配置方法（覆盖默认值） ====================

    @Override
    protected String getStreamKey() { return VECTOR_STREAM_KEY; }

    @Override
    protected String getConsumerGroup() { return CONSUMER_GROUP; }

    @Override
    protected String getConsumerName() { return CONSUMER_NAME; }

    @Override
    protected int getPoolSize() { return poolSize; }

    @Override
    protected int getMaxRetryCount() { return MAX_RETRY_COUNT; }

    @Override
    protected long getMaxStreamLength() { return MAX_STREAM_LENGTH; }

    @Override
    protected long getPendingMessageTimeoutMs() { return PENDING_MESSAGE_TIMEOUT_MS; }

    // ==================== 业务处理 ====================

    @Override
    protected void handleMessage(Map<String, String> message) throws Exception {
        Long docId = Long.parseLong(message.get("docId"));
        int typeValue = Integer.parseInt(message.get("docType"));
        DocumentType docType = DocumentType.of(typeValue);

        documentService.processVectorization(docId, docType);
        log.info("向量化任务处理完成: docId={}, docType={}", docId, docType);
    }

    // ==================== 辅助方法 ====================

    /**
     * 生成唯一消费者名称（格式：hostname-uuid 前 8 位）
     * <p>支持多实例部署，避免消费者名称冲突。</p>
     */
    private static String generateConsumerName() {
        String hostname;
        try {
            hostname = InetAddress.getLocalHost().getHostName();
        } catch (UnknownHostException e) {
            hostname = "unknown";
        }
        String uuid = UUID.randomUUID().toString().substring(0, 8);
        return hostname + "-" + uuid;
    }
}
