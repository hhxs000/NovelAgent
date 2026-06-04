package com.hhxs.novelagent.modules.document.service;

import com.hhxs.novelagent.config.TikaProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.tika.exception.TikaException;
import org.apache.tika.extractor.EmbeddedDocumentExtractor;
import org.apache.tika.metadata.DublinCore;
import org.apache.tika.metadata.HttpHeaders;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.parser.pdf.PDFParserConfig;
import org.apache.tika.sax.BodyContentHandler;
import org.springframework.stereotype.Service;
import org.xml.sax.ContentHandler;
import org.xml.sax.SAXException;

import java.io.IOException;
import java.io.InputStream;

/**
 * 文档解析服务
 * <p>
 * 使用 Apache Tika 解析各种文档格式（PDF、DOCX、TXT、MD），
 * 提取纯文本内容，并进行清洗去噪。
 * </p>
 *
 * <p>核心特性：</p>
 * <ul>
 *   <li>格式差异化解析 — 针对 PDF 等格式使用专用解析配置</li>
 *   <li>图片/链接过滤 — 通过 {@link EmbeddedDocumentExtractor} 禁用嵌入式资源解析，
 *       仅保留纯文本提取（Tika 解析图片、链接仅能生成无效占位文本）</li>
 *   <li>文件大小拦截 — 单文件 ≥5MB 直接拒绝解析</li>
 *   <li>文本清洗 — 通过 {@link TextCleaningPipeline} 进行多步去噪处理</li>
 *   <li>安全限制 — 限制最大文本提取大小，防止 OOM</li>
 * </ul>
 *
 * @author NovelAgent
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentParserService {

    /**
     * 最大文本提取大小（10MB）
     * 与文件大小限制保持一致，防止 OOM
     */
    private static final int MAX_TEXT_SIZE = 10 * 1024 * 1024;

    /**
     * Tika 配置属性（注入）
     */
    private final TikaProperties tikaProperties;

    /**
     * 文本清洗管道（注入）
     */
    private final TextCleaningPipeline cleaningPipeline;

    /**
     * 解析文档，提取纯文本内容并进行清洗
     *
     * @param inputStream 文档输入流
     * @param filename    文件名（用于检测类型）
     * @param fileSize    文件大小（字节），用于大小拦截
     * @return 解析结果（包含清洗后的文本和元数据）
     * @throws IOException IO异常
     */
    public ParseResult parse(InputStream inputStream, String filename, long fileSize) throws IOException {
        log.info("开始解析文档: filename={}, size={}", filename, fileSize);

        // [文件大小拦截] 单文件 ≥5MB 直接拒绝解析
        if (fileSize >= tikaProperties.getMaxFileSize()) {
            throw new IOException(String.format(
                    "文件过大，无法解析（最大支持 %.1fMB，当前 %.1fMB）",
                    tikaProperties.getMaxFileSize() / (1024.0 * 1024.0),
                    fileSize / (1024.0 * 1024.0)));
        }

        try {
            // 创建 Tika 自动检测解析器
            AutoDetectParser parser = new AutoDetectParser();

            // 使用 BodyContentHandler 限制最大文本提取大小
            BodyContentHandler bodyHandler = new BodyContentHandler(MAX_TEXT_SIZE);

            Metadata metadata = new Metadata();
            ParseContext context = new ParseContext();

            // 设置源文件名（帮助 Tika 检测文档类型）
            metadata.set(TikaCoreProperties.RESOURCE_NAME_KEY, filename);

            // === 格式差异化解析配置 ===
            configureParserForFormat(context, filename);

            // === 图片/链接过滤：通过 EmbeddedDocumentExtractor 禁用嵌入式资源解析 ===
            // Tika 解析图片、链接仅能生成无效占位文本，因此直接跳过
            context.set(EmbeddedDocumentExtractor.class, new EmbeddedDocumentExtractor() {
                @Override
                public boolean shouldParseEmbedded(Metadata metadata) {
                    // 不解析任何嵌入式资源（图片、链接等）
                    return false;
                }

                @Override
                public void parseEmbedded(InputStream input, ContentHandler handler,
                                          Metadata metadata, boolean outputHtml) {
                    // 空实现：跳过所有嵌入式资源
                }
            });

            // 执行文档解析
            parser.parse(inputStream, bodyHandler, metadata, context);

            // 提取 Tika 解析后的原始文本
            String rawContent = bodyHandler.toString();
            log.debug("Tika 原始提取: filename={}, rawLength={}", filename, rawContent.length());

            // 执行文本清洗去噪（空白压缩、控制字符清理、全角半角规范化等）
            String cleanedContent = cleaningPipeline.clean(rawContent);
            log.debug("清洗后文本: filename={}, cleanedLength={}", filename, cleanedContent.length());

            // 提取元数据
            String title = extractTitle(metadata, filename);
            String mimeType = metadata.get(HttpHeaders.CONTENT_TYPE);

            log.info("文档解析成功: filename={}, rawLength={}, cleanedLength={}, mimeType={}",
                    filename, rawContent.length(), cleanedContent.length(), mimeType);

            return new ParseResult(cleanedContent, title, mimeType, metadata);

        } catch (TikaException e) {
            log.error("Tika 解析失败: filename={}", filename, e);
            throw new IOException("文档解析失败（格式可能已损坏）: " + e.getMessage(), e);
        } catch (SAXException e) {
            log.error("SAX 解析失败: filename={}", filename, e);
            throw new IOException("文档解析失败（结构异常）: " + e.getMessage(), e);
        } catch (OutOfMemoryError e) {
            log.error("文档过大导致内存溢出: filename={}", filename);
            throw new IOException("文档过大，无法解析", e);
        } catch (Exception e) {
            log.error("文档解析失败: filename={}", filename, e);
            throw new IOException("文档解析失败: " + e.getMessage(), e);
        }
    }

    /**
     * 根据文件格式配置差异化解析参数
     * <p>针对不同文档格式设置专用解析配置，重点适配 PDF 格式解析规则</p>
     *
     * @param context   Tika 解析上下文
     * @param filename  文件名（用于判断格式）
     */
    private void configureParserForFormat(ParseContext context, String filename) {
        String extension = getExtension(filename);

        if ("pdf".equalsIgnoreCase(extension)) {
            // === PDF 专用解析配置 ===
            PDFParserConfig pdfConfig = new PDFParserConfig();
            // 不提取内嵌图片（避免无意义的图片文本污染向量化结果）
            pdfConfig.setExtractInlineImages(false);
            pdfConfig.setExtractUniqueInlineImagesOnly(false);
            // 不提取附件
            pdfConfig.setExtractAnnotationText(true);
            // 禁用图片渲染
            pdfConfig.setSuppressDuplicateOverlappingText(true);
            context.set(PDFParserConfig.class, pdfConfig);
            log.debug("已应用 PDF 专用解析配置: filename={}", filename);
        } else if ("docx".equalsIgnoreCase(extension)) {
            // === DOCX 解析配置 ===
            // DOCX 使用默认解析器即可，EmbeddedDocumentExtractor 已处理图片过滤
            log.debug("使用默认 DOCX 解析配置: filename={}", filename);
        } else if ("txt".equalsIgnoreCase(extension) || "md".equalsIgnoreCase(extension)) {
            // === 纯文本/Markdown 解析配置 ===
            // 纯文本格式无需特殊配置
            log.debug("使用纯文本解析配置: filename={}", filename);
        }
    }

    /**
     * 获取文件扩展名
     */
    private String getExtension(String filename) {
        if (filename == null || !filename.contains(".")) {
            return "";
        }
        return filename.substring(filename.lastIndexOf('.') + 1);
    }

    /**
     * 提取文档标题
     * <p>优先使用 Dublin Core 元数据中的标题，过滤掉文件名格式的假标题，
     * 其次使用文件名（不含扩展名）</p>
     *
     * @param metadata Tika 解析后的元数据
     * @param filename 原始文件名
     * @return 文档标题
     */
    private String extractTitle(Metadata metadata, String filename) {
        // 优先尝试 DublinCore TITLE（Property 类型）
        String title = metadata.get(DublinCore.TITLE);
        if (isValidTitle(title)) {
            return title;
        }
        // 其次尝试 DublinCore SUBJECT
        title = metadata.get(DublinCore.SUBJECT);
        if (isValidTitle(title)) {
            return title;
        }
        // 回退：使用文件名（去除扩展名）
        return extractTitleFromFilename(filename);
    }

    /**
     * 判断元数据标题是否有效（非空、非文件名格式）
     * <p>Tika 有时会将文件名本身填入 TITLE 字段（如 "世界观设定.pdf"），
     * 这种值需要被过滤掉</p>
     */
    private boolean isValidTitle(String title) {
        if (title == null || title.isEmpty()) {
            return false;
        }
        String lower = title.toLowerCase();
        return !lower.endsWith(".pdf")
                && !lower.endsWith(".docx")
                && !lower.endsWith(".doc")
                && !lower.endsWith(".txt")
                && !lower.endsWith(".md");
    }

    /**
     * 从文件名提取标题（去除扩展名）
     */
    private String extractTitleFromFilename(String filename) {
        if (filename != null && filename.contains(".")) {
            return filename.substring(0, filename.lastIndexOf('.'));
        }
        return filename != null ? filename : "未命名文档";
    }

    // ==================== 解析结果 ====================

    /**
     * 文档解析结果
     * <p>封装了解析后的纯文本、标题、MIME 类型和原始元数据</p>
     */
    public static class ParseResult {
        /** 清洗后的纯文本内容 */
        private final String content;
        /** 文档标题 */
        private final String title;
        /** MIME 类型 */
        private final String mimeType;
        /** Tika 解析元数据 */
        private final Metadata metadata;

        public ParseResult(String content, String title, String mimeType, Metadata metadata) {
            this.content = content;
            this.title = title;
            this.mimeType = mimeType;
            this.metadata = metadata;
        }

        public String getContent() {
            return content;
        }

        public String getTitle() {
            return title;
        }

        public String getMimeType() {
            return mimeType;
        }

        public Metadata getMetadata() {
            return metadata;
        }

        /**
         * 获取内容摘要（前 200 个字符），用于存储和展示
         *
         * @return 内容摘要，超过 200 字符时以 "..." 结尾
         */
        public String getContentSummary() {
            if (content == null || content.isEmpty()) {
                return "";
            }
            return content.length() <= 200 ? content : content.substring(0, 200) + "...";
        }

        public String getContentSummary(boolean isAI){
            return "使用AI进行内容总结与摘要，待实现";
        }
    }
}
