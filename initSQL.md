# NovelAgent 数据库表设计方案

## 项目概述

NovelAgent 是一个 AI 辅助写小说平台，本文档描述了数据库的表设计方案。

**设计原则**：
- 满足开闭原则（对扩展开放，对修改关闭）
- 大文本外置存储（RustFS 存储内容，数据库存元数据）
- **RAG 向量检索**（支持语义搜索，辅助 AI 创作）

---

## 存储架构

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                            应用层 (Spring Boot)                              │
│                                                                             │
│   ┌─────────────┐    ┌─────────────┐    ┌─────────────┐    ┌─────────────┐  │
│   │  小说创作   │    │  RAG 检索   │    │  AI 辅助    │    │  内容管理   │  │
│   └──────┬──────┘    └──────┬──────┘    └──────┬──────┘    └──────┬──────┘  │
└──────────┼──────────────────┼──────────────────┼──────────────────┼─────────┘
           │                  │                  │                  │
           ▼                  ▼                  ▼                  ▼
┌───────────────┐    ┌───────────────┐    ┌───────────────┐    ┌───────────────┐
│   PostgreSQL  │    │   pgvector    │    │    RustFS     │    │     Redis     │
│   (元数据)    │    │  (向量检索)   │    │  (文件存储)   │    │   (缓存)      │
├───────────────┤    ├───────────────┤    ├───────────────┤    ├───────────────┤
│ • 用户信息    │    │ • 文本向量    │    │ • 章节正文    │    │ • 热点内容    │
│ • 小说元数据  │    │ • 相似度索引  │    │ • 大纲详情    │    │ • 会话信息    │
│ • 统计数据    │    │ • HNSW 索引   │    │ • 人物描述    │    │ • 搜索缓存    │
│ • 状态/配置   │    │               │    │ • 图片/头像   │    │               │
└───────────────┘    └───────────────┘    └───────────────┘    └───────────────┘
```

---

## RAG 检索架构

### 什么是 RAG？

RAG (Retrieval-Augmented Generation) 是一种结合检索和生成的 AI 技术：
1. **检索**：从知识库中找到与用户问题相关的文本片段
2. **生成**：将检索到的片段作为上下文，让 LLM 生成回答

### RAG 在小说创作中的应用

| 应用场景 | 说明 |
|----------|------|
| **一致性检查** | 检查新写内容是否与已有设定、人物性格一致 |
| **情节检索** | 查找之前写过的相关情节、伏笔 |
| **人物关系查询** | 查询人物之间的关系网络 |
| **世界观查询** | 检索世界观设定、力量体系等 |
| **写作建议** | 基于已有内容生成写作建议 |
| **续写辅助** | 基于上下文生成续写内容 |

### RAG 工作流程

```
1. 文本分块 (Chunking)
   │
   ├─ 章节内容 → 按段落/固定长度分块
   ├─ 大纲内容 → 按节点分块
   ├─ 人物描述 → 按属性分块
   └─ 设定内容 → 按主题分块
   │
   ▼
2. 向量化 (Embedding)
   │
   └─ 使用 Embedding 模型（如 BGE-M3）将文本转为向量
   │
   ▼
3. 存储向量 (Storage)
   │
   └─ 存入 t_vector_chunk 表（pgvector）
   │
   ▼
4. 查询检索 (Retrieval)
   │
   ├─ 用户输入 → 向量化
   ├─ 向量相似度搜索（余弦相似度）
   └─ 返回 Top-K 相关文本块
   │
   ▼
5. 生成回答 (Generation)
   │
   └─ 将检索到的文本块作为上下文，调用 LLM 生成回答
