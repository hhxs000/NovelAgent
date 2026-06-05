package com.hhxs.novelagent.mapper;

import com.hhxs.novelagent.common.entity.po.TNovelGeneralSetting;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * <p>
 * 小说-通用设定关联表（多对多） Mapper 接口
 * </p>
 *
 * @author HHXS
 * @since 2026-06-05
 */
@Mapper
public interface TNovelGeneralSettingMapper extends BaseMapper<TNovelGeneralSetting> {

}
