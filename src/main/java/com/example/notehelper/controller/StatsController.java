package com.example.notehelper.controller;

import com.example.notehelper.common.Result;
import com.example.notehelper.entity.Course;
import com.example.notehelper.entity.Note;
import com.example.notehelper.mapper.CourseMapper;
import com.example.notehelper.mapper.NoteMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@RestController
@RequestMapping("/stats")
public class StatsController {

    @Autowired
    private NoteMapper noteMapper;

    @Autowired
    private CourseMapper courseMapper;

    // ========== 1. 学习统计概览 ==========
    @GetMapping("/learning")
    public Result<Map<String, Object>> getLearningStats(HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        if (userId == null) {
            return Result.error(401, "用户未登录");
        }

        List<Note> notes = noteMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Note>()
                        .eq("user_id", userId)
                        .orderByDesc("create_time")
        );

        Map<String, Object> result = new HashMap<>();
        result.put("totalNotes", notes.size());

        LocalDate now = LocalDate.now();
        long thisMonthCount = notes.stream()
                .filter(note -> {
                    if (note.getCreateTime() == null) return false;
                    LocalDate createDate = note.getCreateTime().toLocalDate();
                    return createDate.getYear() == now.getYear()
                            && createDate.getMonth() == now.getMonth();
                })
                .count();
        result.put("thisMonthNotes", thisMonthCount);

        long continuousDays = calculateContinuousDays(notes);
        result.put("continuousDays", continuousDays);

        result.put("recentNotes", notes.subList(0, Math.min(3, notes.size())));
        return Result.success(result);
    }

    // ========== 2. 近7天趋势 ==========
    @GetMapping("/trend")
    public Result<List<Map<String, Object>>> getTrend(HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        if (userId == null) {
            return Result.error(401, "用户未登录");
        }

        List<Note> notes = noteMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Note>()
                        .eq("user_id", userId)
        );

        List<Map<String, Object>> trend = new ArrayList<>();
        LocalDate today = LocalDate.now();

        for (int i = 6; i >= 0; i--) {
            LocalDate date = today.minusDays(i);
            String dateStr = date.format(DateTimeFormatter.ofPattern("MM-dd"));

            final LocalDate targetDate = date;
            long count = notes.stream()
                    .filter(n -> n.getCreateTime() != null && n.getCreateTime().toLocalDate().equals(targetDate))
                    .count();

            Map<String, Object> point = new HashMap<>();
            point.put("date", dateStr);
            point.put("count", count);
            trend.add(point);
        }

        return Result.success(trend);
    }

    // ========== 3. 本月日历数据 ==========
    @GetMapping("/calendar")
    public Result<Map<String, Object>> getCalendar(HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        if (userId == null) {
            return Result.error(401, "用户未登录");
        }

        List<Note> notes = noteMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Note>()
                        .eq("user_id", userId)
        );

        LocalDate now = LocalDate.now();
        int year = now.getYear();
        int month = now.getMonthValue();

        Set<Integer> noteDays = new HashSet<>();
        for (Note note : notes) {
            if (note.getCreateTime() != null) {
                LocalDate createDate = note.getCreateTime().toLocalDate();
                if (createDate.getYear() == year && createDate.getMonthValue() == month) {
                    noteDays.add(createDate.getDayOfMonth());
                }
            }
        }

        Map<String, Object> result = new HashMap<>();
        result.put("year", year);
        result.put("month", month);
        result.put("noteDays", noteDays);

        return Result.success(result);
    }

    // ========== 4. 课程分布（✅ 修复：从 course_id 反查课程名） ==========
    @GetMapping("/course-distribution")
    public Result<List<Map<String, Object>>> getCourseDistribution(HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        if (userId == null) {
            return Result.error(401, "用户未登录");
        }

        List<Note> notes = noteMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Note>()
                        .eq("user_id", userId)
        );

        // ✅ 加载所有课程，构建 id->name 映射
        List<Course> allCourses = courseMapper.selectList(null);
        Map<Long, String> courseMap = new HashMap<>();
        for (Course c : allCourses) {
            courseMap.put(c.getId(), c.getName());
        }

        // 统计每个课程的笔记数量
        Map<String, Integer> distribution = new LinkedHashMap<>();
        int unclassifiedCount = 0;

        for (Note note : notes) {
            Long courseId = note.getCourseId();
            if (courseId == null) {
                unclassifiedCount++;
            } else {
                String courseName = courseMap.get(courseId);
                if (courseName == null) {
                    unclassifiedCount++;
                } else {
                    distribution.put(courseName, distribution.getOrDefault(courseName, 0) + 1);
                }
            }
        }

        // 构建返回结果
        List<Map<String, Object>> result = new ArrayList<>();
        int total = notes.size();

        for (Map.Entry<String, Integer> entry : distribution.entrySet()) {
            Map<String, Object> item = new HashMap<>();
            item.put("name", entry.getKey());
            item.put("count", entry.getValue());
            item.put("percent", total > 0 ? Math.round((entry.getValue() * 100.0) / total) : 0);
            result.add(item);
        }

        // 添加"未分类"
        if (unclassifiedCount > 0) {
            Map<String, Object> item = new HashMap<>();
            item.put("name", "未分类");
            item.put("count", unclassifiedCount);
            item.put("percent", total > 0 ? Math.round((unclassifiedCount * 100.0) / total) : 0);
            result.add(item);
        }

        // 按数量倒序
        result.sort((a, b) ->
                Integer.compare((Integer) b.get("count"), (Integer) a.get("count"))
        );

        return Result.success(result);
    }

    // ========== 工具方法：计算连续学习天数 ==========
    private long calculateContinuousDays(List<Note> notes) {
        if (notes == null || notes.isEmpty()) {
            return 0;
        }

        Set<LocalDate> noteDates = new HashSet<>();
        for (Note note : notes) {
            if (note.getCreateTime() != null) {
                noteDates.add(note.getCreateTime().toLocalDate());
            }
        }

        LocalDate today = LocalDate.now();
        long continuousDays = 0;
        for (int i = 0; i < 30; i++) {
            LocalDate checkDate = today.minusDays(i);
            if (noteDates.contains(checkDate)) {
                continuousDays++;
            } else {
                if (i == 0) continue;
                break;
            }
        }
        return continuousDays;
    }
}