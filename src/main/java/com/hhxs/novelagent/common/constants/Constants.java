package com.hhxs.novelagent.common.constants;

/**
 * 通用常量接口
 * <p>集中存放项目中通用的常量字段，避免魔法值散落各处</p>
 *
 * @author NovelAgent
 * @since 2026-06-03
 */
public interface Constants {

    // ==================== 文件上传相关 ====================

    /** 文件上传最大大小：5MB */
    Integer MAX_FILE_SIZE = 5 * 1024 * 1024;

    // ==================== RAG 对话 - 检索参数 ====================

    /** RAG 对话默认检索片段数 */
    Integer DEFAULT_TOP_K = 5;

    /** RAG 对话最大检索片段数 */
    Integer MAX_TOP_K = 20;

    // ==================== RAG 对话 - 问题长度分级阈值 ====================

    /** 短查询上限（字符数），≤10 为短查询 */
    Integer QUERY_SHORT_MAX_LENGTH = 10;

    /** 中等查询上限（字符数），11~50 为中等查询 */
    Integer QUERY_MEDIUM_MAX_LENGTH = 50;

    // ==================== RAG 对话 - 短查询（≤10字）召回参数 ====================

    /** 短查询首轮召回数（歧义大，需多点召回） */
    Integer SHORT_QUERY_TOP_K = 8;

    /** 短查询首轮相似度阈值 */
    Double SHORT_QUERY_SCORE_THRESHOLD = 0.60;

    // ==================== RAG 对话 - 中等查询（11-50字）召回参数 ====================

    /** 中等查询首轮召回数 */
    Integer MEDIUM_QUERY_TOP_K = 5;

    /** 中等查询首轮相似度阈值 */
    Double MEDIUM_QUERY_SCORE_THRESHOLD = 0.70;

    // ==================== RAG 对话 - 长查询（>50字）召回参数 ====================

    /** 长查询首轮召回数（语义明确，精确匹配） */
    Integer LONG_QUERY_TOP_K = 3;

    /** 长查询首轮相似度阈值 */
    Double LONG_QUERY_SCORE_THRESHOLD = 0.75;

    // ==================== RAG 对话 - 第二轮扩召回系数 ====================

    /** 第二轮扩召回 topK 倍数 */
    Double SECOND_RETRIEVAL_TOP_K_MULTIPLIER = 2.0;

    /** 第二轮扩召回相似度阈值下调量 */
    Double SECOND_RETRIEVAL_SCORE_DELTA = 0.10;

    /** 扩召回时最低 topK 保底值 */
    Integer SECOND_RETRIEVAL_MIN_TOP_K = 2;

    // ==================== RAG 对话 - 对话记忆 ====================

    /** 加载历史对话轮次上限（用于 LLM 上下文构建） */
    Integer CHAT_HISTORY_MAX_ROUNDS = 5;

    // ==================== RAG 对话 - 会话 ====================

    /** 默认会话标题 */
    String DEFAULT_CHAT_SESSION_TITLE = "新对话";

    // ==================== RAG 对话 - 消息状态 ====================

    /** 消息状态：占位，等待处理 */
    Integer MSG_STATUS_PENDING = 0;

    /** 消息状态：正在流式生成中 */
    Integer MSG_STATUS_STREAMING = 1;

    /** 消息状态：已完成 */
    Integer MSG_STATUS_COMPLETED = 2;

    /** 消息状态：失败 */
    Integer MSG_STATUS_FAILED = 3;

    // ==================== RAG 对话 - 会话状态 ====================

    /** 会话状态：正常 */
    Integer SESSION_STATUS_ACTIVE = 0;

    /** 会话状态：已删除 */
    Integer SESSION_STATUS_DELETED = 1;

    // ==================== RAG 对话 - Redis Stream ====================

    /** RAG 对话任务 Stream Key */
    String RAG_CHAT_STREAM_KEY = "novel:rag:chat:stream";

    /** RAG 对话消费者组 */
    String RAG_CHAT_CONSUMER_GROUP = "rag-chat-processing-group";

    // ==================== RAG 对话 - SSE 事件名称 ====================

    /** SSE 事件：系统状态（思考/检索中） */
    String SSE_EVENT_THINKING = "thinking";

    /** SSE 事件：LLM 生成内容块 */
    String SSE_EVENT_CHUNK = "chunk";

    /** SSE 事件：引用来源列表 */
    String SSE_EVENT_SOURCES = "sources";

    /** SSE 事件：生成完成 */
    String SSE_EVENT_DONE = "done";

    /** SSE 事件：异常/失败 */
    String SSE_EVENT_ERROR = "error";

    // ==================== RAG 对话 - SSE 超时 ====================

    /** SSE 流式连接超时时间（毫秒），默认 5 分钟 */
    Long RAG_CHAT_SSE_TIMEOUT_MS = 300_000L;
}
