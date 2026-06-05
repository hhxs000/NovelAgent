package com.hhxs.novelagent.common;

import com.hhxs.novelagent.common.utils.RedisService;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.PendingEntry;
import org.redisson.api.PendingResult;
import org.redisson.api.StreamMessageId;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;

/**
 * Stream 消费者抽象基类（模板方法模式）
 * <p>封装完整的消费者生命周期：初始化消费者组、恢复 Pending 消息、轮询拉取、
 * 线程池并行处理、重试逻辑、优雅停机。子类只需实现 {@link #handleMessage(Map)}，
 * 其余行为通过重写配置方法和钩子来自定义。</p>
 *
 * <h3>子类必须实现的方法</h3>
 * <ul>
 *   <li>{@link #getStreamKey()} — Stream Key</li>
 *   <li>{@link #getConsumerGroup()} — 消费者组名称</li>
 *   <li>{@link #getConsumerName()} — 消费者实例名称（多实例部署需唯一）</li>
 *   <li>{@link #handleMessage(Map)} — 业务处理逻辑</li>
 * </ul>
 *
 * <h3>子类可覆盖的配置方法</h3>
 * <ul>
 *   <li>{@link #getPoolSize()} — 线程池大小（默认 4）</li>
 *   <li>{@link #getMaxRetryCount()} — 最大重试次数（默认 3）</li>
 *   <li>{@link #getMaxStreamLength()} — Stream 最大长度（默认 1000）</li>
 *   <li>{@link #getPollIntervalMs()} — 轮询间隔（默认 2000ms）</li>
 *   <li>{@link #getPendingMessageTimeoutMs()} — Pending 超时（默认 5 分钟）</li>
 * </ul>
 *
 * @author NovelAgent
 * @since 2026-06-04
 */
@Slf4j
public abstract class AbstractStreamConsumer {

    /** Redis 统一操作服务 */
    protected final RedisService redisService;

    /** 运行状态（volatile 保证线程间可见性） */
    private volatile boolean running = false;

    /** 轮询线程 */
    private Thread pollingThread;

    /** 消息处理线程池 */
    private ExecutorService executorService;

    protected AbstractStreamConsumer(RedisService redisService) {
        this.redisService = redisService;
    }

    // ==================== 子类必须实现的抽象方法 ====================

    /** 子类提供 Stream Key */
    protected abstract String getStreamKey();

    /** 子类提供消费者组名称 */
    protected abstract String getConsumerGroup();

    /** 子类提供消费者实例名称 */
    protected abstract String getConsumerName();

    /**
     * 处理消息（业务逻辑，由子类实现）
     * <p>如果抛出异常，基类会自动触发重试逻辑：将消息重新发送到 Stream，
     * retryCount 递增，达到 {@link #getMaxRetryCount()} 后丢弃。</p>
     *
     * @param message 消息内容
     * @throws Exception 处理失败时抛出
     */
    protected abstract void handleMessage(Map<String, String> message) throws Exception;

    // ==================== 子类可覆盖的配置方法 ====================

    /** 线程池大小 */
    protected int getPoolSize() { return 4; }

    /** 最大重试次数 */
    protected int getMaxRetryCount() { return 3; }

    /** Stream 最大消息数量 */
    protected long getMaxStreamLength() { return 1000L; }

    /** 轮询间隔（毫秒），当无新消息时的等待时间 */
    protected long getPollIntervalMs() { return 2000L; }

    /** Pending 消息超时时间（毫秒），超时后会被重新认领 */
    protected long getPendingMessageTimeoutMs() { return 300_000L; }

    // ==================== 钩子方法（子类可选覆盖） ====================

    /** 消息处理成功后的回调 */
    protected void onMessageSuccess(StreamMessageId messageId, Map<String, String> message) {}

    /** 超过最大重试次数后的回调 */
    protected void onMaxRetriesExceeded(Map<String, String> message, Exception lastException) {}

    // ==================== 模板方法：生命周期管理 ====================

    /**
     * 初始化并启动消费者（由子类在 {@code @PostConstruct} 中调用）
     */
    protected final void init() {
        // 1. 初始化线程池
        executorService = new ThreadPoolExecutor(
                getPoolSize(), getPoolSize(), 0L, TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(1000),
                r -> {
                    Thread t = new Thread(r, "stream-worker-" + getConsumerName());
                    t.setDaemon(true);
                    return t;
                },
                new ThreadPoolExecutor.AbortPolicy());
        log.info("初始化 Stream 消费者线程池: poolSize={}", getPoolSize());

        // 2. 初始化消费者组
        redisService.initStreamAndGroup(getStreamKey(), getConsumerGroup());

        // 3. 恢复未确认的 Pending 消息
        recoverPendingMessages();

        // 4. 启动轮询线程
        startPolling();

        log.info("Stream 消费者已启动: streamKey={}, group={}, consumer={}",
                getStreamKey(), getConsumerGroup(), getConsumerName());
    }

    /**
     * 停止消费者（由子类在 {@code @PreDestroy} 中调用）
     */
    protected final void destroy() {
        log.info("正在停止 Stream 消费者: consumer={}", getConsumerName());

        // 标志位
        running = false;

        // 中断轮询线程
        if (pollingThread != null) {
            pollingThread.interrupt();
        }

        // 关闭线程池
        shutdownExecutor();

        log.info("Stream 消费者已停止: consumer={}", getConsumerName());
    }

    // ==================== 内部实现 ====================

