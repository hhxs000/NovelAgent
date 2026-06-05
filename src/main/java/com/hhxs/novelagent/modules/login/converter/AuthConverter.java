package com.hhxs.novelagent.modules.login.converter;

import com.hhxs.novelagent.modules.login.entity.po.TUser;
import com.hhxs.novelagent.modules.login.entity.vo.UserVO;
import org.mapstruct.Mapper;

/**
 * 登录模块对象映射转换器
 * <p>使用 MapStruct 自动生成 TUser → UserVO 的映射实现</p>
 *
 * @author NovelAgent
 * @since 2026-06-05
 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = org.mapstruct.ReportingPolicy.IGNORE)
public interface AuthConverter {

    /**
     * TUser 实体 → UserVO（不返回敏感信息）
     * <p>所有字段同名，MapStruct 自动映射</p>
     */
    UserVO toUserVO(TUser user);
}
