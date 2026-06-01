package com.hhxs.novelagent.service.impl;

import com.hhxs.novelagent.entity.po.TUser;
import com.hhxs.novelagent.mapper.TUserMapper;
import com.hhxs.novelagent.service.ITUserService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * <p>
 * 用户表 服务实现类
 * </p>
 *
 * @author HHXS
 * @since 2026-06-01
 */
@Service
public class TUserServiceImpl extends ServiceImpl<TUserMapper, TUser> implements ITUserService {

}
