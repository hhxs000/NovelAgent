# 通用文档上传功能设计文档

> **重构说明（2026-06-03）**：原"小说设定文档上传功能"已重构为"通用文档上传功能"。
> 上传功能不再绑定小说设定业务，支持**章节文件（CHAPTER）**和**设定文件（SETTING）**两种类型，
> 各自走专属处理路径。
> 旧小说设定专用代码已标记为 `@Deprecated`，由新的通用文档上传组件替代。

---

## 一、总体要求

1. 文档解析流程：文档格式校验 → 文档去重判断 → 文档解析(Tika) → 文档元数据存储 → 文档内容存储（RustFS）
2. 异步向量化，采用 RedisStream
3. 文档切分策略：token分块 + 语义(注意中文符号) + 重叠token
4. 向量化失败重试机制
5. 文档大小上限 5MB
6. 面向通用文档知识库，不再绑定小说设定业务
7. 向量化时必须使用 Spring AI `Document` 对象
8. `Document.content` 保存分块文本
9. `Document.metadata` 只保存文档知识库 id（`d_id`）
10. DashScope API batch size <= 10，必须分批处理

---

## 二、功能架构设计

### 2.1 整体流程图

```
用户上传文档（指定 docType: CHAPTER / SETTING）
    ↓
[1] 文档格式校验（文件类型、大小 ≤ 5MB）
    ↓
[2] 计算文档 Hash（SHA-256）
    ↓
[3] 按 docType 路由 ──┬── CHAPTER → 查询 t_chapter 判重
                      └── SETTING → 查询 t_general_setting 判重
    ↓ 重复则返回已有记录
[4] 文档解析（Apache Tika，跳过图片）
    ↓
[5] 文档内容存储（RustFS）:
    CHAPTER → chapters/{novelId}/{hash}.txt
    SETTING → general-docs/{userId}/{hash}.txt
    ↓
[6] 文档元数据存储:
    CHAPTER → t_chapter 表
    SETTING → t_general_setting 表
    ↓
[7] 发送 RedisStream 消息（含 docId + docType）
    ↓
返回上传成功响应（含 docId + docType）
```

### 2.2 异步向量化流程

```
RedisStream 消费者监听
    ↓
[1] 接收向量化任务消息（含 docId）
    ↓
[2] 从 RustFS 读取文档内容
    ↓
[3] 文档切分（Token分块 + 语义边界 + 重叠Token）
    ↓
[4] 构建 Spring AI Document 列表：
    - Document.content = 分块文本
    - Document.metadata = {"d_id": docId}  ← 仅此一个字段
    ↓
[5] 批量生成 Embedding（每批 ≤ 10 个 Document）
    ↓
[6] 存储向量块（t_vector_chunk 表，sourceType="GENERAL_SETTING"）
    ↓
[7] 更新向量化状态
    ↓ 失败时
[8] 重试机制（指数退避，最大3次）
```

---

## 三、存储架构设计

### 3.1 RustFS 对象存储

**存储架构**：
```
用户上传文档 → 应用服务器 → RustFS (S3兼容)
                              ↓
                         novel-agent bucket
                              ↓
                    general-docs/{userId}/{contentHash}.txt
```

**存储路径规范**：
- Bucket: `novel-agent`
- Key: `general-docs/{userId}/{contentHash}.txt`
- Content-Type: `text/plain; charset=utf-8`

### 3.2 数据库表

使用已有的 `t_general_setting` 表存储文档元数据：

| 字段 | 说明 |
|------|------|
| id | 文档知识库 ID（自增主键，即 d_id） |
| user_id | 上传用户 ID |
| name | 文档名称 |
| description | 文档描述 |
| content_summary | 内容摘要（前200字符） |
| content_path | RustFS 存储路径 |
| content_hash | SHA-256 内容哈希 |
| content_size | 文件大小（字节） |
| vector_status | 向量化状态：0-未处理，1-处理中，2-已完成，3-失败 |
| vector_chunk_count | 向量块数量 |
| type | 设定类型：0-通用设定，1-小说专有设定（通用上传固定为0） |
| status | 启用状态：0-未启用，1-启用（ActiveStatus枚举） |

向量块使用已有的 `t_vector_chunk` 表，`source_type` = `"GENERAL_SETTING"`，
`source_id` = `t_general_setting.id`（即 `d_id`）。

---

## 四、详细设计

### 4.1 文档格式校验

**支持的文件格式（不变）：**
| 格式 | MIME类型 | 文件扩展名 |
|------|----------|-----------|
| PDF | application/pdf | .pdf |
| Word | application/vnd.openxmlformats-officedocument.wordprocessingml.document | .docx |
| 纯文本 | text/plain | .txt |
| Markdown | text/markdown | .md |

