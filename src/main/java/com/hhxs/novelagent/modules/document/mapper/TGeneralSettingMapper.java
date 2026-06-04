package com.hhxs.novelagent.modules.document.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hhxs.novelagent.modules.document.entity.po.TGeneralSetting;
import org.apache.ibatis.annotations.Mapper;

/**
 * <p>
 * 通用设定表 - 内容存储在RustFS，可被多篇小说共享 Mapper 接口
 * </p>
 *
 * @author HHXS
 * @since 2026-06-02
 */
@Mapper
public interface TGeneralSettingMapper extends BaseMapper<TGeneralSetting> {

}
