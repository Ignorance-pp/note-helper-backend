package com.example.notehelper.controller;

import com.example.notehelper.entity.Course;
import com.example.notehelper.entity.Note;
import com.example.notehelper.mapper.CourseMapper;
import com.example.notehelper.mapper.NoteMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.client.RestTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpEntity;
import org.springframework.http.ResponseEntity;

import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/ai")
public class AiController {

    @Autowired
    private NoteMapper noteMapper;

    @Autowired
    private CourseMapper courseMapper;

    @Value("${dashscope.api-key}")
    private String API_KEY;
    @Value("${dashscope.api-host}")
    private String API_HOST;

    @PostMapping("/recognize")
    public Map<String, Object> recognizeImage(
            @RequestParam("image") MultipartFile imageFile,
            @RequestParam(value = "activeNoteId", required = false) String activeNoteId,
            @RequestParam(value = "activeUserId", required = false) String activeUserId
    ) {
        Map<String, Object> result = new HashMap<>();
        try {
            if (imageFile.isEmpty()) {
                result.put("code", 400);
                result.put("msg", "未接收到图片数据");
                return result;
            }

            byte[] imageBytes = imageFile.getBytes();
            String base64Image = "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(imageBytes);

            Long userId = 1L;
            if (activeUserId != null && !activeUserId.isEmpty() && !"null".equals(activeUserId)) {
                userId = Long.valueOf(activeUserId);
            }

            RestTemplate restTemplate = new RestTemplate();
            String url = "https://" + API_HOST + "/api/v1/services/aigc/multimodal-generation/generation";

            Map<String, Object> payload = new HashMap<>();
            payload.put("model", "qwen3.8-flash");

            Map<String, Object> input = new HashMap<>();
            input.put("messages", new Object[]{
                    Map.of("role", "user",
                            "content", new Object[]{
                                    Map.of("image", base64Image),
                                    Map.of("text", "请详细识别这张图片中的文字和图表，提取核心知识点。不要生成总结，只需提取内容。")
                            })
            });
            payload.put("input", input);

            Map<String, Object> parameters = new HashMap<>();
            parameters.put("result_format", "message");
            payload.put("parameters", parameters);

            HttpHeaders headers = new HttpHeaders();
            headers.set("Content-Type", "application/json");
            headers.set("Authorization", "Bearer " + API_KEY);

            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(payload, headers);

            ResponseEntity<Map> response = restTemplate.postForEntity(url, entity, Map.class);
            Map<String, Object> body = response.getBody();

            if (body == null) {
                result.put("code", 500);
                result.put("msg", "阿里云返回了空数据");
                return result;
            }

            Map<String, Object> output = (Map<String, Object>) body.get("output");
            if (output == null || !output.containsKey("choices")) {
                result.put("code", 500);
                result.put("msg", "未找到 choices 字段");
                return result;
            }

            List<Map<String, Object>> choices = (List<Map<String, Object>>) output.get("choices");
            if (choices == null || choices.isEmpty()) {
                result.put("code", 500);
                result.put("msg", "choices 为空");
                return result;
            }

            Map<String, Object> firstChoice = choices.get(0);
            Map<String, Object> message = (Map<String, Object>) firstChoice.get("message");

            Object contentObj = message.get("content");
            String aiResult;
            if (contentObj instanceof List) {
                List<?> contentList = (List<?>) contentObj;
                StringBuilder sb = new StringBuilder();
                for (Object part : contentList) {
                    if (part instanceof Map) {
                        Map<?, ?> partMap = (Map<?, ?>) part;
                        if (partMap.containsKey("text")) {
                            sb.append(partMap.get("text"));
                        }
                    } else if (part instanceof String) {
                        sb.append(part);
                    }
                }
                aiResult = sb.toString().trim();
            } else if (contentObj instanceof String) {
                aiResult = (String) contentObj;
            } else {
                result.put("code", 500);
                result.put("msg", "无法解析 content 类型");
                return result;
            }

            Long targetNoteId = null;

            if (activeNoteId != null && !activeNoteId.isEmpty() && !"null".equals(activeNoteId)) {
                try {
                    targetNoteId = Long.valueOf(activeNoteId);
                    Note existingNote = noteMapper.selectById(targetNoteId);
                    if (existingNote != null) {
                        if (!existingNote.getUserId().equals(userId)) {
                            result.put("code", 403);
                            result.put("msg", "无权限操作此笔记");
                            return result;
                        }

                        String originalContent = existingNote.getContent();
                        String newContent = originalContent + "\n\n--- 新识别的图片内容 ---\n" + aiResult;
                        existingNote.setContent(newContent);

                        Long autoCourseId = autoClassify(existingNote.getTitle(), newContent);
                        if (autoCourseId != null) {
                            existingNote.setCourseId(autoCourseId);
                        }

                        noteMapper.updateById(existingNote);

                        result.put("code", 200);
                        result.put("content", aiResult);
                        result.put("noteId", targetNoteId);
                        return result;
                    }
                } catch (NumberFormatException e) {
                    targetNoteId = null;
                }
            }

            System.out.println("✅ 图片识别完成，未创建笔记（等待用户保存）");

            result.put("code", 200);
            result.put("content", aiResult);
            result.put("noteId", null);
            return result;

        } catch (Exception e) {
            e.printStackTrace();
            result.put("code", 500);
            result.put("msg", "调用 AI 出错: " + e.getMessage());
            return result;
        }
    }

