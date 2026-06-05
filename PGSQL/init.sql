-- ============================================
-- NovelAgent 数据库初始化脚本
-- 数据库类型: PostgreSQL + pgvector
-- 创建时间: 2026-05-30
-- 更新时间: 2026-06-05
-- 版本: 6.0 (新增 RAG 对话会话/消息/关联表)
-- 说明: 不使用外键，数据库操作由 MyBatis Plus 负责
-- ============================================

-- 启用 pgvector 扩展（向量数据库支持）
CREATE EXTENSION IF NOT EXISTS vector;

-- ============================================
-- 删除已存在的表（按依赖关系倒序删除）
-- ============================================

-- RAG 对话映射表（依赖 t_chat_session, t_chapter, t_general_setting）
DROP TABLE IF EXISTS t_chat_session_chapter CASCADE;
DROP TABLE IF EXISTS t_chat_session_setting CASCADE;
-- RAG 对话消息表（依赖 t_chat_session）
DROP TABLE IF EXISTS t_chat_message CASCADE;
-- RAG 对话会话表
DROP TABLE IF EXISTS t_chat_session CASCADE;

-- 关联表
DROP TABLE IF EXISTS t_novel_genre CASCADE;
DROP TABLE IF EXISTS t_novel_general_setting CASCADE;

-- 向量表
DROP TABLE IF EXISTS t_vector_chunk CASCADE;

-- 业务表
DROP TABLE IF EXISTS t_character_attribute CASCADE;
DROP TABLE IF EXISTS t_character_relation CASCADE;
DROP TABLE IF EXISTS t_character CASCADE;
DROP TABLE IF EXISTS t_chapter CASCADE;
DROP TABLE IF EXISTS t_novel_outline CASCADE;
DROP TABLE IF EXISTS t_novel_setting CASCADE;
DROP TABLE IF EXISTS t_novel CASCADE;
DROP TABLE IF EXISTS t_general_setting CASCADE;
DROP TABLE IF EXISTS t_user CASCADE;
DROP TABLE IF EXISTS t_file_cleanup_queue CASCADE;

-- 配置表
DROP TABLE IF EXISTS t_config_relation_type CASCADE;
DROP TABLE IF EXISTS t_config_outline_type CASCADE;
DROP TABLE IF EXISTS t_config_genre CASCADE;
DROP TABLE IF EXISTS t_config_status CASCADE;
DROP TABLE IF EXISTS t_config_embedding_model CASCADE;

-- 删除触发器函数
DROP FUNCTION IF EXISTS update_timestamp() CASCADE;
DROP FUNCTION IF EXISTS update_title_vector() CASCADE;

-- ============================================
-- 存储架构说明
-- ============================================
-- 1. PostgreSQL + pgvector: 元数据 + 向量存储
-- 2. RustFS: 大文本内容存储
-- 3. Redis: 缓存热点数据
--
-- RAG 检索流程:
-- 1. 文本分块 → 2. 向量化(embedding) → 3. 存入 t_vector_chunk
-- 4. 用户查询 → 5. 查询向量化 → 6. 相似度搜索 → 7. 返回相关文本块
--
-- 设计约定:
-- - 不使用外键约束，引用完整性由 MyBatis Plus 应用层保证
-- - genre_hash 使用 genre_name 的 SHA-256 哈希（前16位hex），用于题材判重
-- - 小说名称支持全文搜索（tsvector + GIN 索引）
-- ============================================

-- ============================================
-- 配置表区域
-- ============================================

-- 1. 状态配置表
CREATE TABLE t_config_status (
    id BIGSERIAL PRIMARY KEY,
    entity_type VARCHAR(50) NOT NULL,             -- 实体类型（USER/NOVEL/CHAPTER等）
    status_code SMALLINT NOT NULL,                -- 状态码
    status_name VARCHAR(50) NOT NULL,             -- 状态名称
    status_desc VARCHAR(200),                     -- 状态描述
    sort_order INT DEFAULT 0,                     -- 排序
    is_active BOOLEAN DEFAULT TRUE,               -- 是否启用
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_entity_status UNIQUE (entity_type, status_code)
);

COMMENT ON TABLE t_config_status IS '状态配置表';

INSERT INTO t_config_status (entity_type, status_code, status_name, status_desc, sort_order) VALUES
('USER', 1, '正常', '用户正常状态', 1),
('USER', 0, '禁用', '用户已被禁用', 2),
('NOVEL', 1, '连载中', '小说正在连载', 1),
('NOVEL', 2, '已完结', '小说已完结', 2),
('NOVEL', 3, '暂停', '小说暂停更新', 3),
('NOVEL', 4, '审核中', '小说审核中', 4),
('CHAPTER', 1, '草稿', '章节草稿', 1),
('CHAPTER', 2, '已发布', '章节已发布', 2),
('CHAPTER', 3, '审核中', '章节审核中', 3),
('CHAPTER', 4, '已下架', '章节已下架', 4);