    /**
     * 启动轮询线程，循环从 Stream 读取新消息并提交到线程池处理
     */
    private void startPolling() {
        running = true;
        pollingThread = new Thread(() -> {
            log.info("轮询线程启动: consumer={}", getConsumerName());
            while (running && !Thread.currentThread().isInterrupted()) {
                try {
                    Map<StreamMessageId, Map<String, String>> messages =
                            redisService.readGroup(getStreamKey(), getConsumerGroup(),
                                    getConsumerName(), 10);

                    if (messages != null && !messages.isEmpty()) {
                        for (Map.Entry<StreamMessageId, Map<String, String>> entry : messages.entrySet()) {
                            try {
                                executorService.submit(() ->
                                        processMessageInternal(entry.getKey(), entry.getValue()));
                            } catch (RejectedExecutionException e) {
                                log.error("线程池已满，消息被拒绝: messageId={}", entry.getKey());
                            }
                        }
                    } else {
                        // 无新消息，休眠后重试
                        Thread.sleep(getPollIntervalMs());
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (RejectedExecutionException e) {
                    log.error("线程池已满，消息被拒绝");
                } catch (Exception e) {
                    log.error("轮询消息失败", e);
                    try {
                        Thread.sleep(5000);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
            log.info("轮询线程退出: consumer={}", getConsumerName());
        }, "stream-poller-" + getConsumerName());
        pollingThread.setDaemon(true);
        pollingThread.start();
    }

    /**
     * 处理单条消息（含重试逻辑）
     */
    private void processMessageInternal(StreamMessageId messageId, Map<String, String> message) {
        // 跳过初始化消息
        if (message.containsKey("init")) {
            redisService.ackMessage(getStreamKey(), getConsumerGroup(), messageId);
            return;
        }

        int retryCount = parseRetryCount(message);
        try {
            handleMessage(message);
            redisService.ackMessage(getStreamKey(), getConsumerGroup(), messageId);
            onMessageSuccess(messageId, message);
            log.debug("消息处理成功: messageId={}", messageId);
        } catch (Exception e) {
            log.error("消息处理失败: messageId={}, retryCount={}", messageId, retryCount, e);
            if (retryCount >= getMaxRetryCount()) {
                // 超过最大重试次数，确认消息并丢弃
                redisService.ackMessage(getStreamKey(), getConsumerGroup(), messageId);
                onMaxRetriesExceeded(message, e);
                log.error("超过最大重试次数，消息已丢弃: messageId={}, retryCount={}",
                        messageId, retryCount);
            } else {
                // 重新发送消息到 Stream（retryCount + 1）
                Map<String, String> retryMessage = new HashMap<>(message);
                retryMessage.put("retryCount", String.valueOf(retryCount + 1));
                retryMessage.put("timestamp", String.valueOf(System.currentTimeMillis()));
                redisService.addToStream(getStreamKey(), retryMessage, getMaxStreamLength());
                redisService.ackMessage(getStreamKey(), getConsumerGroup(), messageId);
                log.info("消息已重新入队: retryCount={}", retryCount + 1);
            }
        }
    }

    /**
     * 恢复未确认的 Pending 消息（应用重启后）
     * <p>认领空闲超过 {@link #getPendingMessageTimeoutMs()} 的消息并重新处理。</p>
     */
    private void recoverPendingMessages() {
        try {
            PendingResult pendingInfo = redisService.getPendingInfo(getStreamKey(), getConsumerGroup());
            if (pendingInfo == null || pendingInfo.getTotal() == 0) {
                return;
            }

            log.info("发现 {} 条未确认消息，开始恢复...", pendingInfo.getTotal());

            List<PendingEntry> pendingEntries = redisService.getPendingMessages(
                    getStreamKey(), getConsumerGroup(),
                    StreamMessageId.MIN, StreamMessageId.MAX, 100);

            if (pendingEntries == null || pendingEntries.isEmpty()) {
                return;
            }

            int recoveredCount = 0;
            for (PendingEntry entry : pendingEntries) {
                // 只认领空闲超过超时时间的消息
                if (entry.getIdleTime() >= getPendingMessageTimeoutMs()) {
                    Map<StreamMessageId, Map<String, String>> claimed =
                            redisService.claimMessages(getStreamKey(), getConsumerGroup(),
                                    getConsumerName(), getPendingMessageTimeoutMs(), entry.getId());

                    if (claimed != null && !claimed.isEmpty()) {
                        for (Map.Entry<StreamMessageId, Map<String, String>> e : claimed.entrySet()) {
                            try {
                                executorService.submit(() ->
                                        processMessageInternal(e.getKey(), e.getValue()));
                                recoveredCount++;
                            } catch (RejectedExecutionException ex) {
                                log.error("恢复 Pending 消息时线程池已满: messageId={}", e.getKey());
                            }
                        }
                    }
                }
            }

            if (recoveredCount > 0) {
                log.info("Pending 消息恢复完成: recoveredCount={}", recoveredCount);
            }
        } catch (Exception e) {
            log.warn("恢复 Pending 消息失败（可能是首次启动）: {}", e.getMessage());
        }
    }

    /**
     * 关闭线程池
     */
    private void shutdownExecutor() {
        if (executorService == null) {
            return;
        }
        executorService.shutdown();
        try {
            if (!executorService.awaitTermination(30, TimeUnit.SECONDS)) {
                log.warn("线程池未能在 30 秒内完成任务，强制关闭");
                executorService.shutdownNow();
                if (!executorService.awaitTermination(10, TimeUnit.SECONDS)) {
                    log.error("线程池未能正常关闭");
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            executorService.shutdownNow();
        }
    }

    /**
     * 解析消息中的重试次数
     */
    private int parseRetryCount(Map<String, String> message) {
        String retryStr = message.get("retryCount");
        if (retryStr == null) {
            return 0;
        }
        try {
            return Integer.parseInt(retryStr);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