**校验规则（不变）：**
- 文件大小限制：最大 5MB（≥5MB 直接拒绝）
- 文件扩展名白名单校验（通过 `TikaProperties` 配置类）
- MIME 类型校验（防止扩展名伪造）

### 4.2 文档去重判断

**去重策略（全量判重）：**
- 使用 SHA-256 计算文档内容 Hash
- 查询 `t_general_setting` 表中是否存在相同 `content_hash`（全局判重）
- 如果重复，返回已有记录，避免重复处理

### 4.3 文档解析（Apache Tika）

复用现有 `DocumentParserService`，无需修改。

### 4.4 文档切分策略

复用现有 `TextChunkService`，无需修改。

### 4.5 Spring AI Document 使用方式（核心变更）

**分块后构建 Document 对象**：

```java
// 构建 Spring AI Document 列表
List<Document> documents = new ArrayList<>();
for (TextChunkService.TextChunk chunk : chunks) {
    // metadata 只保存文档知识库 id（d_id）
    Map<String, Object> metadata = new HashMap<>();
    metadata.put("d_id", docId);

    // content 保存分块文本
    Document doc = new Document(chunk.getText(), metadata);
    documents.add(doc);
}
```

**关键约定**：
- `Document.content` = 分块文本（`chunk.getText()`）
- `Document.metadata` = `{"d_id": docId}`，仅此一个键值对
- **不再保存** novelId、userId、sourceType、sourceId、chunkIndex 等旧字段到 metadata

### 4.6 DashScope 批量处理策略

DashScope API 限制 `batch size <= 10`，因此向量化时必须分批处理：

```java
private static final int DASHSCOPE_MAX_BATCH_SIZE = 10;

// 分批调用 EmbeddingService
List<Document> documents = buildDocuments(chunks, docId);
List<float[]> allEmbeddings = new ArrayList<>();

for (int i = 0; i < documents.size(); i += DASHSCOPE_MAX_BATCH_SIZE) {
    int end = Math.min(i + DASHSCOPE_MAX_BATCH_SIZE, documents.size());
    List<Document> batch = documents.subList(i, end);
    List<float[]> batchEmbeddings = embeddingService.embed(batch);
    allEmbeddings.addAll(batchEmbeddings);
}
```

**设计要求**：
- 每批最多 10 个 Document
- 最后一批不足 10 条时正常处理
- 单批失败时抛出明确异常（包含批次信息和失败原因）
- 异常处理保证错误信息可追溯

### 4.7 异步向量化（RedisStream）

**Stream 结构（变更）**：
- Stream Key: `novel:vector:stream`（保持不变）
- Consumer Group: `vector-processing-group`（保持不变）
- 消息格式变更：
```json
{
  "docId": "123",
  "userId": "789",
  "contentPath": "general-docs/789/abc123.txt",
  "retryCount": "0",
  "timestamp": "1234567890"
}
```

**关键变更**：消息中不再使用 `settingId`，改用 `docId`（对应 `t_general_setting.id`）。

### 4.8 向量存储

**向量块保存**：
- 使用已有的 `t_vector_chunk` 表
- `source_type` = `"GENERAL_SETTING"`
- `source_id` = `docId`（即 `t_general_setting.id`）
- `novel_id` = `null`（通用文档不绑定小说）
- 批量保存（MyBatis Plus saveBatch）

---

## 五、接口设计

### 5.1 上传通用文档

```
POST /api/document/upload
Content-Type: multipart/form-data
```

**请求参数：**
| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| file | File | 是 | 文档文件（≤5MB） |
| docName | String | 否 | 文档名称（默认使用文件名） |
| description | String | 否 | 文档描述 |

**响应结果：**
```json
{
  "code": 200,
  "message": "操作成功",
  "data": {
    "docId": 1,
    "docName": "世界观设定",
    "vectorStatus": 0,
    "message": "文档已上传，正在异步处理向量化"
  }
}
```

### 5.2 查询向量化状态

```
GET /api/document/{docId}/vector-status
```

### 5.3 获取文档列表

```
GET /api/document/list
```

### 5.4 删除文档

```
DELETE /api/document/{docId}
```

---

## 六、代码结构（变更后）

