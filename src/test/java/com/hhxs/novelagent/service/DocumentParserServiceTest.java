package com.hhxs.novelagent.service;

import com.hhxs.novelagent.config.TikaProperties;
import com.hhxs.novelagent.modules.document.service.DocumentParserService;
import com.hhxs.novelagent.modules.document.service.TextCleaningPipeline;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * 文档解析服务测试
 *
 * @author NovelAgent
 */
@DisplayName("文档解析服务测试")
@ExtendWith(MockitoExtension.class)
class DocumentParserServiceTest {

    @Mock
    private TikaProperties tikaProperties;

    @Mock
    private TextCleaningPipeline cleaningPipeline;

    private DocumentParserService parserService;

    /**
     * 5MB 大小限制（与 TikaProperties 一致）
     */
    private static final long MAX_FILE_SIZE = 5 * 1024 * 1024;

    @BeforeEach
    void setUp() {
        // 配置 TikaProperties mock
        when(tikaProperties.getMaxFileSize()).thenReturn(MAX_FILE_SIZE);
        when(tikaProperties.getAllowExtensions()).thenReturn(Arrays.asList("pdf", "docx", "txt", "md"));
        when(tikaProperties.getAllowFileTypes()).thenReturn(Arrays.asList(
                "application/pdf",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "text/plain",
                "text/markdown"
        ));

        parserService = new DocumentParserService(tikaProperties, cleaningPipeline);
    }

    // ==================== ParseResult 单元测试 ====================

    @Nested
    @DisplayName("ParseResult 单元测试")
    class ParseResultTest {

        @Test
        @DisplayName("getContentSummary - 空内容返回空字符串")
        void getContentSummary_EmptyContent_ReturnsEmpty() {
            DocumentParserService.ParseResult result = new DocumentParserService.ParseResult(
                    "", "title", "text/plain", null);
            assertEquals("", result.getContentSummary());
        }

        @Test
        @DisplayName("getContentSummary - null 内容返回空字符串")
        void getContentSummary_NullContent_ReturnsEmpty() {
            DocumentParserService.ParseResult result = new DocumentParserService.ParseResult(
                    null, "title", "text/plain", null);
            assertEquals("", result.getContentSummary());
        }

        @Test
        @DisplayName("getContentSummary - 短文本返回全文")
        void getContentSummary_ShortText_ReturnsFullText() {
            String shortText = "这是不到200字的文本。";
            DocumentParserService.ParseResult result = new DocumentParserService.ParseResult(
                    shortText, "title", "text/plain", null);
            assertEquals(shortText, result.getContentSummary());
        }

        @Test
        @DisplayName("getContentSummary - 长文本返回前200字+省略号")
        void getContentSummary_LongText_ReturnsTruncatedWithEllipsis() {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 50; i++) {
                sb.append("这是测试文本。");
            }
            String longText = sb.toString();

            DocumentParserService.ParseResult result = new DocumentParserService.ParseResult(
                    longText, "title", "text/plain", null);

