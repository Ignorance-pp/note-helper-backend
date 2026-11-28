package com.example.notehelper.controller;

import com.example.notehelper.common.Result;
import com.example.notehelper.entity.Note;
import com.example.notehelper.mapper.NoteMapper;
import com.example.notehelper.mapper.CourseMapper;
import com.example.notehelper.entity.Course;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpEntity;

import jakarta.servlet.http.HttpServletRequest;

import java.time.LocalDateTime;
import java.util.*;

@RestController
@RequestMapping("/note")
public class NoteController {

    @Autowired
    private NoteMapper noteMapper;

    @Autowired
    private CourseMapper courseMapper;

    @Value("${dashscope.api-key}")
    private String API_KEY;
    @Value("${dashscope.api-host}")
    private String API_HOST;

    // ========== 1. 获取当前登录用户的所有笔记列表 ==========
    @GetMapping("/list")
    public Result<List<Note>> listNotes(HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        if (userId == null) {
            return Result.error(401, "用户未登录");
        }

        List<Note> notes = noteMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Note>()
                        .eq("user_id", userId)
                        .orderByDesc("create_time")
        );

        List<Course> allCourses = courseMapper.selectList(null);
        Map<Long, String> courseMap = new HashMap<>();
        for (Course c : allCourses) {
            courseMap.put(c.getId(), c.getName());
        }

        for (Note note : notes) {
            if (note.getCourseId() != null && courseMap.containsKey(note.getCourseId())) {
                note.setCourseName(courseMap.get(note.getCourseId()));
            }
        }

