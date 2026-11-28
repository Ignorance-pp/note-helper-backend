package com.example.notehelper.controller;

import com.example.notehelper.common.Result;
import com.example.notehelper.entity.Note;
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

    @GetMapping("/user-trend")
    public Result<Map<String, Object>> getUserTrend(@RequestParam(defaultValue = "7") Integer days) {
        Map<String, Object> result = new HashMap<>();
        List<Map<String, Object>> trend = new ArrayList<>();

        for (int i = days - 1; i >= 0; i--) {
            LocalDate date = LocalDate.now().minusDays(i);
            String dateStr = date.format(DateTimeFormatter.ofPattern("MM-dd"));

            Long count = userMapper.selectCount(
                    new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.example.notehelper.entity.User>()
                            .apply("DATE(create_time) = DATE_SUB(CURDATE(), INTERVAL {0} DAY)", i)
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

            Long count = noteMapper.selectCount(
                    new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Note>()
                            .apply("DATE(create_time) = DATE_SUB(CURDATE(), INTERVAL {0} DAY)", i)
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

    @GetMapping("/course-distribution")
    public Result<List<Map<String, Object>>> getCourseDistribution() {
        // TODO: 从数据库查询实际数据
        List<Map<String, Object>> distribution = new ArrayList<>();
        distribution.add(createDist("高等数学", 45));
        distribution.add(createDist("计算机科学", 38));
        distribution.add(createDist("大学英语", 22));
        distribution.add(createDist("数据结构", 30));
        distribution.add(createDist("其他", 15));
        return Result.success(distribution);
    }

    private Map<String, Object> createDist(String name, Integer count) {
        Map<String, Object> item = new HashMap<>();
        item.put("name", name);
        item.put("value", count);
        return item;
    }

    @GetMapping("/today-active")
    public Result<Map<String, Object>> getTodayActive() {
        Map<String, Object> data = new HashMap<>();
        data.put("todayActive", 23);
        data.put("weekActive", 156);
        data.put("monthActive", 423);
        return Result.success(data);
    }
}