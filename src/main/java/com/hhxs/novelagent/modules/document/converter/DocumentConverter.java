package com.hhxs.novelagent.modules.document.converter;

import com.hhxs.novelagent.common.entity.enums.VectorStatus;
import com.hhxs.novelagent.common.entity.vo.VectorStatusVO;
import com.hhxs.novelagent.modules.document.entity.po.TChapter;
import com.hhxs.novelagent.modules.document.entity.po.TGeneralSetting;
import com.hhxs.novelagent.modules.document.entity.vo.DocumentVO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;
import org.mapstruct.ReportingPolicy;

/**
 * 文档模块对象映射转换器
 * <p>处理 TGeneralSetting / TChapter → DocumentVO / VectorStatusVO 的字段重命名与枚举转换</p>
 *
 * @author NovelAgent
 * @since 2026-06-05
 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface DocumentConverter {

    // ==================== TGeneralSetting → DocumentVO ====================

    /**
     * 设定实体 → 通用文档 VO
     * <p>id → docId, name → docName, docType 固定为 1（SETTING）, vectorStatus 枚举 → int</p>
     */
    @Mapping(source = "id", target = "docId")
    @Mapping(source = "name", target = "docName")
    @Mapping(target = "docType", constant = "1")
    @Mapping(source = "vectorStatus", target = "vectorStatus", qualifiedByName = "vectorStatusToInt")
    DocumentVO toDocumentVO(TGeneralSetting setting);

    // ==================== TChapter → DocumentVO ====================

    /**
     * 章节实体 → 通用文档 VO
     * <p>id → docId, title → docName, docType 固定为 0（CHAPTER）, vectorStatus 枚举 → int,
     * vectorChunkCount Integer → Long 自动转换</p>
     */
    @Mapping(source = "id", target = "docId")
    @Mapping(source = "title", target = "docName")
    @Mapping(target = "docType", constant = "0")
    @Mapping(source = "vectorStatus", target = "vectorStatus", qualifiedByName = "vectorStatusToInt")
    DocumentVO toDocumentVO(TChapter chapter);

    // ==================== TGeneralSetting → VectorStatusVO ====================

    /**
     * 设定实体 → 向量化状态 VO
     * <p>id → settingId, vectorStatus 枚举同时映射到 int 值和描述文字</p>
     */
    @Mapping(source = "id", target = "settingId")
    @Mapping(source = "vectorStatus", target = "vectorStatus", qualifiedByName = "vectorStatusToInt")
    @Mapping(source = "vectorStatus", target = "vectorStatusDesc", qualifiedByName = "vectorStatusToDesc")
    VectorStatusVO toVectorStatusVO(TGeneralSetting setting);

    // ==================== TChapter → VectorStatusVO ====================

    /**
     * 章节实体 → 向量化状态 VO
     * <p>id → settingId, vectorChunkCount Integer → Long 自动转换</p>
     */
    @Mapping(source = "id", target = "settingId")
    @Mapping(source = "vectorStatus", target = "vectorStatus", qualifiedByName = "vectorStatusToInt")
    @Mapping(source = "vectorStatus", target = "vectorStatusDesc", qualifiedByName = "vectorStatusToDesc")
    VectorStatusVO toVectorStatusVO(TChapter chapter);

    // ==================== 自定义枚举转换方法 ====================

    /**
     * VectorStatus 枚举 → int 值（null 安全，返回 0）
     */
    @Named("vectorStatusToInt")
    default Integer vectorStatusToInt(VectorStatus status) {
        return status != null ? status.getValue() : 0;
    }

    /**
     * VectorStatus 枚举 → 描述文字（null 安全，返回 null）
     */
    @Named("vectorStatusToDesc")
    default String vectorStatusToDesc(VectorStatus status) {
        return status != null ? status.getDesc() : null;
    }
}