```

---

## 表关系概览

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                              配置表区域                                      │
├─────────────────────────────────────────────────────────────────────────────┤
│  t_config_status  │  t_config_genre  │  t_config_relation_type             │
│  t_config_outline_type  │  t_config_embedding_model (新增)                 │
└─────────────────────────────────────────────────────────────────────────────┘
                                    │
                                    ▼
┌─────────────────────────────────────────────────────────────────────────────┐
│                              业务表区域                                      │
├─────────────────────────────────────────────────────────────────────────────┤
│  t_user → t_novel → t_chapter / t_character / t_novel_outline              │
│  t_general_setting / t_novel_setting                                       │
└─────────────────────────────────────────────────────────────────────────────┘
                                    │
                                    ▼
┌─────────────────────────────────────────────────────────────────────────────┐
│                           向量存储区域 (RAG)                                 │
├─────────────────────────────────────────────────────────────────────────────┤
│                          t_vector_chunk (核心)                               │
│  ┌──────────────────────────────────────────────────────────────────────┐   │
│  │ • novel_id, user_id        → 数据隔离                               │   │
│  │ • source_type, source_id   → 来源追踪                               │   │
│  │ • chunk_text               → 原始文本                               │   │
│  │ • embedding (VECTOR)       → 向量表示                               │   │
│  │ • metadata (JSONB)         → 扩展信息                               │   │
│  └──────────────────────────────────────────────────────────────────────┘   │
│                                    │                                        │
│                                    ▼                                        │
│                    search_similar_chunks() 函数                              │
│                    HNSW 索引 (vector_cosine_ops)                            │
└─────────────────────────────────────────────────────────────────────────────┘
```

---

## 配置表设计

### 1. 状态配置表 (t_config_status)

| 字段名 | 类型 | 说明 |
|--------|------|------|
| id | BIGSERIAL | 主键 |
| entity_type | VARCHAR(50) | 实体类型 |
| status_code | SMALLINT | 状态码 |
| status_name | VARCHAR(50) | 状态名称 |

### 2. 题材类型配置表 (t_config_genre)

| 字段名 | 类型 | 说明 |
|--------|------|------|
| id | BIGSERIAL | 主键 |
| parent_id | BIGINT | 父题材ID（支持层级） |
| genre_code | VARCHAR(50) | 题材编码 |
| genre_name | VARCHAR(50) | 题材名称 |

### 3. 关系类型配置表 (t_config_relation_type)

| 字段名 | 类型 | 说明 |
|--------|------|------|
| id | BIGSERIAL | 主键 |
| type_code | VARCHAR(50) | 关系类型编码 |
| type_name | VARCHAR(50) | 关系类型名称 |
| is_bidirectional | BOOLEAN | 是否双向关系 |

### 4. 大纲类型配置表 (t_config_outline_type)

| 字段名 | 类型 | 说明 |
|--------|------|------|
| id | BIGSERIAL | 主键 |
| type_code | VARCHAR(50) | 类型编码 |
| type_name | VARCHAR(50) | 类型名称 |

### 5. Embedding 模型配置表 (t_config_embedding_model) ⭐ 新增

记录使用的向量模型和维度信息。

| 字段名 | 类型 | 说明 |
|--------|------|------|
| id | BIGSERIAL | 主键 |
| model_code | VARCHAR(50) | 模型编码 |
| model_name | VARCHAR(100) | 模型名称 |
| provider | VARCHAR(50) | 提供商（openai/local/ollama） |
| **dimension** | **INT** | **向量维度** |
| max_tokens | INT | 最大token数 |
| is_default | BOOLEAN | 是否默认模型 |

**默认模型配置**：

| 模型编码 | 提供商 | 维度 | 说明 |
|----------|--------|------|------|
| text-embedding-3-small | openai | 1536 | OpenAI小型，性价比高 |
| text-embedding-3-large | openai | 3072 | OpenAI大型，精度高 |
| bge-m3 | local | 1024 | 本地多语言模型（推荐） |
| bge-large-zh | local | 1024 | 本地中文模型 |

---

## 业务表设计

### 6. 用户表 (t_user)