        return Result.success(notes);
    }

    // ========== 2. 获取单条笔记详情 ==========
    @GetMapping("/detail/{id}")
    public Result<Note> getNoteDetail(@PathVariable Long id, HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        if (userId == null) {
            return Result.error(401, "用户未登录");
        }

        Note note = noteMapper.selectById(id);
        if (note == null) {
            return Result.error(1004, "笔记不存在");
        }

        if (!note.getUserId().equals(userId)) {
            return Result.error(403, "无权限查看此笔记");
        }

        if (note.getCourseId() != null) {
            Course course = courseMapper.selectById(note.getCourseId());
            if (course != null) {
                note.setCourseName(course.getName());
            }
        }
        return Result.success(note);
    }

    // ========== 3. 向笔记追加对话记录 ==========
    @PostMapping("/chat/add")
    public Result<String> addChatToNote(@RequestBody Map<String, Object> request, HttpServletRequest req) {
        Long userId = (Long) req.getAttribute("userId");
        if (userId == null) {
            return Result.error(401, "用户未登录");
        }

        Object noteIdObj = request.get("noteId");
        Object questionObj = request.get("question");
        Object answerObj = request.get("answer");

        if (noteIdObj == null || questionObj == null || answerObj == null) {
            return Result.paramError("参数缺失：必须包含 noteId, question, answer");
        }

        Long noteId = Long.valueOf(noteIdObj.toString());
        String question = questionObj.toString();
        String answer = answerObj.toString();

        Note note = noteMapper.selectById(noteId);
        if (note == null) {
            return Result.error(1004, "笔记不存在，ID: " + noteId);
        }

        if (!note.getUserId().equals(userId)) {
            return Result.error(403, "无权限操作此笔记");
        }

        List<Map<String, String>> history = new ArrayList<>();
        String existHistory = note.getChatHistory();
        if (existHistory != null && !existHistory.isEmpty()) {
            try {
                ObjectMapper objectMapper = new ObjectMapper();
                history = objectMapper.readValue(existHistory, new TypeReference<List<Map<String, String>>>(){});
            } catch (Exception e) {
                e.printStackTrace();
                return Result.error("解析历史记录失败");
            }
        }

        Map<String, String> record = new HashMap<>();
        record.put("question", question);
        record.put("answer", answer);
        history.add(record);

        try {
            ObjectMapper objectMapper = new ObjectMapper();
            note.setChatHistory(objectMapper.writeValueAsString(history));
            noteMapper.updateById(note);
            return Result.success("对话记录已保存");
        } catch (Exception e) {
            e.printStackTrace();
            return Result.error("保存失败：" + e.getMessage());
        }
    }

    // ========== 4. 更新笔记标题和内容 ==========
    @PostMapping("/update/title")
    public Result<String> updateNoteTitle(@RequestBody Map<String, Object> request, HttpServletRequest req) {
        Long userId = (Long) req.getAttribute("userId");
        if (userId == null) {
            return Result.error(401, "用户未登录");
        }

        System.out.println("接收到保存请求: " + request);
        Object noteIdObj = request.get("noteId");
        Object titleObj = request.get("title");
        Object contentObj = request.get("content");

        if (contentObj == null) {
            return Result.paramError("内容不能为空");
        }

        String content = contentObj.toString();
        Long noteId = null;

        if (noteIdObj != null && !noteIdObj.toString().isEmpty() && !"null".equals(noteIdObj.toString())) {
            noteId = Long.valueOf(noteIdObj.toString());
        }

        Note note = null;
        boolean isNewNote = false;

        if (noteId != null) {
            note = noteMapper.selectById(noteId);
        }

        if (note == null) {
            isNewNote = true;
            note = new Note();
            note.setUserId(userId);
            note.setTitle("笔记");
            note.setStatus(1);
            note.setAiGenerated(1);
            note.setCreateTime(LocalDateTime.now());
            note.setUpdateTime(LocalDateTime.now());
            noteMapper.insert(note);
            System.out.println("✅ 创建新笔记，ID: " + note.getId());
        }

        if (!isNewNote && !note.getUserId().equals(userId)) {
            return Result.error(403, "无权限修改此笔记");
        }

        String title;
        String inputTitle = titleObj != null ? titleObj.toString().trim() : "";
        if (inputTitle.isEmpty()) {
            title = generateTitleByAI(content);
            if (title == null || title.isEmpty() || title.length() < 3) {
                title = generateTitleFallback(content);
            }
        } else {
            title = inputTitle;
        }

        // ✅ 自动归类
        Long autoCourseId = autoClassify(title, content);
        if (autoCourseId != null) {
            note.setCourseId(autoCourseId);
        }

        note.setTitle(title);
        note.setContent(content);
        noteMapper.updateById(note);

        String msg = isNewNote ? "笔记创建成功" : "更新成功";
        return Result.success(msg);
    }

    // ========== 5. 删除笔记 ==========
    @DeleteMapping("/delete/{id}")
    public Result<String> deleteNote(@PathVariable Long id, HttpServletRequest req) {
        Long userId = (Long) req.getAttribute("userId");
        if (userId == null) {
            return Result.error(401, "用户未登录");
        }

        Note note = noteMapper.selectById(id);
        if (note == null) {
            return Result.error(1004, "笔记不存在");
        }

        if (!note.getUserId().equals(userId)) {
            return Result.error(403, "无权限删除此笔记");
        }

        noteMapper.deleteById(id);
        return Result.success("删除成功");
    }

    // ========== 工具方法：自动归类 ==========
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

    // ========== 工具方法：AI 生成智能标题 ==========
    private String generateTitleByAI(String content) {
        try {
            String truncatedContent = content.length() > 500 ? content.substring(0, 500) : content;

            String systemPrompt = "你是一个笔记标题生成助手。请根据用户提供的笔记内容，生成一个简洁、准确的标题。";
            String userPrompt = "请根据以下笔记内容，生成一个 10-20 个字的标题，直接返回标题，不要加任何解释或前缀：\n\n" + truncatedContent;

            String url = "https://" + API_HOST + "/api/v1/services/aigc/multimodal-generation/generation";
            RestTemplate restTemplate = new RestTemplate();

            Map<String, Object> payload = new HashMap<>();
            payload.put("model", "qwen3.8-flash");

            Map<String, Object> input = new HashMap<>();
            input.put("messages", new Object[]{
                    Map.of("role", "system", "content", systemPrompt),
                    Map.of("role", "user", "content", userPrompt)
            });
            payload.put("input", input);

            Map<String, Object> parameters = new HashMap<>();
            parameters.put("result_format", "message");
            payload.put("parameters", parameters);

            HttpHeaders headers = new HttpHeaders();
            headers.set("Content-Type", "application/json");
            headers.set("Authorization", "Bearer " + API_KEY);

            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(payload, headers);

            Map response = restTemplate.postForEntity(url, entity, Map.class).getBody();
            Map output = (Map) response.get("output");
            List<Map<String, Object>> choices = (List<Map<String, Object>>) output.get("choices");
            Map firstChoice = choices.get(0);
            Map message = (Map) firstChoice.get("message");

            Object contentObj = message.get("content");
            String title;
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
                title = sb.toString().trim();
            } else if (contentObj instanceof String) {
                title = (String) contentObj;
            } else {
                return null;
            }

            title = title.replaceAll("^[\"']|[\"']$", "").trim();
            if (title.length() > 30) {
                title = title.substring(0, 28) + "...";
            }
            return title;
        } catch (Exception e) {
            System.err.println("AI 生成标题失败: " + e.getMessage());
            return null;
        }
    }

    // ========== 备用方案：从内容中提取标题 ==========
    private String generateTitleFallback(String content) {
        String cleanContent = content.replaceAll("【来源：.*?】", "").trim();

        String firstSentence = cleanContent.split("[。？！\n]")[0].trim();
        if (firstSentence.length() > 4 && firstSentence.length() <= 30) {
            return firstSentence;
        }

        String firstLine = cleanContent.split("\n")[0].trim();
        if (firstLine.length() > 4 && firstLine.length() <= 30) {
            return firstLine;
        }

        String[] keywords = {"函数", "递归", "编译", "符号表", "目标代码", "集合", "映射", "极限", "数据结构", "算法", "C语言", "Java", "Python"};
        for (String keyword : keywords) {
            if (cleanContent.contains(keyword)) {
                String[] sentences = cleanContent.split("[。？！\n]");
                for (String sentence : sentences) {
                    if (sentence.contains(keyword) && sentence.length() > 4) {
                        String result = sentence.trim();
                        if (result.length() > 30) {
                            result = result.substring(0, 28) + "...";
                        }
                        return result;
                    }
                }
                return keyword + " 笔记";
            }
        }

        String result = cleanContent.substring(0, Math.min(20, cleanContent.length()));
        if (result.length() < 3) {
            result = "课堂笔记";
        }
        return result + "...";
    }
}