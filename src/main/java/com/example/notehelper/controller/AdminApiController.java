package com.example.notehelper.controller;

import com.example.notehelper.common.Result;
import com.example.notehelper.entity.*;
import com.example.notehelper.mapper.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/admin/api")
public class AdminApiController {

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private NoteMapper noteMapper;

    @Autowired
    private CourseMapper courseMapper;

    @Autowired
    private FeedbackMapper feedbackMapper;

    @Autowired
    private SystemConfigMapper systemConfigMapper;

    // ============ 数据概览 ============
    @GetMapping("/dashboard")
    public Result<Map<String, Object>> dashboard() {
        Map<String, Object> data = new HashMap<>();
        data.put("userCount", userMapper.selectCount(null));
        data.put("noteCount", noteMapper.selectCount(null));
        data.put("todayNotes", noteMapper.selectCount(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Note>()
                        .apply("DATE(create_time) = CURDATE()")
        ));
        data.put("pendingNotes", noteMapper.selectCount(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Note>()
                        .eq("status", 0)
        ));
        return Result.success(data);
    }

    // ============ 用户管理 ============
    @GetMapping("/users")
    public Result<List<User>> getUsers() {
        return Result.success(userMapper.selectList(null));
    }

    @PostMapping("/user/disable/{id}")
    public Result<String> disableUser(@PathVariable Long id) {
        User user = userMapper.selectById(id);
        if (user != null) {
            user.setStatus(0);
            userMapper.updateById(user);
            return Result.success("已禁用");
        }
        return Result.error("用户不存在");
    }

    @PostMapping("/user/enable/{id}")
    public Result<String> enableUser(@PathVariable Long id) {
        User user = userMapper.selectById(id);
        if (user != null) {
            user.setStatus(1);
            userMapper.updateById(user);
            return Result.success("已启用");
        }
        return Result.error("用户不存在");
    }

    @DeleteMapping("/user/{id}")
    public Result<String> deleteUser(@PathVariable Long id) {
        userMapper.deleteById(id);
        return Result.success("已删除");
    }

    // ============ 笔记审核 ============
    @GetMapping("/notes")
    public Result<List<Note>> getNotes(@RequestParam(required = false) Integer status) {
        com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Note> wrapper =
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
        if (status != null) {
            wrapper.eq("status", status);
        }
        wrapper.orderByDesc("create_time");
        return Result.success(noteMapper.selectList(wrapper));
    }

    @PostMapping("/note/approve/{id}")
    public Result<String> approveNote(@PathVariable Long id) {
        Note note = noteMapper.selectById(id);
        if (note != null) {
            note.setStatus(1);
            noteMapper.updateById(note);
            return Result.success("已通过");
        }
        return Result.error("笔记不存在");
    }

    @PostMapping("/note/reject/{id}")
    public Result<String> rejectNote(@PathVariable Long id) {
        Note note = noteMapper.selectById(id);
        if (note != null) {
            note.setStatus(2);
            noteMapper.updateById(note);
            return Result.success("已拒绝");
        }
        return Result.error("笔记不存在");
    }

    @DeleteMapping("/note/{id}")
    public Result<String> deleteNote(@PathVariable Long id) {
        noteMapper.deleteById(id);
        return Result.success("已删除");
    }

    // ============ 课程管理 ============
    @GetMapping("/courses")
    public Result<List<Course>> getCourses() {
        return Result.success(courseMapper.selectList(null));
    }

    @PostMapping("/course")
    public Result<String> addCourse(@RequestBody Course course) {
        course.setCreateTime(LocalDateTime.now());
        courseMapper.insert(course);
        return Result.success("添加成功");
    }

    @PutMapping("/course")
    public Result<String> updateCourse(@RequestBody Course course) {
        courseMapper.updateById(course);
        return Result.success("更新成功");
    }

    @DeleteMapping("/course/{id}")
    public Result<String> deleteCourse(@PathVariable Long id) {
        courseMapper.deleteById(id);
        return Result.success("已删除");
    }

    // ============ 意见反馈 ============
    @GetMapping("/feedbacks")
    public Result<List<Feedback>> getFeedbacks(@RequestParam(required = false) Integer status) {
        com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Feedback> wrapper =
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
        if (status != null) {
            wrapper.eq("status", status);
        }
        wrapper.orderByDesc("create_time");
        List<Feedback> list = feedbackMapper.selectList(wrapper);
        // 填充用户名
        for (Feedback fb : list) {
            User user = userMapper.selectById(fb.getUserId());
            if (user != null) {
                fb.setUsername(user.getUsername());
            }
        }
        return Result.success(list);
    }

    @PostMapping("/feedback/reply")
    public Result<String> replyFeedback(@RequestBody Map<String, Object> request) {
        Long id = Long.valueOf(request.get("id").toString());
        String reply = request.get("reply").toString();
        Feedback feedback = feedbackMapper.selectById(id);
        if (feedback != null) {
            feedback.setReply(reply);
            feedback.setStatus(1);
            feedback.setUpdateTime(LocalDateTime.now());
            feedbackMapper.updateById(feedback);
            return Result.success("回复成功");
        }
        return Result.error("反馈不存在");
    }

    // ============ 系统配置 ============
    @GetMapping("/configs")
    public Result<List<SystemConfig>> getConfigs() {
        return Result.success(systemConfigMapper.selectList(null));
    }

    @PutMapping("/config")
    public Result<String> updateConfig(@RequestBody SystemConfig config) {
        config.setUpdateTime(LocalDateTime.now());
        systemConfigMapper.updateById(config);
        return Result.success("更新成功");
    }

    // ============ 模型监控 ============
    @GetMapping("/monitor/stats")
    public Result<Map<String, Object>> getMonitorStats() {
        Map<String, Object> data = new HashMap<>();
        // 模拟数据，实际从数据库查询
        data.put("totalCalls", 1256);
        data.put("successCalls", 1189);
        data.put("todayCalls", 67);
        data.put("avgResponseTime", 234);
        data.put("totalTokens", 45230);
        data.put("successRate", 94.7);
        return Result.success(data);
    }
}