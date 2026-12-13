package com.example.notehelper.controller;

import com.example.notehelper.common.Result;
import com.example.notehelper.entity.Course;
import com.example.notehelper.entity.Note;
import com.example.notehelper.mapper.CourseMapper;
import com.example.notehelper.mapper.NoteMapper;
import com.example.notehelper.mapper.UserMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@RestController
@RequestMapping("/admin/stats")
public class AdminStatsController {

    @Autowired
    private NoteMapper noteMapper;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private CourseMapper courseMapper; // ✅ 新增注入：用于课程分布查询

    @GetMapping("/user-trend")
    public Result<Map<String, Object>> getUserTrend(@RequestParam(defaultValue = "7") Integer days) {
        Map<String, Object> result = new HashMap<>();
        List<Map<String, Object>> trend = new ArrayList<>();

        for (int i = days - 1; i >= 0; i--) {
            LocalDate date = LocalDate.now().minusDays(i);
            String dateStr = date.format(DateTimeFormatter.ofPattern("MM-dd"));

            // ✅ 优化：使用范围查询代替 DATE() 函数，能命中 create_time 索引
            LocalDate start = date;
            LocalDate end = date.plusDays(1);
            Long count = userMapper.selectCount(
                    new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.example.notehelper.entity.User>()
                            .ge("create_time", start.atStartOfDay())
                            .lt("create_time", end.atStartOfDay())
            );

            Map<String, Object> point = new HashMap<>();
            point.put("date", dateStr);
            point.put("count", count);
            trend.add(point);
        }

        result.put("trend", trend);
        result.put("totalUsers", userMapper.selectCount(null));
        return Result.success(result);
    }

    @GetMapping("/note-trend")
    public Result<Map<String, Object>> getNoteTrend(@RequestParam(defaultValue = "7") Integer days) {
        Map<String, Object> result = new HashMap<>();
        List<Map<String, Object>> trend = new ArrayList<>();

        for (int i = days - 1; i >= 0; i--) {
            LocalDate date = LocalDate.now().minusDays(i);
            String dateStr = date.format(DateTimeFormatter.ofPattern("MM-dd"));

            // ✅ 优化：使用范围查询代替 DATE() 函数
            LocalDate start = date;
            LocalDate end = date.plusDays(1);
            Long count = noteMapper.selectCount(
                    new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Note>()
                            .ge("create_time", start.atStartOfDay())
                            .lt("create_time", end.atStartOfDay())
            );

            Map<String, Object> point = new HashMap<>();
            point.put("date", dateStr);
            point.put("count", count);
            trend.add(point);
        }

        result.put("trend", trend);
        result.put("totalNotes", noteMapper.selectCount(null));
        return Result.success(result);
    }

    // ✅ 核心修改：从数据库真实统计课程分布
    @GetMapping("/course-distribution")
    public Result<List<Map<String, Object>>> getCourseDistribution() {
        List<Map<String, Object>> distribution = new ArrayList<>();

        // 1. 查出所有笔记
        List<Note> notes = noteMapper.selectList(null);
        // 2. 查出所有课程并构建 id -> name 映射
        List<Course> courses = courseMapper.selectList(null);
        Map<Long, String> courseMap = new HashMap<>();
        for (Course c : courses) {
            courseMap.put(c.getId(), c.getName());
        }

        // 3. 统计数量
        Map<String, Integer> countMap = new HashMap<>();
        for (Note note : notes) {
            String courseName = "未分类";
            if (note.getCourseId() != null && courseMap.containsKey(note.getCourseId())) {
                courseName = courseMap.get(note.getCourseId());
            }
            countMap.put(courseName, countMap.getOrDefault(courseName, 0) + 1);
        }

        // 4. 组装结果并排序
        for (Map.Entry<String, Integer> entry : countMap.entrySet()) {
            distribution.add(createDist(entry.getKey(), entry.getValue()));
        }

        // 按数量倒序排序
        distribution.sort((a, b) -> Integer.compare((Integer) b.get("value"), (Integer) a.get("value")));

        return Result.success(distribution);
    }

    private Map<String, Object> createDist(String name, Integer count) {
        Map<String, Object> item = new HashMap<>();
        item.put("name", name);
        item.put("value", count);
        return item;
    }

    // ✅ 核心修改：从数据库真实统计活跃度
    @GetMapping("/today-active")
    public Result<Map<String, Object>> getTodayActive() {
        Map<String, Object> data = new HashMap<>();

        LocalDate today = LocalDate.now();
        // 今日活跃：今天有多少人创建了笔记 (去重)
        long todayCount = noteMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Note>()
                        .select("DISTINCT user_id")
                        .ge("create_time", today.atStartOfDay())
                        .lt("create_time", today.plusDays(1).atStartOfDay())
        ).size();

        // 本周活跃：最近7天有多少人创建了笔记 (去重)
        long weekCount = noteMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Note>()
                        .select("DISTINCT user_id")
                        .ge("create_time", today.minusDays(6).atStartOfDay())
        ).size();

        // 本月活跃：最近30天有多少人创建了笔记 (去重)
        long monthCount = noteMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Note>()
                        .select("DISTINCT user_id")
                        .ge("create_time", today.minusDays(29).atStartOfDay())
        ).size();

        data.put("todayActive", todayCount);
        data.put("weekActive", weekCount);
        data.put("monthActive", monthCount);
        return Result.success(data);
    }
}