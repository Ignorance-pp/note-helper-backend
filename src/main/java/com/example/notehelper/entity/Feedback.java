package com.example.notehelper.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("feedback")
public class Feedback {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String content;
    private String contact;
    private Integer status;  // 0-待处理 1-已处理 2-已忽略
    private String reply;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    // 非数据库字段（用于显示用户名）
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private String username;
}