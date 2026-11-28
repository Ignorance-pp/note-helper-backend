package com.example.notehelper.controller;

import com.example.notehelper.common.Result;
import com.example.notehelper.common.ResultCode;
import com.example.notehelper.common.UserContext;
import com.example.notehelper.entity.LoginLog;
import com.example.notehelper.entity.Note;
import com.example.notehelper.entity.ShareRecord;
import com.example.notehelper.entity.User;
import com.example.notehelper.mapper.LoginLogMapper;
import com.example.notehelper.mapper.NoteMapper;
import com.example.notehelper.mapper.ShareRecordMapper;
import com.example.notehelper.mapper.UserMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.*;

@RestController
@RequestMapping("/share")
public class ShareController {

    @Autowired
    private ShareRecordMapper shareRecordMapper;

    @Autowired
    private NoteMapper noteMapper;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private LoginLogMapper loginLogMapper;

    private Long getUserIdFromRequest(HttpServletRequest request) {
        Long userId = UserContext.getUserId();
        if (userId != null) {
            System.out.println("✅ [ShareController] 从 ThreadLocal 获取 userId: " + userId);
            return userId;
        }

        String token = request.getHeader("Authorization");
        System.out.println("🔐 [ShareController] 手动验证 Token: " + token);

        if (token == null || token.isEmpty()) {
            System.out.println("❌ [ShareController] 没有 Token");
            return null;
        }

        if (token.startsWith("Bearer ")) {
            token = token.substring(7);
        }

        try {
            LoginLog loginLog = loginLogMapper.selectOne(
                    new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<LoginLog>()
                            .eq("token", token)
                            .gt("expire_time", LocalDateTime.now())
            );

            if (loginLog == null) {
                System.out.println("❌ [ShareController] Token 无效或已过期");
                return null;
            }

            User user = userMapper.selectById(loginLog.getUserId());
            if (user == null || user.getStatus() != 1) {
                System.out.println("❌ [ShareController] 用户不存在或已禁用");
                return null;
            }

            userId = user.getId();
            System.out.println("✅ [ShareController] 手动验证成功, userId: " + userId);
            UserContext.setUserId(userId);
            return userId;
        } catch (Exception e) {
            System.out.println("❌ [ShareController] 验证 Token 异常: " + e.getMessage());
            return null;
        }
    }

    @PostMapping("/create")
    public Result<ShareRecord> createShare(@RequestBody ShareRequest request, HttpServletRequest req) {
        System.out.println("=== /share/create 请求 ===");

        Long userId = getUserIdFromRequest(req);

        if (userId == null) {
            return Result.error(ResultCode.UNAUTHORIZED);
        }

        Long noteId = request.getNoteId();

        Note note = noteMapper.selectById(noteId);
        if (note == null) {
            return Result.error(ResultCode.NOTE_NOT_FOUND);
        }

        if (!note.getUserId().equals(userId)) {
            System.out.println("⚠️ 权限校验失败: noteUserId=" + note.getUserId() + ", requestUserId=" + userId);
            return Result.error(ResultCode.FORBIDDEN);
        }

        String shareCode = UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        ShareRecord record = new ShareRecord();
        record.setNoteId(noteId);
        record.setUserId(userId);
        record.setShareCode(shareCode);
        record.setPermission(request.getPermission() != null ? request.getPermission() : 1);
        // ✅ 默认改为365天
        record.setExpireTime(request.getExpireDays() != null ?
                LocalDateTime.now().plusDays(request.getExpireDays()) :
                LocalDateTime.now().plusDays(365));
        record.setViewCount(0);
        record.setCreateTime(LocalDateTime.now());

        shareRecordMapper.insert(record);
        return Result.success(record);
    }