```
src/main/java/com/hhxs/novelagent/
├── config/
│   ├── TikaProperties.java                  # 不变（通用配置）
│   └── RedisStreamConfig.java               # 不变（Stream Key 不变）
├── controller/
│   ├── NovelSettingController.java          # @Deprecated 标记，保留兼容
│   └── DocumentController.java              # 【新增】通用文档上传控制器
├── service/
│   ├── INovelSettingService.java            # @Deprecated 标记，保留兼容
│   ├── IDocumentService.java                # 【新增】通用文档服务接口
│   ├── impl/
│   │   ├── NovelSettingServiceImpl.java     # @Deprecated 标记，保留兼容
│   │   └── DocumentServiceImpl.java         # 【新增】通用文档服务实现
│   ├── NovelSettingTransactionService.java  # @Deprecated 标记，保留兼容
│   ├── DocumentTransactionService.java      # 【新增】通用文档事务服务
│   ├── DocumentValidationService.java       # 【修改】支持 t_general_setting 判重
│   ├── DocumentParserService.java           # 不变（通用解析）
│   ├── TextCleaningPipeline.java            # 不变（通用清洗）
│   ├── TextChunkService.java                # 不变（通用切分）
│   ├── EmbeddingService.java                # 【修改】新增加 DashScope 分批方法
│   ├── RustFsStorageService.java            # 【修改】新增 general-docs 路径构建方法
│   └── VectorStreamConsumer.java            # 【修改】支持 docId 消息格式
├── entity/
│   ├── dto/
│   │   ├── SettingUploadDTO.java            # @Deprecated 标记
│   │   └── DocumentUploadDTO.java           # 【新增】上传请求DTO
│   ├── vo/
│   │   ├── SettingVO.java                   # @Deprecated 标记
│   │   ├── VectorStatusVO.java              # 不变
│   │   └── DocumentVO.java                  # 【新增】文档响应VO
│   └── po/
│       ├── TNovelSetting.java               # @Deprecated(forRemoval = true)
│       ├── TGeneralSetting.java             # 【复用】通用设定实体（数据表已有）
│       └── TVectorChunk.java                # @Deprecated 但继续使用（数据表已有）
├── listener/
│   └── VectorStreamConsumer.java            # 【修改】解析 docId 替代 settingId
└── common/
    ├── FileUtil.java                        # 不变
    └── Result.java                          # 不变
```

---

## 七、旧逻辑兼容与删除策略

### 7.1 保留并标记为废弃
- `NovelSettingController` → 添加 `@Deprecated` 注解
- `INovelSettingService` → 添加 `@Deprecated` 注解
- `NovelSettingServiceImpl` → 添加 `@Deprecated` 注解
- `NovelSettingTransactionService` → 添加 `@Deprecated` 注解
- `SettingUploadDTO` → 添加 `@Deprecated` 注解
- `SettingVO` → 添加 `@Deprecated` 注解

### 7.2 不变（继续使用）
- `DocumentParserService` — 通用解析，无需修改
- `TextCleaningPipeline` — 通用清洗，无需修改
- `TextChunkService` — 通用切分，无需修改
- `TikaProperties` — 通用配置，无需修改
- `FileUtil` — 通用工具，无需修改
- `RustFsStorageService`（核心功能） — 继续使用，新增 general-docs 路径方法

### 7.3 修改
- `EmbeddingService` — 新增 DashScope 分批方法
- `VectorStreamConsumer` — 支持 docId 消息格式
- `DocumentValidationService` — 支持 t_general_setting 判重
- `RustFsStorageService` — 新增 `buildGeneralDocKey()` 方法

---

## 八、安全考虑

1. **文件类型校验**：双重校验（扩展名 + MIME类型）
2. **文件大小限制**：5MB 硬限制
3. **文件名处理**：防止路径遍历攻击
4. **权限校验**：上传需登录，查询/删除需校验文档归属
5. **并发控制**：分布式锁防止向量化任务并发执行

---

## 九、性能优化

1. **异步处理**：向量化任务异步执行，不阻塞上传请求
2. **DashScope 批量处理**：每批 ≤ 10 个 Document，平衡效率与 API 限制
3. **缓存机制**：文档 Hash 判重，避免重复处理
4. **连接池**：Redis 和数据库连接池配置

---

## 十、涉及的关键类与方法变更

| 类 | 变更类型 | 说明 |
|----|---------|------|
| `DocumentController` | 新增 | 通用文档上传 REST 接口 |
| `IDocumentService` | 新增 | 通用文档服务接口 |
| `DocumentServiceImpl` | 新增 | 通用文档服务实现 |
| `DocumentTransactionService` | 新增 | 事务管理服务 |
| `DocumentUploadDTO` | 新增 | 上传请求 DTO |
| `DocumentVO` | 新增 | 文档响应 VO |
| `EmbeddingService` | 修改 | 新增 `embedBatch(List<Document>, int batchSize)` 方法 |
| `VectorStreamConsumer` | 修改 | `parseSettingId` → `parseDocId`，消息字段 `settingId` → `docId` |
| `RustFsStorageService` | 修改 | 新增 `buildGeneralDocKey(userId, contentHash)` 方法 |
| `DocumentValidationService` | 修改 | 新增 `checkDuplicateGeneral()` 方法 |
| `NovelSettingController` | 废弃 | 添加 `@Deprecated` |
| `INovelSettingService` | 废弃 | 添加 `@Deprecated` |
| `NovelSettingServiceImpl` | 废弃 | 添加 `@Deprecated` |
| `NovelSettingTransactionService` | 废弃 | 添加 `@Deprecated` |
