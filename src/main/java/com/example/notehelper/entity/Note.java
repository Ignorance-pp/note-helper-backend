package com.example.notehelper.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("note")
public class Note {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;
    private Long courseId;

    private String title = "笔记";

    private String content;
    private String originalImageUrl;
    private String thumbnailUrl;
    private String keywords;
    private Integer aiGenerated;
    private Integer status;
    private Integer viewCount;
    private String shareCode;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableField("chat_history")
    private String chatHistory;

    // 非数据库字段，用于显示课程名称
    @TableField(exist = false)
    private String courseName;

    // ✅ 非数据库字段，用于显示作者名称
    @TableField(exist = false)
    private String author;
}