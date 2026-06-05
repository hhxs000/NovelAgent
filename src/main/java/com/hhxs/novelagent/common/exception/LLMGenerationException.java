package com.hhxs.novelagent.common.exception;

/**
 * LLM 生成异常
 * <p>当大语言模型调用失败、超时或返回空内容时抛出。
 * 注意：检索成功但 LLM 挂掉，消息已被占位，此异常用于标记该消息为失败状态。</p>
 *
 * @author NovelAgent
 * @since 2026-06-04
 */
public class LLMGenerationException extends RAGChatException {

    public LLMGenerationException(String detail) {
        super("AI 生成回答失败: " + detail);
    }

    public LLMGenerationException(String detail, Throwable cause) {
        super("AI 生成回答失败: " + detail, cause);
    }

    @Override
    public int getHttpStatus() {
        return 502;
    }
}
