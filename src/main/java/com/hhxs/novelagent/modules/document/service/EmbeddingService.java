package com.hhxs.novelagent.modules.document.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 向量化服务
 * <p>
 * 统一使用 SpringAI 官方 {@link Document} 实体完成向量化封装，
 * 禁止自定义文档对象。通过 SpringAI 的 {@link EmbeddingModel} 调用
 * Embedding API 生成向量表示。
 * </p>
 *
 * <p>使用方式：</p>
 * <pre>
 *   // 构建 SpringAI Document 列表
 *   List&lt;Document&gt; documents = chunks.stream()
 *       .map(chunk -&gt; new Document(chunk.getText(), chunk.getMetadata()))
 *       .toList();
 *
 *   // 批量向量化
 *   EmbeddingResult result = embeddingService.embed(documents);
 * </pre>
 *
 * @author NovelAgent
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmbeddingService {

    /**
     * SpringAI Embedding 模型（注入）
     * <p>实际实现由 spring-ai-starter-model-openai 提供，
     * 通过 application.yml 中的 spring.ai.openai.embedding 配置连接</p>
     */
    private final EmbeddingModel embeddingModel;

    /**
     * 对单个 SpringAI Document 进行向量化
     *
     * @param document SpringAI Document 实体
     * @return 向量表示（浮点数组）
     */
    public float[] embed(Document document) {
        return embed(Collections.singletonList(document)).get(0);
    }

    /**
     * 批量向量化 SpringAI Document 列表
     * <p>使用 SpringAI 官方 EmbeddingModel 批量调用 API，
     * 比逐个调用效率更高</p>
     *
     * @param documents SpringAI Document 实体列表
     * @return 向量表示列表（与输入顺序一致）
     */
    public List<float[]> embed(List<Document> documents) {
        if (documents == null || documents.isEmpty()) {
            return Collections.emptyList();
        }

        log.info("开始批量向量化: documentCount={}", documents.size());

        // 提取所有文档的文本内容
        List<String> texts = documents.stream()
                .map(Document::getText)
                .toList();

        // 构建 SpringAI EmbeddingRequest
        EmbeddingRequest request = new EmbeddingRequest(texts, null);

        // 调用 Embedding API
        EmbeddingResponse response = embeddingModel.call(request);

        // 提取向量结果
        List<float[]> embeddings = new ArrayList<>();
        for (Embedding embedding : response.getResults()) {
            embeddings.add(embedding.getOutput());
        }

        log.info("批量向量化完成: inputCount={}, outputCount={}, dimension={}",
                documents.size(), embeddings.size(),
                embeddings.isEmpty() ? 0 : embeddings.get(0).length);

        return embeddings;
    }

    /**
     * 获取向量维度
     *
     * @return 向量维度，如果无法获取返回 0
     */
    public int dimensions() {
        try {
            List<float[]> result = embed(Collections.singletonList(
                    new Document("test", Map.of())));
            return result.isEmpty() ? 0 : result.get(0).length;
        } catch (Exception e) {
            log.warn("获取向量维度失败", e);
            return 0;
        }
    }
}