| 字段名 | 类型 | 说明 |
|--------|------|------|
| id | BIGSERIAL | 用户ID |
| username | VARCHAR(50) | 用户名 |
| password | VARCHAR(255) | 密码（加密） |
| email | VARCHAR(100) | 邮箱 |
| nickname | VARCHAR(50) | 昵称 |
| avatar | VARCHAR(500) | 头像URL（RustFS） |
| status | SMALLINT | 状态 |
| extra | JSONB | 扩展字段 |

### 7. 通用设定表 (t_general_setting)

通用设定是用户创建的可复用设定模板，可被多个小说引用。

| 字段名 | 类型 | 说明 |
|--------|------|------|
| id | BIGSERIAL | 设定ID |
| user_id | BIGINT | 创建者ID |
| name | VARCHAR(100) | 设定名称 |
| description | TEXT | 设定描述 |
| content_summary | VARCHAR(500) | 内容摘要 |
| content_path | VARCHAR(500) | 内容文件路径（RustFS） |
| content_hash | VARCHAR(64) | 内容哈希（用于变更检测） |
| content_size | BIGINT | 内容大小（字节） |
| **vector_status** | **SMALLINT** | **向量化状态：0-未处理，1-处理中，2-已完成，3-失败** |
| **vector_chunk_count** | **INT** | **向量块数量** |
| **last_vector_time** | **TIMESTAMP** | **最后向量化时间** |
| status | SMALLINT | 状态：1-启用，0-禁用 |
| created_at | TIMESTAMP | 创建时间 |
| updated_at | TIMESTAMP | 更新时间 |

### 8. 小说表 (t_novel)

| 字段名 | 类型 | 说明 |
|--------|------|------|
| id | BIGSERIAL | 小说ID |
| user_id | BIGINT | 作者ID |
| title | VARCHAR(200) | 小说标题 |
| description | TEXT | 小说简介 |
| genre | VARCHAR(50) | 题材类型 |
| cover_image | VARCHAR(500) | 封面图（RustFS） |
| general_setting_id | BIGINT | 通用设定ID |
| word_count | BIGINT | 总字数 |
| chapter_count | INT | 章节数 |
| **vector_chunk_count** | **INT** | **向量块数量（RAG统计）** |
| **last_vector_time** | **TIMESTAMP** | **最后向量化时间** |
| status | SMALLINT | 状态 |

### 9. 小说设定表 (t_novel_setting)

小说设定是针对单个小说的专属设定，每个小说一条记录。

| 字段名 | 类型 | 说明 |
|--------|------|------|
| id | BIGSERIAL | 设定ID |
| novel_id | BIGINT | 小说ID（唯一） |
| name | VARCHAR(100) | 设定名称（如"xxx的世界观设定"） |
| description | TEXT | 设定描述 |
| content_summary | VARCHAR(500) | 内容摘要 |
| content_path | VARCHAR(500) | 内容文件路径（RustFS） |
| content_hash | VARCHAR(64) | 内容哈希（用于变更检测） |
| content_size | BIGINT | 内容大小（字节） |
| **vector_status** | **SMALLINT** | **向量化状态：0-未处理，1-处理中，2-已完成，3-失败** |
| **vector_chunk_count** | **INT** | **向量块数量** |
| **last_vector_time** | **TIMESTAMP** | **最后向量化时间** |
| created_at | TIMESTAMP | 创建时间 |
| updated_at | TIMESTAMP | 更新时间 |

### 10. 小说大纲表 (t_novel_outline)

| 字段名 | 类型 | 说明 |
|--------|------|------|
| id | BIGSERIAL | 大纲ID |
| novel_id | BIGINT | 小说ID |
| parent_id | BIGINT | 父节点ID |
| title | VARCHAR(200) | 大纲标题 |
| content_summary | VARCHAR(500) | 内容摘要 |
| content_path | VARCHAR(500) | RustFS路径 |
| outline_type | VARCHAR(50) | 大纲类型 |

### 11. 章节表 (t_chapter)

