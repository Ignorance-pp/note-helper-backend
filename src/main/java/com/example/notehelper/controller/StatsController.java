package com.example.notehelper.controller;

import com.example.notehelper.common.Result;
import com.example.notehelper.entity.Course;
import com.example.notehelper.entity.Note;
import com.example.notehelper.entity.User; // ✅ 修复：导入正确的 User 实体
import com.example.notehelper.mapper.CourseMapper;
import com.example.notehelper.mapper.NoteMapper;
import com.example.notehelper.mapper.UserMapper; // ✅ 修复：导入 UserMapper
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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

    @Autowired
    private UserMapper userMapper; // ✅ 修复：注入 UserMapper

    // ========== 1. 学习统计概览 ==========
    @GetMapping("/learning")
    public Result<Map<String, Object>> getLearningStats(HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        if (userId == null) return Result.error(401, "用户未登录");

        // ✅ 获取用户信息（拿注册时间）
        User user = userMapper.selectById(userId);
        String registerDate = "";
        if (user != null && user.getCreateTime() != null) {
            registerDate = user.getCreateTime().format(DateTimeFormatter.ofPattern("yyyy-MM"));
        }

        List<Note> notes = noteMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Note>()
                        .eq("user_id", userId)
                        .orderByDesc("create_time")
        );

        Map<String, Object> result = new HashMap<>();
        result.put("totalNotes", notes.size());
        result.put("registerDate", registerDate); // ✅ 传给前端限制日历选择

        // ✅ 修复：补回原有的“本月新增”统计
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

        // ✅ 修复：补回原有的“连续学习天数”统计
        long continuousDays = calculateContinuousDays(notes);
        result.put("continuousDays", continuousDays);

        result.put("recentNotes", notes.subList(0, Math.min(3, notes.size())));

        return Result.success(result); // ✅ 修复：补回 return 语句
    }

    // ========== 2. 趋势数据（支持指定年月查询） ==========
    @GetMapping("/trend")
    public Result<List<Map<String, Object>>> getTrend(
            HttpServletRequest request,
            @RequestParam(defaultValue = "7") Integer days,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month
    ) {
        Long userId = (Long) request.getAttribute("userId");
        if (userId == null) return Result.error(401, "用户未登录");

        List<Note> notes = noteMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Note>()
                        .eq("user_id", userId)
        );

        List<Map<String, Object>> trend = new ArrayList<>();
        LocalDate today = LocalDate.now();

        // 按月统计模式
        if (year != null && month != null) {
            LocalDate firstDay = LocalDate.of(year, month, 1);
            int daysInMonth = firstDay.lengthOfMonth();
            for (int i = 1; i <= daysInMonth; i++) {
                LocalDate targetDate = LocalDate.of(year, month, i);
                String dateStr = String.valueOf(i);
                final LocalDate finalDate = targetDate;

                long count = notes.stream()
                        .filter(n -> n.getCreateTime() != null && n.getCreateTime().toLocalDate().equals(finalDate))
                        .count();

                Map<String, Object> point = new HashMap<>();
                point.put("date", dateStr);
                point.put("count", count);
                trend.add(point);
            }
        } else {
            // 近 N 天模式
            for (int i = days - 1; i >= 0; i--) {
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
        }

        return Result.success(trend);
    }

    // ========== 3. 历史日历数据 ==========
    @GetMapping("/calendar")
    public Result<Map<String, Object>> getCalendar(
            HttpServletRequest request,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month) {
        Long userId = (Long) request.getAttribute("userId");
        if (userId == null) return Result.error(401, "用户未登录");

        LocalDate now = LocalDate.now();
        int targetYear = year != null ? year : now.getYear();
        int targetMonth = month != null ? month : now.getMonthValue();

        List<Note> notes = noteMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Note>()
                        .eq("user_id", userId)
        );

        Set<Integer> noteDays = new HashSet<>();
        for (Note note : notes) {
            if (note.getCreateTime() != null) {
                LocalDate createDate = note.getCreateTime().toLocalDate();
                if (createDate.getYear() == targetYear && createDate.getMonthValue() == targetMonth) {
                    noteDays.add(createDate.getDayOfMonth());
                }
            }
        }

        Map<String, Object> result = new HashMap<>();
        result.put("year", targetYear);
        result.put("month", targetMonth);
        result.put("noteDays", noteDays);

        return Result.success(result);
    }

    // ========== 4. 课程分布 ==========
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

        List<Course> allCourses = courseMapper.selectList(null);
        Map<Long, String> courseMap = new HashMap<>();
        for (Course c : allCourses) {
            courseMap.put(c.getId(), c.getName());
        }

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

        List<Map<String, Object>> result = new ArrayList<>();
        int total = notes.size();

        for (Map.Entry<String, Integer> entry : distribution.entrySet()) {
            Map<String, Object> item = new HashMap<>();
            item.put("name", entry.getKey());
            item.put("count", entry.getValue());
            item.put("percent", total > 0 ? Math.round((entry.getValue() * 100.0) / total) : 0);
            result.add(item);
        }

        if (unclassifiedCount > 0) {
            Map<String, Object> item = new HashMap<>();
            item.put("name", "未分类");
            item.put("count", unclassifiedCount);
            item.put("percent", total > 0 ? Math.round((unclassifiedCount * 100.0) / total) : 0);
            result.add(item);
        }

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