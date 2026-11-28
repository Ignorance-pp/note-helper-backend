package com.example.notehelper.controller;

import com.example.notehelper.entity.Note;
import com.example.notehelper.mapper.NoteMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/export")
public class ExportController {

    @Autowired
    private NoteMapper noteMapper;

    // 导出 Markdown 文件
    @GetMapping("/markdown/{id}")
    public ResponseEntity<byte[]> exportMarkdown(@PathVariable Long id) {
        Note note = noteMapper.selectById(id);
        if (note == null) return ResponseEntity.notFound().build();

        String rawContent = note.getContent();

        // ✅ 1. 清洗：去除多余的提示词、图片引用说明
        rawContent = rawContent.replaceAll("--- 第 \\d+ 张图片 ---\\n?", "");
        rawContent = rawContent.replace("【提问】", "> **问：** ");
        rawContent = rawContent.replace("【AI 回答】", "> **答：** ");

        // ✅ 2. 清洗：去除所有的来源标注，如【来源：AI通用知识】
        rawContent = rawContent.replaceAll("【来源：[^】]+】", "");

        // ✅ 3. 清洗：去除图片的本地临时路径（tmp/xxx）或者 Markdown 图片语法（如果不想导出图片的话）
        rawContent = rawContent.replaceAll("!\\[.*?\\]\\(.*?\\)", "[图片已省略]");

        // 整理换行，防止出现太多的空行
        rawContent = rawContent.replaceAll("\\n{3,}", "\n\n");

        // 组装最终内容
        String finalContent = "# " + note.getTitle() + "\n\n" + rawContent.trim() + "\n\n";
        finalContent += "> 由 课堂笔记助手 导出\n";

        byte[] bytes = finalContent.getBytes(StandardCharsets.UTF_8);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.TEXT_MARKDOWN);

        // 解决中文文件名乱码问题
        String fileName = java.net.URLEncoder.encode(note.getTitle() + ".md", StandardCharsets.UTF_8);
        headers.setContentDispositionFormData("attachment", fileName);

        return ResponseEntity.ok().headers(headers).body(bytes);
    }

    // 导出 PDF（简化版，可以调用外部库，也可只存文本）
    @GetMapping("/pdf/{id}")
    public String exportPdf(@PathVariable Long id) {
        return "PDF导出功能即将上线";
    }
}