| 字段名 | 类型 | 说明 |
|--------|------|------|
| id | BIGSERIAL | 章节ID |
| novel_id | BIGINT | 小说ID |
| title | VARCHAR(200) | 章节标题 |
| content_summary | VARCHAR(500) | 内容摘要 |
| content_path | VARCHAR(500) | RustFS路径 |
| chapter_number | INT | 章节序号 |
| word_count | INT | 章节字数 |
| **vector_status** | **SMALLINT** | **向量化状态：0-未处理，1-处理中，2-已完成，3-失败** |
| **vector_chunk_count** | **INT** | **向量块数量** |
| **last_vector_time** | **TIMESTAMP** | **最后向量化时间** |
| status | SMALLINT | 章节状态 |

### 12. 人物表 (t_character)

| 字段名 | 类型 | 说明 |
|--------|------|------|
| id | BIGSERIAL | 人物ID |
| novel_id | BIGINT | 小说ID |
| name | VARCHAR(100) | 人物名称 |
| avatar | VARCHAR(500) | 头像URL |
| gender | SMALLINT | 性别 |
| age | VARCHAR(50) | 年龄 |
| identity | VARCHAR(200) | 身份/职业 |
| description_summary | VARCHAR(500) | 描述摘要 |
| description_path | VARCHAR(500) | 详细描述路径 |
| personality_path | VARCHAR(500) | 性格特征路径 |
| background_path | VARCHAR(500) | 背景故事路径 |

### 13. 人物扩展属性表 (t_character_attribute)

| 字段名 | 类型 | 说明 |
|--------|------|------|
| id | BIGSERIAL | 属性ID |
| character_id | BIGINT | 人物ID |
| attr_key | VARCHAR(100) | 属性键 |
| attr_value | TEXT | 短属性值 |
| attr_value_path | VARCHAR(500) | 长属性值路径 |

### 14. 人物关系表 (t_character_relation)

| 字段名 | 类型 | 说明 |
|--------|------|------|
| id | BIGSERIAL | 关系ID |
| character_id | BIGINT | 人物ID |
| related_character_id | BIGINT | 关联人物ID |
| relation_type | VARCHAR(50) | 关系类型 |
| description | VARCHAR(500) | 关系描述 |

---

## 向量存储表设计（RAG 核心）

### 15. 向量分块表 (t_vector_chunk)

**这是 RAG 检索的核心表**，存储所有文本的向量表示。

| 字段名 | 类型 | 说明 |
|--------|------|------|
| id | BIGSERIAL | 主键 |
| **数据隔离** | | |
| novel_id | BIGINT | 小说ID（隔离不同小说） |
| user_id | BIGINT | 用户ID |
| **来源信息** | | |
| source_type | VARCHAR(50) | 来源类型：CHAPTER/OUTLINE/CHARACTER/NOVEL_SETTING/GENERAL_SETTING |
| source_id | BIGINT | 来源ID |
| source_field | VARCHAR(50) | 来源字段（如 content/personality/background） |
| **分块信息** | | |
| chunk_index | INT | 块序号 |
| chunk_text | TEXT | 原始文本块 |
| chunk_hash | VARCHAR(64) | 文本块哈希 |
| chunk_start_pos | INT | 在原文中的起始位置 |
| chunk_end_pos | INT | 在原文中的结束位置 |
| token_count | INT | token 数量 |
| **向量信息** | | |
| embedding_model | VARCHAR(50) | 使用的 embedding 模型 |
| embedding_dimension | INT | 向量维度 |
| **embedding** | **VECTOR(1024)** | **向量表示（pgvector）** |
| **元数据** | | |
| metadata | JSONB | 额外元数据 |
| status | SMALLINT | 状态：1-有效，0-无效 |

### 索引设计