-- 2. 题材类型配置表
-- genre_hash 为 genre_name 的 SHA-256 哈希值（前16位hex），用于添加题材时判重
CREATE TABLE t_config_genre (
    id BIGSERIAL PRIMARY KEY,
    parent_id BIGINT,                             -- 父题材ID（逻辑引用，无外键）
    genre_hash VARCHAR(64) NOT NULL UNIQUE,       -- 题材哈希（SHA-256，用于判重）
    genre_name VARCHAR(50) NOT NULL,              -- 题材名称
    description VARCHAR(200),                     -- 题材描述
    sort_order INT DEFAULT 0,                     -- 排序
    is_active BOOLEAN DEFAULT TRUE,               -- 是否启用
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE t_config_genre IS '题材类型配置表';
COMMENT ON COLUMN t_config_genre.genre_hash IS '题材哈希值（SHA-256前16位hex），用于添加题材时判重';

-- 初始化题材数据（genre_hash 为 genre_name 的 SHA-256 前16位hex）
INSERT INTO t_config_genre (genre_hash, genre_name, description, sort_order) VALUES
('a7ffc6f8bf1ed766', '玄幻', '玄幻小说', 1),
('3f79bb7b435b0532', '武侠', '武侠小说', 2),
('e3b0c44298fc1c14', '仙侠', '仙侠小说', 3),
('9f86d081884c7d65', '都市', '都市小说', 4),
('b94d27b9934d3e08', '历史', '历史小说', 5),
('2c624232cdd22177', '科幻', '科幻小说', 6),
('81dc9bdb52d04dc2', '游戏', '游戏小说', 7),
('5f4dcc3b5aa765d6', '推理', '推理小说', 8),
('d8578edf8458ce06', '恐怖', '恐怖小说', 9),
('5d41402abc4b2a76', '奇幻', '奇幻小说', 10);

-- 3. 关系类型配置表
CREATE TABLE t_config_relation_type (
    id BIGSERIAL PRIMARY KEY,
    type_code VARCHAR(50) NOT NULL UNIQUE,        -- 关系类型编码
    type_name VARCHAR(50) NOT NULL,               -- 关系类型名称
    description VARCHAR(200),                     -- 关系描述
    is_bidirectional BOOLEAN DEFAULT TRUE,        -- 是否双向关系
    sort_order INT DEFAULT 0,                     -- 排序
    is_active BOOLEAN DEFAULT TRUE,               -- 是否启用
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE t_config_relation_type IS '关系类型配置表';

INSERT INTO t_config_relation_type (type_code, type_name, description, is_bidirectional, sort_order) VALUES
('FRIEND', '朋友', '朋友关系', TRUE, 1),
('ENEMY', '敌人', '敌对关系', TRUE, 2),
('LOVER', '恋人', '恋人关系', TRUE, 3),
('SPOUSE', '夫妻', '夫妻关系', TRUE, 4),
('MASTER', '师徒', '师徒关系', FALSE, 5),
('SIBLING', '兄弟姐妹', '兄弟姐妹关系', TRUE, 6),
('PARENT', '亲子', '父子/母女关系', FALSE, 7),
('LEADER', '上下级', '上下级关系', FALSE, 8),
('CLASSMATE', '同门', '同门关系', TRUE, 9),
('RIVAL', '对手', '竞争对手', TRUE, 10);

-- 4. 大纲类型配置表
CREATE TABLE t_config_outline_type (
    id BIGSERIAL PRIMARY KEY,
    type_code VARCHAR(50) NOT NULL UNIQUE,        -- 大纲类型编码
    type_name VARCHAR(50) NOT NULL,               -- 大纲类型名称
    description VARCHAR(200),                     -- 类型描述
    parent_type_code VARCHAR(50),                 -- 父类型编码（逻辑引用）
    sort_order INT DEFAULT 0,                     -- 排序
    is_active BOOLEAN DEFAULT TRUE,               -- 是否启用
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE t_config_outline_type IS '大纲类型配置表';

INSERT INTO t_config_outline_type (type_code, type_name, description, sort_order) VALUES
('GENERAL', '总纲', '小说整体大纲', 1),
('VOLUME', '卷纲', '分卷大纲', 2),
('CHAPTER', '章纲', '章节大纲', 3),
('PLOT', '情节线', '情节线索', 4),
('CHARACTER_LINE', '人物线', '人物发展线', 5);

-- 5. Embedding 模型配置表
-- 记录使用的向量模型和维度信息
CREATE TABLE t_config_embedding_model (
    id BIGSERIAL PRIMARY KEY,
    model_code VARCHAR(50) NOT NULL UNIQUE,       -- 模型编码
    model_name VARCHAR(100) NOT NULL,             -- 模型名称
    provider VARCHAR(50) NOT NULL,                -- 提供商（openai/local/ollama等）
    dimension INT NOT NULL,                       -- 向量维度
    max_tokens INT,                               -- 最大token数
    description VARCHAR(200),                     -- 模型描述
    is_default BOOLEAN DEFAULT FALSE,             -- 是否默认模型
    is_active BOOLEAN DEFAULT TRUE,               -- 是否启用
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE t_config_embedding_model IS 'Embedding模型配置表';
COMMENT ON COLUMN t_config_embedding_model.dimension IS '向量维度（如1536, 768, 384）';

INSERT INTO t_config_embedding_model (model_code, model_name, provider, dimension, max_tokens, description, is_default) VALUES
('text-embedding-3-small', 'OpenAI Embedding Small', 'openai', 1536, 8191, 'OpenAI小型嵌入模型，性价比高', FALSE),
('text-embedding-3-large', 'OpenAI Embedding Large', 'openai', 3072, 8191, 'OpenAI大型嵌入模型，精度更高', FALSE),
('bge-m3', 'BGE-M3', 'local', 1024, 8192, '本地部署的BGE-M3多语言模型', TRUE),
('bge-large-zh', 'BGE-Large-ZH', 'local', 1024, 512, '本地部署的中文向量模型', FALSE);

-- ============================================
-- 业务表区域
-- ============================================

-- 6. 用户表
CREATE TABLE t_user (
    id BIGSERIAL PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,         -- 用户名（唯一）
    password VARCHAR(255) NOT NULL,               -- 密码（加密存储）
    email VARCHAR(100) UNIQUE,                    -- 邮箱（唯一）
    nickname VARCHAR(50),                         -- 昵称
    avatar VARCHAR(500),                          -- 头像路径
    status SMALLINT DEFAULT 1,                    -- 状态（逻辑引用 t_config_status）
    extra JSONB DEFAULT '{}',                     -- 扩展字段
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE t_user IS '用户表';

-- 7. 通用设定表
-- 通用设定可被多篇小说共享，通过关联表 t_novel_general_setting 建立多对多关系
CREATE TABLE t_general_setting (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL,                      -- 创建者ID（逻辑引用 t_user.id）
    name VARCHAR(100) NOT NULL,                   -- 设定名称
    description TEXT,                             -- 设定描述
    content_summary VARCHAR(500),                 -- 内容摘要
    content_path VARCHAR(500),                    -- 内容文件路径（RustFS）
    content_hash VARCHAR(64),                     -- 内容哈希（用于去重和变更检测）
    content_size BIGINT DEFAULT 0,                -- 内容大小（字节）
    -- RAG 向量化相关
    vector_status SMALLINT DEFAULT 0,             -- 向量化状态：0-未处理，1-处理中，2-已完成，3-失败
    vector_chunk_count INT DEFAULT 0,             -- 向量块数量
    last_vector_time TIMESTAMP,                   -- 最后向量化时间
    status SMALLINT DEFAULT 1,                    -- 状态：1-启用，0-禁用
    extra JSONB DEFAULT '{}',                     -- 扩展字段
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE t_general_setting IS '通用设定表 - 内容存储在RustFS，可被多篇小说共享';
COMMENT ON COLUMN t_general_setting.vector_status IS '向量化状态：0-未处理，1-处理中，2-已完成，3-失败';
COMMENT ON COLUMN t_general_setting.vector_chunk_count IS '向量块数量';

-- 8. 小说表
-- 题材通过关联表 t_novel_genre 管理（多对多）
-- 通用设定通过关联表 t_novel_general_setting 管理（多对多）
CREATE TABLE t_novel (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL,                      -- 作者ID（逻辑引用 t_user.id）
    title VARCHAR(200) NOT NULL,                  -- 小说标题
    title_vector tsvector,                        -- 标题全文搜索向量（自动维护）
    description TEXT,                             -- 小说简介
    cover_image VARCHAR(500),                     -- 封面图片路径
    word_count BIGINT DEFAULT 0,                  -- 总字数
    chapter_count INT DEFAULT 0,                  -- 章节数量
    -- RAG 相关统计
    vector_chunk_count INT DEFAULT 0,             -- 向量块数量
    last_vector_time TIMESTAMP,                   -- 最后一次向量化时间
    status SMALLINT DEFAULT 1,                    -- 状态（逻辑引用 t_config_status）
    extra JSONB DEFAULT '{}',                     -- 扩展字段
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE t_novel IS '小说表';
COMMENT ON COLUMN t_novel.title_vector IS '标题全文搜索向量（由触发器自动维护）';
COMMENT ON COLUMN t_novel.vector_chunk_count IS '向量块数量（RAG统计）';

-- 9. 小说设定表
-- 每个小说一条设定记录，包含世界观、力量体系、时间线等内容
-- 内容统一存储在 RustFS，数据库只保存元数据和路径
CREATE TABLE t_novel_setting (
    id BIGSERIAL PRIMARY KEY,
    novel_id BIGINT NOT NULL UNIQUE,              -- 所属小说ID（唯一，一对一关系）
    name VARCHAR(100) NOT NULL,                   -- 设定名称（如"xxx的世界观设定"）
    description TEXT,                             -- 设定描述
    content_summary VARCHAR(500),                 -- 内容摘要
    content_path VARCHAR(500),                    -- 内容文件路径（RustFS）
    content_hash VARCHAR(64),                     -- 内容哈希（用于变更检测）
    content_size BIGINT DEFAULT 0,                -- 内容大小（字节）
    -- RAG 向量化相关
    vector_status SMALLINT DEFAULT 0,             -- 向量化状态：0-未处理，1-处理中，2-已完成，3-失败
    vector_chunk_count INT DEFAULT 0,             -- 向量块数量
    last_vector_time TIMESTAMP,                   -- 最后向量化时间
    extra JSONB DEFAULT '{}',                     -- 扩展字段
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE t_novel_setting IS '小说设定表 - 每个小说一条设定记录';
COMMENT ON COLUMN t_novel_setting.vector_status IS '向量化状态：0-未处理，1-处理中，2-已完成，3-失败';
COMMENT ON COLUMN t_novel_setting.vector_chunk_count IS '向量块数量';

-- 10. 小说大纲表
CREATE TABLE t_novel_outline (
    id BIGSERIAL PRIMARY KEY,
    novel_id BIGINT NOT NULL,                     -- 所属小说ID（逻辑引用 t_novel.id）
    parent_id BIGINT,                             -- 父大纲ID（逻辑引用 t_novel_outline.id）
    title VARCHAR(200) NOT NULL,                  -- 大纲标题
    content_summary VARCHAR(500),                 -- 内容摘要
    content_path VARCHAR(500),                    -- 内容文件路径（RustFS）
    content_hash VARCHAR(64),                     -- 内容哈希
    content_size BIGINT DEFAULT 0,                -- 内容大小（字节）
    word_count INT DEFAULT 0,                     -- 字数
    outline_type VARCHAR(50) DEFAULT 'GENERAL',   -- 大纲类型（逻辑引用 t_config_outline_type.type_code）
    sort_order INT DEFAULT 0,                     -- 排序
    extra JSONB DEFAULT '{}',                     -- 扩展字段
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE t_novel_outline IS '小说大纲表';

-- 11. 章节表
CREATE TABLE t_chapter (
    id BIGSERIAL PRIMARY KEY,
    novel_id BIGINT NOT NULL,                     -- 所属小说ID（逻辑引用 t_novel.id）
    title VARCHAR(200) NOT NULL,                  -- 章节标题
    content_summary VARCHAR(500),                 -- 内容摘要
    content_path VARCHAR(500),                    -- 内容文件路径（RustFS）
    content_hash VARCHAR(64),                     -- 内容哈希
    content_size BIGINT DEFAULT 0,                -- 内容大小（字节）
    chapter_number INT NOT NULL,                  -- 章节序号
    word_count INT DEFAULT 0,                     -- 字数
    -- RAG 相关
    vector_status SMALLINT DEFAULT 0,             -- 向量化状态：0-未处理，1-处理中，2-已完成，3-失败
    vector_chunk_count INT DEFAULT 0,             -- 向量块数量
    last_vector_time TIMESTAMP,                   -- 最后向量化时间
    status SMALLINT DEFAULT 1,                    -- 状态（逻辑引用 t_config_status）
    extra JSONB DEFAULT '{}',                     -- 扩展字段
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_novel_chapter_number UNIQUE (novel_id, chapter_number)
);

COMMENT ON TABLE t_chapter IS '章节表';
COMMENT ON COLUMN t_chapter.vector_status IS '向量化状态：0-未处理，1-处理中，2-已完成，3-失败';
COMMENT ON COLUMN t_chapter.vector_chunk_count IS '向量块数量';

-- 12. 人物表
CREATE TABLE t_character (
    id BIGSERIAL PRIMARY KEY,
    novel_id BIGINT NOT NULL,                     -- 所属小说ID（逻辑引用 t_novel.id）
    name VARCHAR(100) NOT NULL,                   -- 人物名称
    avatar VARCHAR(500),                          -- 头像路径
    gender SMALLINT DEFAULT 0,                    -- 性别：0-未知，1-男，2-女
    age VARCHAR(50),                              -- 年龄（支持"约20岁"等描述）
    identity VARCHAR(200),                        -- 身份
    description_summary VARCHAR(500),             -- 描述摘要
    description_path VARCHAR(500),                -- 外貌描述文件路径（RustFS）
    personality_path VARCHAR(500),                -- 性格描述文件路径（RustFS）
    background_path VARCHAR(500),                 -- 背景故事文件路径（RustFS）
    content_hash VARCHAR(64),                     -- 内容哈希
    content_size BIGINT DEFAULT 0,                -- 内容大小（字节）
    extra JSONB DEFAULT '{}',                     -- 扩展字段
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE t_character IS '人物表';

-- 13. 人物扩展属性表
CREATE TABLE t_character_attribute (
    id BIGSERIAL PRIMARY KEY,
    character_id BIGINT NOT NULL,                 -- 所属人物ID（逻辑引用 t_character.id）
    attr_key VARCHAR(100) NOT NULL,               -- 属性键
    attr_value TEXT,                              -- 属性值（短文本直接存储）
    attr_value_path VARCHAR(500),                 -- 属性值文件路径（长文本存储在RustFS）
    attr_type VARCHAR(20) DEFAULT 'TEXT',         -- 属性类型：TEXT/NUMBER/BOOLEAN/JSON
    description VARCHAR(200),                     -- 属性描述
    sort_order INT DEFAULT 0,                     -- 排序
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_character_attr UNIQUE (character_id, attr_key)
);

COMMENT ON TABLE t_character_attribute IS '人物扩展属性表';

-- 14. 人物关系表
CREATE TABLE t_character_relation (
    id BIGSERIAL PRIMARY KEY,
    character_id BIGINT NOT NULL,                 -- 人物ID（逻辑引用 t_character.id）
    related_character_id BIGINT NOT NULL,         -- 关联人物ID（逻辑引用 t_character.id）
    relation_type VARCHAR(50) NOT NULL,           -- 关系类型（逻辑引用 t_config_relation_type.type_code）
    description VARCHAR(500),                     -- 关系描述
    extra JSONB DEFAULT '{}',                     -- 扩展字段
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_character_relation UNIQUE (character_id, related_character_id, relation_type)
);

COMMENT ON TABLE t_character_relation IS '人物关系表';

-- ============================================
-- 关联表区域（多对多关系）
-- ============================================

-- 15. 小说-题材关联表（多对多）
-- 一篇小说可以有多个题材，一个题材可以对应多篇小说
-- is_primary 标记主题材（用于默认展示）
CREATE TABLE t_novel_genre (
    id BIGSERIAL PRIMARY KEY,
    novel_id BIGINT NOT NULL,                     -- 小说ID（逻辑引用 t_novel.id）
    genre_id BIGINT NOT NULL,                     -- 题材ID（逻辑引用 t_config_genre.id）
    is_primary BOOLEAN DEFAULT FALSE,             -- 是否主题材
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_novel_genre UNIQUE (novel_id, genre_id)
);

COMMENT ON TABLE t_novel_genre IS '小说-题材关联表（多对多）';
COMMENT ON COLUMN t_novel_genre.is_primary IS '是否主题材，每篇小说建议只有一个主题材';

-- 16. 小说-通用设定关联表（多对多）
-- 一篇小说可以使用多个通用设定，一个通用设定可以被多篇小说共享
CREATE TABLE t_novel_general_setting (
    id BIGSERIAL PRIMARY KEY,
    novel_id BIGINT NOT NULL,                     -- 小说ID（逻辑引用 t_novel.id）
    general_setting_id BIGINT NOT NULL,           -- 通用设定ID（逻辑引用 t_general_setting.id）
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_novel_general_setting UNIQUE (novel_id, general_setting_id)
);

COMMENT ON TABLE t_novel_general_setting IS '小说-通用设定关联表（多对多）';

-- ============================================
-- 向量存储表（RAG 核心）
-- ============================================

-- 17. 向量分块表
-- 用于存储文本的向量表示，支持 RAG 检索
CREATE TABLE t_vector_chunk (
    id BIGSERIAL PRIMARY KEY,

    -- 所属信息
    novel_id BIGINT NOT NULL,                     -- 小说ID（逻辑引用 t_novel.id，用于隔离不同小说的数据）
    user_id BIGINT NOT NULL,                      -- 用户ID（逻辑引用 t_user.id）

    -- 来源信息
    source_type VARCHAR(50) NOT NULL,             -- 来源类型：CHAPTER/OUTLINE/CHARACTER/NOVEL_SETTING/GENERAL_SETTING
    source_id BIGINT NOT NULL,                    -- 来源ID（章节ID、大纲ID等）
    source_field VARCHAR(50),                     -- 来源字段（content/description/personality等）

    -- 分块信息
    chunk_index INT NOT NULL,                     -- 块序号（同一来源的第几块）
    chunk_text TEXT NOT NULL,                     -- 原始文本块
    chunk_hash VARCHAR(64) NOT NULL,              -- 文本块哈希（用于去重）
    chunk_start_pos INT,                          -- 在原文中的起始位置
    chunk_end_pos INT,                            -- 在原文中的结束位置
    token_count INT,                              -- token 数量

    -- 向量信息
    embedding_model VARCHAR(50) NOT NULL,         -- 使用的 embedding 模型
    embedding_dimension INT NOT NULL,             -- 向量维度
    embedding VECTOR(1024) NOT NULL,              -- 向量（使用 pgvector）

    -- 元数据（用于过滤和排序）
    metadata JSONB DEFAULT '{}',                  -- 额外元数据

    -- 状态
    status SMALLINT DEFAULT 1,                    -- 1-有效，0-无效
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,

    -- 唯一约束（同一来源的同一文本块在同一模型下只存一份）
    CONSTRAINT uk_source_chunk UNIQUE (source_type, source_id, source_field, chunk_index, embedding_model)
);

COMMENT ON TABLE t_vector_chunk IS '向量分块表 - RAG 检索核心';
COMMENT ON COLUMN t_vector_chunk.source_type IS '来源类型：CHAPTER-章节, OUTLINE-大纲, CHARACTER-人物, NOVEL_SETTING-小说设定, GENERAL_SETTING-通用设定';
COMMENT ON COLUMN t_vector_chunk.source_id IS '来源ID';
COMMENT ON COLUMN t_vector_chunk.source_field IS '来源字段';
COMMENT ON COLUMN t_vector_chunk.chunk_index IS '块序号';
COMMENT ON COLUMN t_vector_chunk.chunk_text IS '原始文本块';
COMMENT ON COLUMN t_vector_chunk.embedding IS '向量表示';
COMMENT ON COLUMN t_vector_chunk.metadata IS '元数据（JSON格式）';

-- 18. 文件清理队列
CREATE TABLE t_file_cleanup_queue (
    id BIGSERIAL PRIMARY KEY,
    file_path VARCHAR(500) NOT NULL,              -- 待清理文件路径
    entity_type VARCHAR(50) NOT NULL,             -- 关联实体类型
    entity_id BIGINT NOT NULL,                    -- 关联实体ID
    status SMALLINT DEFAULT 0,                    -- 状态：0-待处理，1-处理中，2-已完成，3-失败
    retry_count INT DEFAULT 0,                    -- 重试次数
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE t_file_cleanup_queue IS '文件清理队列';

-- ============================================
-- RAG 对话功能表（v6 新增）
-- ============================================

-- 18. 对话会话表
CREATE TABLE t_chat_session (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL,                      -- 用户ID（逻辑引用 t_user.id）
    novel_id BIGINT,                              -- 关联小说ID（逻辑引用 t_novel.id），限定知识库范围
    title VARCHAR(200) NOT NULL,                  -- 会话标题（默认取首个用户问题前20字）
    status SMALLINT DEFAULT 0,                    -- 0-正常，1-已删除
    message_count INT DEFAULT 0,                  -- 消息总数
    create_time TIMESTAMP NOT NULL,
    update_time TIMESTAMP NOT NULL
);

COMMENT ON TABLE t_chat_session IS 'RAG 对话会话表';
COMMENT ON COLUMN t_chat_session.novel_id IS '关联小说ID，限定知识库范围';
COMMENT ON COLUMN t_chat_session.status IS '会话状态：0-正常，1-已删除';

-- 会话表索引
CREATE INDEX idx_t_chat_session_user_id ON t_chat_session(user_id);
CREATE INDEX idx_t_chat_session_novel_id ON t_chat_session(novel_id);
CREATE INDEX idx_t_chat_session_status ON t_chat_session(status);

-- 会话表 update_time 自动更新触发器
CREATE TRIGGER trig_t_chat_session_update
BEFORE UPDATE ON t_chat_session
FOR EACH ROW EXECUTE FUNCTION update_timestamp();

-- 19. 对话消息表
CREATE TABLE t_chat_message (
    id BIGSERIAL PRIMARY KEY,
    session_id BIGINT NOT NULL,                   -- 所属会话ID
    role VARCHAR(20) NOT NULL,                    -- user / assistant
    content TEXT,                                 -- 消息内容（占位时为 null）
    rewritten_query TEXT,                         -- 改写后的问题（仅 user 消息）
    query_length VARCHAR(10),                     -- SHORT / MEDIUM / LONG（仅 user 消息）
    sources JSONB,                                -- 引用来源JSON数组（仅 assistant 消息）
    retrieval_stage SMALLINT,                     -- 检索阶段：1-首轮成功，2-扩召回成功
    token_count INT,                              -- Token 消耗（仅 assistant 消息）
    status SMALLINT DEFAULT 0,                    -- 0-占位，1-生成中，2-已完成，3-失败
    error_message TEXT,                           -- 失败原因
    create_time TIMESTAMP NOT NULL,
    -- 外键：删除会话时级联删除所有消息
    CONSTRAINT fk_chat_message_session FOREIGN KEY (session_id)
        REFERENCES t_chat_session(id) ON DELETE CASCADE
);

COMMENT ON TABLE t_chat_message IS 'RAG 对话消息表';
COMMENT ON COLUMN t_chat_message.sources IS '引用来源JSON数组：[{docId, docName, docType, chunkId, chunkText, score}]';
COMMENT ON COLUMN t_chat_message.retrieval_stage IS '检索阶段：1-首轮成功，2-扩召回成功';
COMMENT ON COLUMN t_chat_message.status IS '消息状态：0-占位，1-生成中，2-已完成，3-失败';

-- 消息表索引
CREATE INDEX idx_t_chat_message_session_id ON t_chat_message(session_id);
CREATE INDEX idx_t_chat_message_role ON t_chat_message(role);
CREATE INDEX idx_t_chat_message_status ON t_chat_message(status);
CREATE INDEX idx_t_chat_message_sources ON t_chat_message USING GIN(sources);

-- 消息删除时自动减少会话的 message_count
CREATE OR REPLACE FUNCTION sub_msg_count() RETURNS TRIGGER AS $$
BEGIN
    UPDATE t_chat_session SET message_count = message_count - 1, update_time = now()
    WHERE id = OLD.session_id;
    RETURN OLD;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trig_msg_del
AFTER DELETE ON t_chat_message
FOR EACH ROW EXECUTE FUNCTION sub_msg_count();

-- 20. 会话-章节关联表（多对多）
CREATE TABLE t_chat_session_chapter (
    id BIGSERIAL PRIMARY KEY,
    session_id BIGINT NOT NULL,                   -- 会话ID
    chapter_id BIGINT NOT NULL,                   -- 章节ID
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    -- 外键：两侧删除均自动清除映射行；会话不会被章节删除级联删除
    CONSTRAINT fk_csc_session FOREIGN KEY (session_id)
        REFERENCES t_chat_session(id) ON DELETE CASCADE,
    CONSTRAINT fk_csc_chapter FOREIGN KEY (chapter_id)
        REFERENCES t_chapter(id) ON DELETE CASCADE,
    -- 唯一约束：同一会话-章节对只记录一次
    CONSTRAINT uk_session_chapter UNIQUE (session_id, chapter_id)
);

COMMENT ON TABLE t_chat_session_chapter IS '会话-章节关联表（多对多）';
COMMENT ON COLUMN t_chat_session_chapter.session_id IS '会话ID，删除会话时级联删除映射行';
COMMENT ON COLUMN t_chat_session_chapter.chapter_id IS '章节ID，删除章节时级联删除映射行，不删除会话';

CREATE INDEX idx_csc_session_id ON t_chat_session_chapter(session_id);
CREATE INDEX idx_csc_chapter_id ON t_chat_session_chapter(chapter_id);

-- 21. 会话-设定关联表（多对多）
CREATE TABLE t_chat_session_setting (
    id BIGSERIAL PRIMARY KEY,
    session_id BIGINT NOT NULL,                   -- 会话ID
    setting_id BIGINT NOT NULL,                   -- 设定ID（指向 t_general_setting）
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    -- 外键：两侧删除均自动清除映射行；会话不会被设定删除级联删除
    CONSTRAINT fk_css_session FOREIGN KEY (session_id)
        REFERENCES t_chat_session(id) ON DELETE CASCADE,
    CONSTRAINT fk_css_setting FOREIGN KEY (setting_id)
        REFERENCES t_general_setting(id) ON DELETE CASCADE,
    -- 唯一约束：同一会话-设定对只记录一次
    CONSTRAINT uk_session_setting UNIQUE (session_id, setting_id)
);

COMMENT ON TABLE t_chat_session_setting IS '会话-设定关联表（多对多）';
COMMENT ON COLUMN t_chat_session_setting.setting_id IS '设定ID（指向 t_general_setting），删除设定时级联删除映射行，不删除会话';

CREATE INDEX idx_css_session_id ON t_chat_session_setting(session_id);
CREATE INDEX idx_css_setting_id ON t_chat_session_setting(setting_id);

-- ============================================
-- 索引区域
-- ============================================

-- 向量索引（HNSW 算法，高性能近似搜索）
CREATE INDEX idx_vector_chunk_embedding ON t_vector_chunk
    USING hnsw (embedding vector_cosine_ops)
    WITH (m = 16, ef_construction = 64);

-- 向量表过滤索引
CREATE INDEX idx_vector_chunk_novel_id ON t_vector_chunk(novel_id);
CREATE INDEX idx_vector_chunk_user_id ON t_vector_chunk(user_id);
CREATE INDEX idx_vector_chunk_source ON t_vector_chunk(source_type, source_id);
CREATE INDEX idx_vector_chunk_status ON t_vector_chunk(status);
CREATE INDEX idx_vector_chunk_hash ON t_vector_chunk(chunk_hash);
CREATE INDEX idx_vector_chunk_novel_status ON t_vector_chunk(novel_id, status);

-- 配置表索引
CREATE INDEX idx_config_status_entity ON t_config_status(entity_type);
CREATE INDEX idx_config_genre_parent ON t_config_genre(parent_id);
CREATE INDEX idx_config_genre_hash ON t_config_genre(genre_hash);
CREATE INDEX idx_config_relation_type_code ON t_config_relation_type(type_code);
CREATE INDEX idx_config_outline_type_code ON t_config_outline_type(type_code);

-- 用户表索引
CREATE INDEX idx_user_username ON t_user(username);
CREATE INDEX idx_user_email ON t_user(email);

-- 小说表索引
CREATE INDEX idx_novel_user_id ON t_novel(user_id);
CREATE INDEX idx_novel_status ON t_novel(status);
-- 全文搜索索引（GIN），用于小说名称搜索
CREATE INDEX idx_novel_title_vector ON t_novel USING GIN(title_vector);

-- 小说-题材关联表索引
CREATE INDEX idx_novel_genre_novel_id ON t_novel_genre(novel_id);
CREATE INDEX idx_novel_genre_genre_id ON t_novel_genre(genre_id);

-- 小说-通用设定关联表索引
CREATE INDEX idx_novel_general_setting_novel_id ON t_novel_general_setting(novel_id);
CREATE INDEX idx_novel_general_setting_setting_id ON t_novel_general_setting(general_setting_id);

-- 大纲表索引
CREATE INDEX idx_outline_novel_id ON t_novel_outline(novel_id);
CREATE INDEX idx_outline_parent_id ON t_novel_outline(parent_id);

-- 小说设定表索引
CREATE INDEX idx_novel_setting_novel_id ON t_novel_setting(novel_id);
CREATE INDEX idx_novel_setting_vector_status ON t_novel_setting(vector_status);

-- 通用设定表索引
CREATE INDEX idx_general_setting_user_id ON t_general_setting(user_id);
CREATE INDEX idx_general_setting_vector_status ON t_general_setting(vector_status);
CREATE INDEX idx_general_setting_status ON t_general_setting(status);

-- 章节表索引
CREATE INDEX idx_chapter_novel_id ON t_chapter(novel_id);
CREATE INDEX idx_chapter_status ON t_chapter(status);
CREATE INDEX idx_chapter_vector_status ON t_chapter(vector_status);

-- 人物表索引
CREATE INDEX idx_character_novel_id ON t_character(novel_id);

-- 人物属性表索引
CREATE INDEX idx_attribute_character_id ON t_character_attribute(character_id);

-- 人物关系表索引
CREATE INDEX idx_relation_character_id ON t_character_relation(character_id);
CREATE INDEX idx_relation_related_character_id ON t_character_relation(related_character_id);

-- 文件清理队列索引
CREATE INDEX idx_cleanup_status ON t_file_cleanup_queue(status);

-- ============================================
-- 触发器区域
-- ============================================

-- 通用更新时间触发器函数
CREATE OR REPLACE FUNCTION update_timestamp()
RETURNS TRIGGER AS $$
BEGIN
    NEW.update_time = CURRENT_TIMESTAMP;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- 小说标题全文搜索向量自动更新触发器函数
CREATE OR REPLACE FUNCTION update_title_vector()
RETURNS TRIGGER AS $$
BEGIN
    NEW.title_vector = to_tsvector('simple', NEW.title);
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- 为各业务表绑定更新时间触发器
CREATE TRIGGER trigger_user_update_time BEFORE UPDATE ON t_user FOR EACH ROW EXECUTE FUNCTION update_timestamp();
CREATE TRIGGER trigger_general_setting_update_time BEFORE UPDATE ON t_general_setting FOR EACH ROW EXECUTE FUNCTION update_timestamp();
CREATE TRIGGER trigger_novel_update_time BEFORE UPDATE ON t_novel FOR EACH ROW EXECUTE FUNCTION update_timestamp();
CREATE TRIGGER trigger_novel_setting_update_time BEFORE UPDATE ON t_novel_setting FOR EACH ROW EXECUTE FUNCTION update_timestamp();
CREATE TRIGGER trigger_outline_update_time BEFORE UPDATE ON t_novel_outline FOR EACH ROW EXECUTE FUNCTION update_timestamp();
CREATE TRIGGER trigger_chapter_update_time BEFORE UPDATE ON t_chapter FOR EACH ROW EXECUTE FUNCTION update_timestamp();
CREATE TRIGGER trigger_character_update_time BEFORE UPDATE ON t_character FOR EACH ROW EXECUTE FUNCTION update_timestamp();
CREATE TRIGGER trigger_attribute_update_time BEFORE UPDATE ON t_character_attribute FOR EACH ROW EXECUTE FUNCTION update_timestamp();
CREATE TRIGGER trigger_relation_update_time BEFORE UPDATE ON t_character_relation FOR EACH ROW EXECUTE FUNCTION update_timestamp();
CREATE TRIGGER trigger_vector_chunk_update_time BEFORE UPDATE ON t_vector_chunk FOR EACH ROW EXECUTE FUNCTION update_timestamp();
CREATE TRIGGER trigger_cleanup_update_time BEFORE UPDATE ON t_file_cleanup_queue FOR EACH ROW EXECUTE FUNCTION update_timestamp();

-- 小说标题全文搜索向量触发器（INSERT 和 UPDATE 时自动维护）
CREATE TRIGGER trigger_novel_title_vector_insert BEFORE INSERT ON t_novel FOR EACH ROW EXECUTE FUNCTION update_title_vector();
CREATE TRIGGER trigger_novel_title_vector_update BEFORE UPDATE OF title ON t_novel FOR EACH ROW EXECUTE FUNCTION update_title_vector();

-- ============================================
-- RAG 检索函数
-- ============================================

-- 相似度搜索函数（单小说内搜索，带过滤）
CREATE OR REPLACE FUNCTION search_similar_chunks(
    p_novel_id BIGINT,
    p_query_embedding VECTOR(1024),
    p_source_type VARCHAR(50) DEFAULT NULL,
    p_top_k INT DEFAULT 10,
    p_similarity_threshold FLOAT DEFAULT 0.7
)
RETURNS TABLE (
    chunk_id BIGINT,
    source_type VARCHAR(50),
    source_id BIGINT,
    source_field VARCHAR(50),
    chunk_text TEXT,
    similarity FLOAT,
    metadata JSONB
) AS $$
BEGIN
    RETURN QUERY
    SELECT
        vc.id,
        vc.source_type,
        vc.source_id,
        vc.source_field,
        vc.chunk_text,
        1 - (vc.embedding <=> p_query_embedding) AS similarity,  -- 余弦相似度
        vc.metadata
    FROM t_vector_chunk vc
    WHERE vc.novel_id = p_novel_id
      AND vc.status = 1
      AND (p_source_type IS NULL OR vc.source_type = p_source_type)
      AND 1 - (vc.embedding <=> p_query_embedding) >= p_similarity_threshold
    ORDER BY vc.embedding <=> p_query_embedding  -- 按距离排序（越小越相似）
    LIMIT p_top_k;
END;
$$ LANGUAGE plpgsql;

COMMENT ON FUNCTION search_similar_chunks IS 'RAG 相似度搜索函数（单小说内）';

-- 多小说搜索函数（用户全局搜索）
CREATE OR REPLACE FUNCTION search_similar_chunks_global(
    p_user_id BIGINT,
    p_query_embedding VECTOR(1024),
    p_source_type VARCHAR(50) DEFAULT NULL,
    p_top_k INT DEFAULT 10,
    p_similarity_threshold FLOAT DEFAULT 0.7
)
RETURNS TABLE (
    chunk_id BIGINT,
    novel_id BIGINT,
    source_type VARCHAR(50),
    source_id BIGINT,
    chunk_text TEXT,
    similarity FLOAT,
    metadata JSONB
) AS $$
BEGIN
    RETURN QUERY
    SELECT
        vc.id,
        vc.novel_id,
        vc.source_type,
        vc.source_id,
        vc.chunk_text,
        1 - (vc.embedding <=> p_query_embedding) AS similarity,
        vc.metadata
    FROM t_vector_chunk vc
    WHERE vc.user_id = p_user_id
      AND vc.status = 1
      AND (p_source_type IS NULL OR vc.source_type = p_source_type)
      AND 1 - (vc.embedding <=> p_query_embedding) >= p_similarity_threshold
    ORDER BY vc.embedding <=> p_query_embedding
    LIMIT p_top_k;
END;
$$ LANGUAGE plpgsql;

COMMENT ON FUNCTION search_similar_chunks_global IS '全局 RAG 相似度搜索函数（用户所有小说）';
