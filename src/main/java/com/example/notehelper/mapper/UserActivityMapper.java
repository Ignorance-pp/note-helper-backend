package com.example.notehelper.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.notehelper.entity.UserActivity;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface UserActivityMapper extends BaseMapper<UserActivity> {
}