```sql
-- HNSW 索引（高性能近似搜索）
CREATE INDEX idx_vector_chunk_embedding ON t_vector_chunk
    USING hnsw (embedding vector_cosine_ops)
    WITH (m = 16, ef_construction = 64);

-- 过滤索引
CREATE INDEX idx_vector_chunk_novel_id ON t_vector_chunk(novel_id);
CREATE INDEX idx_vector_chunk_source ON t_vector_chunk(source_type, source_id);
CREATE INDEX idx_vector_chunk_novel_status ON t_vector_chunk(novel_id, status);
```

### 检索函数

#### 单小说搜索

```sql
-- 在指定小说中搜索相似内容
SELECT * FROM search_similar_chunks(
    p_novel_id := 1,
    p_query_embedding := '[0.1, 0.2, ...]'::vector,
    p_source_type := 'CHAPTER',  -- 可选，只搜索章节
    p_top_k := 10,
    p_similarity_threshold := 0.7
);
```

#### 全局搜索

```sql
-- 搜索用户所有小说中的相似内容
SELECT * FROM search_similar_chunks_global(
    p_user_id := 1,
    p_query_embedding := '[0.1, 0.2, ...]'::vector,
    p_top_k := 10
);
```

---

## RAG 数据流

### 写入流程（向量化）

```
1. 创建/更新内容（章节/设定/人物等）
   │
   ▼
2. 保存内容到 RustFS
   章节：/novel-agent/{novel_id}/chapters/{chapter_id}.txt
   小说设定：/novel-agent/{novel_id}/settings/novel_setting.txt
   通用设定：/novel-agent/users/{user_id}/settings/{setting_id}.txt
   │
   ▼
3. 更新状态为处理中
   UPDATE t_chapter SET vector_status = 1 WHERE id = ?
   UPDATE t_novel_setting SET vector_status = 1 WHERE id = ?
   UPDATE t_general_setting SET vector_status = 1 WHERE id = ?
   │
   ▼
4. 异步任务：文本分块
   • 按段落分块（推荐）
   • 或按固定长度分块（如 512 tokens）
   • 重叠窗口（如 50 tokens）
   │
   ▼
5. 调用 Embedding 模型
   • 本地模型：BGE-M3 (1024维)
   • 或云端：OpenAI text-embedding-3-small (1536维)
   │
   ▼
6. 存入向量表
   INSERT INTO t_vector_chunk (novel_id, user_id, source_type, source_id, chunk_text, embedding, ...)
   │
   ▼
7. 更新状态为已完成
   UPDATE t_chapter SET vector_status = 2, vector_chunk_count = ? WHERE id = ?
   UPDATE t_novel_setting SET vector_status = 2, vector_chunk_count = ?, last_vector_time = NOW() WHERE id = ?
   UPDATE t_general_setting SET vector_status = 2, vector_chunk_count = ?, last_vector_time = NOW() WHERE id = ?
   UPDATE t_novel SET vector_chunk_count = ?, last_vector_time = NOW() WHERE id = ?
```

### 读取流程（RAG 检索）

```
1. 用户输入查询
   "张三和李四是什么关系？" 或 "这个世界的修炼体系是怎样的？"
   │
   ▼
2. 查询向量化
   embedding = embedding_model.encode(query)
   │
   ▼
3. 向量相似度搜索
   SELECT * FROM search_similar_chunks(
       novel_id,
       embedding,
       p_source_type := 'CHARACTER',  -- 优先搜索人物相关
       p_top_k := 5
   )
   -- 或搜索设定内容
   SELECT * FROM search_similar_chunks(
       novel_id,
       embedding,
       p_source_type := 'NOVEL_SETTING',  -- 搜索小说设定
       p_top_k := 5
   )
   │
   ▼
4. 获取相关文本块
   [
     "张三和李四是师徒关系，张三是师父...",
     "李四原本是张三的弟子，后来...",
     ...
   ]
   │
   ▼
5. 构建 Prompt
   system: "你是小说助手，根据以下参考资料回答问题..."
   context: [检索到的文本块]
   user: "张三和李四是什么关系？"
   │
   ▼
6. 调用 LLM 生成回答
   "张三和李四是师徒关系。张三是李四的师父，..."
```