    @GetMapping("/community")
    public Result<List<Map<String, Object>>> getCommunityNotes(
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "20") Integer size,
            @RequestParam(required = false) String keyword) {

        System.out.println("=== /share/community 请求 ===");
        System.out.println("page: " + page + ", size: " + size + ", keyword: " + keyword);

        com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<ShareRecord> wrapper =
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();

        wrapper.eq("permission", 1)
                .gt("expire_time", LocalDateTime.now())
                .orderByDesc("create_time");

        List<ShareRecord> records = shareRecordMapper.selectList(wrapper);

        List<Map<String, Object>> result = new ArrayList<>();

        for (ShareRecord record : records) {
            Note note = noteMapper.selectById(record.getNoteId());
            if (note == null) continue;

            if (keyword != null && !keyword.isEmpty()) {
                boolean titleMatch = note.getTitle() != null && note.getTitle().contains(keyword);
                boolean contentMatch = note.getContent() != null && note.getContent().contains(keyword);
                if (!titleMatch && !contentMatch) continue;
            }

            Map<String, Object> item = new HashMap<>();
            item.put("shareId", record.getId());
            item.put("shareCode", record.getShareCode());
            item.put("noteId", note.getId());
            item.put("title", note.getTitle());
            String content = note.getContent();
            if (content != null && content.length() > 200) {
                content = content.substring(0, 200) + "...";
            }
            item.put("content", content);
            item.put("createTime", record.getCreateTime());
            item.put("viewCount", record.getViewCount());

            User author = userMapper.selectById(record.getUserId());
            if (author != null) {
                item.put("authorName", author.getUsername());
                item.put("authorAvatar", author.getUsername().substring(0, 1).toUpperCase());
            } else {
                item.put("authorName", "匿名用户");
                item.put("authorAvatar", "?");
            }

            result.add(item);
        }

        int total = result.size();
        int start = (page - 1) * size;
        int end = Math.min(start + size, total);
        List<Map<String, Object>> pageResult = start < total ? result.subList(start, end) : new ArrayList<>();

        System.out.println("✅ 社区笔记总数: " + total + ", 当前页: " + pageResult.size());

        return Result.success(pageResult);
    }

    @GetMapping("/community/detail/{shareCode}")
    public Result<Note> getCommunityNoteDetail(@PathVariable String shareCode) {
        System.out.println("=== /share/community/detail 请求: " + shareCode + " ===");

        ShareRecord record = shareRecordMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<ShareRecord>()
                        .eq("share_code", shareCode)
                        .eq("permission", 1)
                        .gt("expire_time", LocalDateTime.now())
        );

        if (record == null) {
            return Result.error(ResultCode.SHARE_EXPIRED);
        }

        record.setViewCount(record.getViewCount() + 1);
        shareRecordMapper.updateById(record);

        Note note = noteMapper.selectById(record.getNoteId());
        if (note == null) {
            return Result.error(ResultCode.NOTE_NOT_FOUND);
        }

        User author = userMapper.selectById(note.getUserId());
        if (author != null) {
            note.setAuthor(author.getUsername());
        }

        return Result.success(note);
    }

    @GetMapping("/{code}")
    public Result<Note> getSharedNote(@PathVariable String code) {
        ShareRecord record = shareRecordMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<ShareRecord>()
                        .eq("share_code", code)
                        .gt("expire_time", LocalDateTime.now())
        );

        if (record == null) {
            return Result.error(ResultCode.SHARE_EXPIRED);
        }

        record.setViewCount(record.getViewCount() + 1);
        shareRecordMapper.updateById(record);

        Note note = noteMapper.selectById(record.getNoteId());
        if (note == null) {
            return Result.error(ResultCode.NOTE_NOT_FOUND);
        }

        User author = userMapper.selectById(note.getUserId());
        if (author != null) {
            note.setAuthor(author.getUsername());
        }

        return Result.success(note);
    }

    @GetMapping("/my-list")
    public Result<List<Map<String, Object>>> getMyShares(HttpServletRequest req) {
        System.out.println("=== /share/my-list 请求 ===");

        Long userId = getUserIdFromRequest(req);

        if (userId == null) {
            System.out.println("❌ [ShareController] userId 为 null，返回 401");
            return Result.error(ResultCode.UNAUTHORIZED);
        }

        List<ShareRecord> records = shareRecordMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<ShareRecord>()
                        .eq("user_id", userId)
                        .orderByDesc("create_time")
        );

        List<Map<String, Object>> result = new ArrayList<>();
        for (ShareRecord record : records) {
            Map<String, Object> item = new HashMap<>();
            item.put("id", record.getId());
            item.put("shareCode", record.getShareCode());
            item.put("permission", record.getPermission());
            item.put("expireTime", record.getExpireTime());
            item.put("viewCount", record.getViewCount());
            item.put("createTime", record.getCreateTime());

            Note note = noteMapper.selectById(record.getNoteId());
            item.put("noteTitle", note != null ? note.getTitle() : "已删除的笔记");
            item.put("noteId", record.getNoteId());

            result.add(item);
        }
        return Result.success(result);
    }

    /**
     * ✅ 修改：更新权限时同时更新过期时间
     */
    @PostMapping("/update-permission")
    public Result<String> updatePermission(@RequestBody Map<String, Object> request, HttpServletRequest req) {
        Long shareId = Long.valueOf(request.get("shareId").toString());
        Integer permission = Integer.valueOf(request.get("permission").toString());
        Long userId = getUserIdFromRequest(req);

        if (userId == null) {
            return Result.error(ResultCode.UNAUTHORIZED);
        }

        ShareRecord record = shareRecordMapper.selectById(shareId);
        if (record == null) {
            return Result.error(404, "分享不存在");
        }
        if (!record.getUserId().equals(userId)) {
            return Result.error(ResultCode.FORBIDDEN);
        }

        record.setPermission(permission);

        // ✅ 新增：如果传了 expireDays，则更新过期时间
        Object expireDaysObj = request.get("expireDays");
        if (expireDaysObj != null) {
            try {
                Integer expireDays = Integer.valueOf(expireDaysObj.toString());
                record.setExpireTime(LocalDateTime.now().plusDays(expireDays));
                System.out.println("✅ 更新过期时间: " + record.getExpireTime());
            } catch (NumberFormatException e) {
                System.out.println("⚠️ expireDays 格式错误: " + expireDaysObj);
            }
        }

        shareRecordMapper.updateById(record);
        return Result.success("权限已更新");
    }

    @DeleteMapping("/{id}")
    public Result<String> deleteShare(@PathVariable Long id, HttpServletRequest req) {
        Long userId = getUserIdFromRequest(req);

        if (userId == null) {
            return Result.error(ResultCode.UNAUTHORIZED);
        }

        ShareRecord record = shareRecordMapper.selectById(id);
        if (record == null) {
            return Result.error(404, "分享不存在");
        }
        if (!record.getUserId().equals(userId)) {
            return Result.error(ResultCode.FORBIDDEN);
        }
        shareRecordMapper.deleteById(id);
        return Result.success("已取消分享");
    }

    public static class ShareRequest {
        private Long noteId;
        private Integer permission;
        private Integer expireDays;

        public Long getNoteId() { return noteId; }
        public void setNoteId(Long noteId) { this.noteId = noteId; }
        public Integer getPermission() { return permission; }
        public void setPermission(Integer permission) { this.permission = permission; }
        public Integer getExpireDays() { return expireDays; }
        public void setExpireDays(Integer expireDays) { this.expireDays = expireDays; }
    }
}