            String summary = result.getContentSummary();
            assertTrue(summary.endsWith("..."), "摘要应以 ... 结尾");
            assertEquals(200 + 3, summary.length(), "摘要长度应为 203 (200 + ...)");
        }
    }

    // ==================== 解析集成测试 ====================

    @Nested
    @DisplayName("文档解析集成测试")
    class ParseIntegrationTest {

        @TempDir
        Path tempDir;

        @Test
        @DisplayName("parse - 纯文本文件解析成功并经过清洗")
        void parse_PlainText_ReturnsCleanedResult() throws IOException {
            String rawContent = "这是原始文本内容。\n\n\n\n\n多余空白行。";
            String cleanedContent = "这是清洗后的文本内容。";
            when(cleaningPipeline.clean(rawContent)).thenReturn(cleanedContent);

            byte[] fileBytes = rawContent.getBytes(StandardCharsets.UTF_8);
            try (InputStream inputStream = new ByteArrayInputStream(fileBytes)) {
                DocumentParserService.ParseResult result =
                        parserService.parse(inputStream, "test.txt", fileBytes.length);

                assertNotNull(result);
                assertEquals(cleanedContent, result.getContent());
                assertEquals("test", result.getTitle());
                verify(cleaningPipeline, times(1)).clean(rawContent);
            }
        }

        @Test
        @DisplayName("parse - 空文件返回空内容")
        void parse_EmptyFile_ReturnsEmptyContent() throws IOException {
            when(cleaningPipeline.clean(anyString())).thenReturn("");

            byte[] fileBytes = "".getBytes(StandardCharsets.UTF_8);
            try (InputStream inputStream = new ByteArrayInputStream(fileBytes)) {
                DocumentParserService.ParseResult result =
                        parserService.parse(inputStream, "empty.txt", fileBytes.length);

                assertNotNull(result);
                assertEquals("", result.getContent());
            }
        }

        @Test
        @DisplayName("parse - DOCX 文件解析（简易测试）")
        void parse_DocxFile_ReturnsContent() throws IOException {
            byte[] docxBytes = createMinimalDocx();
            when(cleaningPipeline.clean(anyString())).thenReturn("docx content");

            try (InputStream inputStream = new ByteArrayInputStream(docxBytes)) {
                DocumentParserService.ParseResult result =
                        parserService.parse(inputStream, "test.docx", docxBytes.length);

                assertNotNull(result);
                assertEquals("docx content", result.getContent());
            }
        }

        @Test
        @DisplayName("parse - 中文文件名正确提取标题")
        void parse_ChineseFilename_ExtractsTitleCorrectly() throws IOException {
            String content = "测试内容";
            when(cleaningPipeline.clean(anyString())).thenReturn(content);

            byte[] fileBytes = content.getBytes(StandardCharsets.UTF_8);
            try (InputStream inputStream = new ByteArrayInputStream(fileBytes)) {
                DocumentParserService.ParseResult result =
                        parserService.parse(inputStream, "世界观设定.txt", fileBytes.length);

                assertNotNull(result);
                assertEquals("世界观设定", result.getTitle());
            }
        }

        @Test
        @DisplayName("parse - 无扩展名文件名使用完整文件名作为标题")
        void parse_NoExtension_ReturnsFullFilenameAsTitle() throws IOException {
            String content = "test content";
            when(cleaningPipeline.clean(anyString())).thenReturn(content);

            byte[] fileBytes = content.getBytes(StandardCharsets.UTF_8);
            try (InputStream inputStream = new ByteArrayInputStream(fileBytes)) {
                DocumentParserService.ParseResult result =
                        parserService.parse(inputStream, "README", fileBytes.length);

                assertEquals("README", result.getTitle());
            }
        }

        @Test
        @DisplayName("parse - 文件大小超过 5MB 限制时抛出 IOException")
        void parse_FileExceedsMaxSize_ThrowsIOException() {
            String content = "test content";
            byte[] fileBytes = content.getBytes(StandardCharsets.UTF_8);

            // 传入超过 5MB 的文件大小
            long oversized = MAX_FILE_SIZE + 1;
            try (InputStream inputStream = new ByteArrayInputStream(fileBytes)) {
                IOException exception = assertThrows(IOException.class, () ->
                        parserService.parse(inputStream, "large.pdf", oversized));
                assertTrue(exception.getMessage().contains("文件过大"),
                        "异常消息应包含'文件过大': " + exception.getMessage());
            } catch (IOException e) {
                fail("不应抛出此异常: " + e.getMessage());
            }
        }

        @Test
        @DisplayName("parse - 刚好等于 5MB 限制时抛出 IOException")
        void parse_FileEqualsMaxSize_ThrowsIOException() {
            String content = "test content";
            byte[] fileBytes = content.getBytes(StandardCharsets.UTF_8);

            try (InputStream inputStream = new ByteArrayInputStream(fileBytes)) {
                IOException exception = assertThrows(IOException.class, () ->
                        parserService.parse(inputStream, "boundary.pdf", MAX_FILE_SIZE));
                assertTrue(exception.getMessage().contains("文件过大"),
                        "刚好等于 5MB 应被拒绝: " + exception.getMessage());
            } catch (IOException e) {
                fail("不应抛出此异常: " + e.getMessage());
            }
        }

        @Test
        @DisplayName("parse - 文件大小在限制内正常解析")
        void parse_FileWithinSizeLimit_ParsesSuccessfully() throws IOException {
            String content = "normal content";
            when(cleaningPipeline.clean(anyString())).thenReturn(content);

            byte[] fileBytes = content.getBytes(StandardCharsets.UTF_8);
            // 传入合法的大小（小于 5MB）
            long validSize = 1024; // 1KB
            try (InputStream inputStream = new ByteArrayInputStream(fileBytes)) {
                DocumentParserService.ParseResult result =
                        parserService.parse(inputStream, "small.pdf", validSize);

                assertNotNull(result);
                assertEquals(content, result.getContent());
            }
        }

        @Test
        @DisplayName("parse - inputStream 异常时抛出 IOException")
        void parse_StreamException_ThrowsIOException() {
            InputStream badStream = new InputStream() {
                @Override
                public int read() throws IOException {
                    throw new IOException("模拟读取异常");
                }
            };

            assertThrows(IOException.class, () ->
                    parserService.parse(badStream, "test.txt", 1024));
        }

        // ==================== 辅助方法 ====================

        /**
         * 创建一个极简的、合法的 DOCX 文件（ZIP 格式）
         */
        private byte[] createMinimalDocx() throws IOException {
            java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
            try (java.util.zip.ZipOutputStream zos = new java.util.zip.ZipOutputStream(baos)) {
                java.util.zip.ZipEntry contentTypesEntry = new java.util.zip.ZipEntry("[Content_Types].xml");
                zos.putNextEntry(contentTypesEntry);
                zos.write("""
                        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                        <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                          <Default Extension="rels"
                            ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                          <Default Extension="xml" ContentType="application/xml"/>
                          <Override PartName="/word/document.xml"
                            ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
                        </Types>
                        """.getBytes(StandardCharsets.UTF_8));
                zos.closeEntry();

                java.util.zip.ZipEntry relsEntry = new java.util.zip.ZipEntry("_rels/.rels");
                zos.putNextEntry(relsEntry);
                zos.write("""
                        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                          <Relationship Id="rId1"
                            Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument"
                            Target="word/document.xml"/>
                        </Relationships>
                        """.getBytes(StandardCharsets.UTF_8));
                zos.closeEntry();

                java.util.zip.ZipEntry docEntry = new java.util.zip.ZipEntry("word/document.xml");
                zos.putNextEntry(docEntry);
                zos.write("""
                        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                        <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
                          <w:body>
                            <w:p>
                              <w:r>
                                <w:t>Hello World from DOCX</w:t>
                              </w:r>
                            </w:p>
                          </w:body>
                        </w:document>
                        """.getBytes(StandardCharsets.UTF_8));
                zos.closeEntry();
            }
            return baos.toByteArray();
        }
    }

    // ==================== 内容摘要边界测试 ====================

    @Test
    @DisplayName("getContentSummary - 正好200字符返回全文（不带省略号）")
    void getContentSummary_Exactly200Chars_ReturnsFullText() {
        String text200 = "1234567890".repeat(20);
        DocumentParserService.ParseResult result = new DocumentParserService.ParseResult(
                text200, "title", "text/plain", null);
        String summary = result.getContentSummary();
        assertEquals(200, summary.length());
        assertFalse(summary.endsWith("..."));
    }

    @Test
    @DisplayName("getContentSummary - 201字符返回200+省略号")
    void getContentSummary_201Chars_ReturnsTruncated() {
        String text201 = "1234567890".repeat(20) + "1";
        DocumentParserService.ParseResult result = new DocumentParserService.ParseResult(
                text201, "title", "text/plain", null);
        String summary = result.getContentSummary();
        assertEquals(203, summary.length());
        assertTrue(summary.endsWith("..."));
    }
}