---

## 文本分块策略

### 分块原则

| 原则 | 说明 |
|------|------|
| **语义完整性** | 尽量在段落、句子边界分块 |
| **适当长度** | 推荐 256-512 tokens |
| **重叠窗口** | 相邻块重叠 50-100 tokens，避免信息丢失 |
| **保留上下文** | 分块时保留章节标题、人物名称等上下文信息 |

### 不同内容的分块策略

| 内容类型 | 分块策略 | 说明 |
|----------|----------|------|
| **章节正文** | 按段落分块 | 每个段落一个块，过长则按句子切分 |
| **大纲内容** | 按节点分块 | 每个大纲节点一个块 |
| **人物描述** | 按属性分块 | 性格、背景、能力各一个块 |
| **小说设定** | 按主题分块 | 世界观、力量体系、时间线等按章节分块 |
| **通用设定** | 按主题分块 | 可复用设定按主题分块 |

### 分块示例

```
原始章节文本：
"""
第一章 初入江湖

张三站在山门前，望着眼前的巍峨山脉，心中感慨万千。

十年前，他还是一个普通的农家子弟。如今，他已经成为了江湖上赫赫有名的剑客。

"师父，我回来了。"张三对着山门深深一鞠躬。

山门内传来一个苍老的声音："进来吧，我等你很久了。"
"""

分块结果：
┌────────────────────────────────────────────────────────────────┐
│ Block 0                                                        │
│ text: "张三站在山门前，望着眼前的巍峨山脉，心中感慨万千。"      │
│ start: 0, end: 25                                              │
├────────────────────────────────────────────────────────────────┤
│ Block 1                                                        │
│ text: "十年前，他还是一个普通的农家子弟。如今，他已经成为了     │
│       江湖上赫赫有名的剑客。"                                    │
│ start: 26, end: 65                                             │
├────────────────────────────────────────────────────────────────┤
│ Block 2                                                        │
│ text: ""师父，我回来了。"张三对着山门深深一鞠躬。山门内传来     │
│       一个苍老的声音："进来吧，我等你很久了。""                 │
│ start: 66, end: 110                                            │
└────────────────────────────────────────────────────────────────┘
```

---

## 性能优化

### 向量索引选择

| 索引类型 | 适用场景 | 说明 |
|----------|----------|------|
| **HNSW** | 高召回率场景 | 推荐，搜索速度快，召回率高 |
| IVFFlat | 大规模数据 | 需要先训练，适合超大数据集 |

当前使用 **HNSW** 索引：
```sql
CREATE INDEX idx_vector_chunk_embedding ON t_vector_chunk
    USING hnsw (embedding vector_cosine_ops)
    WITH (m = 16, ef_construction = 64);
```

### 查询优化

1. **先过滤再搜索**：利用 `novel_id`、`source_type` 过滤减少搜索范围
2. **批量插入**：向量化时使用批量 INSERT
3. **异步处理**：向量化任务异步执行，不阻塞用户操作
4. **缓存策略**：热点查询结果缓存到 Redis

---

## 扩展性总结

| 设计策略 | 应用位置 | 说明 |
|----------|----------|------|
| **配置表** | 状态、题材、关系类型、Embedding模型 | 新增类型只需 INSERT |
| **JSONB 扩展字段** | 所有业务表 | 存储未来新增属性 |
| **EAV 模式** | 人物扩展属性 | 动态添加任意属性 |
| **大文本外置** | RustFS 存储内容 | 数据库只存元数据和路径 |
| **向量检索** | pgvector + t_vector_chunk | 支持 RAG 语义搜索 |
| **HNSW 索引** | 向量索引 | 高性能近似搜索 |

---

## 文件位置

- **SQL脚本**：`PGSQL/init.sql`
- **设计文档**：`initSQL.md`
