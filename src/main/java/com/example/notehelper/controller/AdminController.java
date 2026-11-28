package com.example.notehelper.controller;

import com.example.notehelper.common.Result;
import com.example.notehelper.entity.AuditLog;
import com.example.notehelper.entity.Note;
import com.example.notehelper.entity.User;
import com.example.notehelper.mapper.AuditLogMapper;
import com.example.notehelper.mapper.NoteMapper;
import com.example.notehelper.mapper.UserMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/admin")
public class AdminController {

    @Autowired
    private NoteMapper noteMapper;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private AuditLogMapper auditLogMapper;

    @GetMapping("/stats")
    public Result<Map<String, Object>> getStats() {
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

    @GetMapping("/users")
    public Result<List<User>> getAllUsers() {
        return Result.success(userMapper.selectList(null));
    }

    @GetMapping("/notes")
    public Result<List<Note>> getAllNotes(@RequestParam(required = false) Integer status) {
        com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Note> wrapper =
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
        if (status != null) {
            wrapper.eq("status", status);
        }
        wrapper.orderByDesc("create_time");
        return Result.success(noteMapper.selectList(wrapper));
    }

    @PostMapping("/note/approve/{id}")
    public Result<String> approveNote(@PathVariable Long id, HttpServletRequest request) {
        Note note = noteMapper.selectById(id);
        if (note == null) {
            return Result.error(1004, "笔记不存在");
        }

        note.setStatus(1);
        noteMapper.updateById(note);

        saveAuditLog(id, request, "通过", "审核通过");
        return Result.success("审核通过");
    }

    @PostMapping("/note/reject/{id}")
    public Result<String> rejectNote(@PathVariable Long id,
                                     @RequestParam String reason,
                                     HttpServletRequest request) {
        Note note = noteMapper.selectById(id);
        if (note == null) {
            return Result.error(1004, "笔记不存在");
        }

        note.setStatus(2);
        noteMapper.updateById(note);

        saveAuditLog(id, request, "拒绝", reason);
        return Result.success("已拒绝");
    }

    @DeleteMapping("/note/delete/{id}")
    public Result<String> deleteNote(@PathVariable Long id, HttpServletRequest request) {
        noteMapper.deleteById(id);
        saveAuditLog(id, request, "删除", "管理员删除");
        return Result.success("删除成功");
    }

    @PostMapping("/user/disable/{id}")
    public Result<String> disableUser(@PathVariable Long id) {
        User user = userMapper.selectById(id);
        if (user == null) {
            return Result.error(1001, "用户不存在");
        }
        user.setStatus(0);
        userMapper.updateById(user);
        return Result.success("用户已禁用");
    }

    @PostMapping("/user/enable/{id}")
    public Result<String> enableUser(@PathVariable Long id) {
        User user = userMapper.selectById(id);
        if (user == null) {
            return Result.error(1001, "用户不存在");
        }
        user.setStatus(1);
        userMapper.updateById(user);
        return Result.success("用户已启用");
    }

    private void saveAuditLog(Long noteId, HttpServletRequest request, String action, String remark) {
        AuditLog log = new AuditLog();
        log.setNoteId(noteId);
        log.setAdminId((Long) request.getAttribute("userId"));
        log.setAction(action);
        log.setRemark(remark);
        log.setCreateTime(LocalDateTime.now());
        auditLogMapper.insert(log);
    }
}