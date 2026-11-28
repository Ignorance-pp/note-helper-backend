package com.example.notehelper.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("user_activity")
public class UserActivity {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String activityType;
    private LocalDateTime createTime;
}