package com.tracePilot.javaService.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tracePilot.javaService.entity.AuthUser;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface AuthUserMapper extends BaseMapper<AuthUser> {
}