    /**
     * ✅ 自动归类：优先匹配具体课程
     */
    private Long autoClassify(String title, String content) {
        if (content == null) content = "";
        if (title == null) title = "";

        // ========== 第1步：按课程名直接匹配 ==========
        try {
            List<Course> allCourses = courseMapper.selectList(null);
            // 按课程名长度降序排序，优先匹配更长的课程名
            allCourses.sort((a, b) -> b.getName().length() - a.getName().length());
            for (Course c : allCourses) {
                String courseName = c.getName();
                if (courseName != null && (title.contains(courseName) || content.contains(courseName))) {
                    System.out.println("✅ 按课程名匹配到: " + courseName);
                    return c.getId();
                }
            }
        } catch (Exception e) {
            System.err.println("⚠️ 按课程名称匹配失败: " + e.getMessage());
        }

        // ========== 第2步：按具体关键词匹配（优先级从高到低）==========

        // ✅ 编译原理
        if (content.contains("编译") || content.contains("词法分析") || content.contains("语法分析")
                || content.contains("符号表") || content.contains("目标代码") || content.contains("中间代码")
                || content.contains("语义分析") || content.contains("有限自动机") || content.contains("正则表达式")) {
            return getCourseIdByName("编译原理");
        }

        // ✅ 数据结构
        if (content.contains("数据结构") || content.contains("二叉树") || content.contains("链表")
                || content.contains("排序算法") || content.contains("哈希表") || content.contains("图论")
                || content.contains("队列") || content.contains("栈") || content.contains("树")) {
            return getCourseIdByName("数据结构");
        }

        // ✅ 操作系统
        if (content.contains("操作系统") || content.contains("进程") || content.contains("线程")
                || content.contains("死锁") || content.contains("内存管理") || content.contains("文件系统")) {
            return getCourseIdByName("操作系统");
        }

        // ✅ 线性代数（优先于高等数学）
        if (content.contains("线性代数") || content.contains("矩阵") || content.contains("行列式")
                || content.contains("特征值") || content.contains("特征向量") || content.contains("线性无关")
                || content.contains("线性相关") || content.contains("向量空间") || content.contains("向量组")
                || content.contains("n维向量") || content.contains("n 维向量") || content.contains("维向量")
                || content.contains("极大无关组") || content.contains("秩") || content.contains("坐标")) {
            return getCourseIdByName("线性代数");
        }

        // ✅ 概率论
        if (content.contains("概率") || content.contains("随机变量") || content.contains("统计推断")
                || content.contains("正态分布") || content.contains("数学期望") || content.contains("方差")) {
            return getCourseIdByName("概率论与数理统计");
        }

        // ✅ 高等数学（包含"集合"、"映射"、"函数"）
        if (content.contains("微积分") || content.contains("极限") || content.contains("导数")
                || content.contains("积分") || content.contains("微分") || content.contains("泰勒")
                || content.contains("级数") || content.contains("集合") || content.contains("映射")
                || content.contains("函数") || content.contains("数列") || content.contains("连续")
                || content.contains("无穷小") || content.contains("无穷大")) {
            return getCourseIdByName("高等数学");
        }

        // ✅ 大学英语
        if (content.contains("英语") || content.contains("听力") || content.contains("翻译")
                || content.contains("语法") || content.contains("单词") || content.contains("阅读理解")
                || content.contains("Unit") || content.contains("Chapter")) {
            return getCourseIdByName("大学英语");
        }

        // ✅ 计算机科学（兜底）
        if (content.contains("算法") || content.contains("编程") || content.contains("C语言")
                || content.contains("Java") || content.contains("Python") || content.contains("递归")
                || content.contains("指针") || content.contains("数组") || content.contains("代码")) {
            return getCourseIdByName("计算机科学");
        }

        return null;
    }

    /**
     * ✅ 根据课程名获取 ID
     */
    private Long getCourseIdByName(String courseName) {
        try {
            Course course = courseMapper.selectOne(
                    new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Course>()
                            .eq("name", courseName)
                            .last("LIMIT 1")
            );
            if (course != null) {
                System.out.println("✅ 匹配到课程: " + courseName + " (id=" + course.getId() + ")");
                return course.getId();
            } else {
                System.out.println("⚠️ 未找到课程: " + courseName);
            }
        } catch (Exception e) {
            System.err.println("❌ 查询课程失败: " + e.getMessage());
        }
        return null;
    }
}