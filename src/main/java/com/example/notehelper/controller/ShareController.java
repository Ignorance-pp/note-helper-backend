package com.example.notehelper.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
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
import com.example.notehelper.service.ShareService;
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
    private ShareService shareService;

    @Autowired
    private NoteMapper noteMapper;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private LoginLogMapper loginLogMapper;

    // 本地内存兜底存讨论，若你有 share_comment 表可替换为数据库
    private static final Map<Long, List<Map<String, Object>>> COMMENT_STORE = new HashMap<>();

    private Long getUserIdFromRequest(HttpServletRequest request) {
        Long userId = UserContext.getUserId();
        if (userId != null) return userId;

        String token = request.getHeader("Authorization");
        if (token == null || token.isEmpty()) return null;
        if (token.startsWith("Bearer ")) token = token.substring(7);

        try {
            LoginLog loginLog = loginLogMapper.selectOne(
                    new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<LoginLog>()
                            .eq("token", token)
                            .gt("expire_time", LocalDateTime.now())
            );
            if (loginLog == null) return null;

            User user = userMapper.selectById(loginLog.getUserId());
            if (user == null || user.getStatus() != 1) return null;

            UserContext.setUserId(user.getId());
            return user.getId();
        } catch (Exception e) {
            return null;
        }
    }

    private int safeInt(Integer v) {
        return v == null ? 0 : v;
    }

    @PostMapping("/create")
    public Result<ShareRecord> createShare(@RequestBody ShareRequest request, HttpServletRequest req) {
        Long userId = getUserIdFromRequest(req);
        if (userId == null) return Result.error(ResultCode.UNAUTHORIZED);

        Long noteId = request.getNoteId();
        Note note = noteMapper.selectById(noteId);
        if (note == null) return Result.error(ResultCode.NOTE_NOT_FOUND);
        if (!note.getUserId().equals(userId)) return Result.error(ResultCode.FORBIDDEN);

        String shareCode = UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        ShareRecord record = new ShareRecord();
        record.setNoteId(noteId);
        record.setUserId(userId);
        record.setShareCode(shareCode);
        record.setPermission(request.getPermission() != null ? request.getPermission() : 1);
        record.setExpireTime(request.getExpireDays() != null
                ? LocalDateTime.now().plusDays(request.getExpireDays())
                : LocalDateTime.now().plusDays(365));
        record.setViewCount(0);
        record.setLikeCount(0);
        record.setFavoriteCount(0);
        record.setCommentCount(0);
        record.setCreateTime(LocalDateTime.now());

        shareRecordMapper.insert(record);
        return Result.success(record);
    }

    @GetMapping("/community")
    public Result<List<Map<String, Object>>> getCommunityNotes(
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "20") Integer size,
            @RequestParam(required = false) String keyword) {

        QueryWrapper<ShareRecord> wrapper = new QueryWrapper<>();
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
            item.put("viewCount", safeInt(record.getViewCount()));
            item.put("likeCount", safeInt(record.getLikeCount()));
            item.put("favoriteCount", safeInt(record.getFavoriteCount()));
            item.put("commentCount", safeInt(record.getCommentCount()));
            item.put("liked", false);
            item.put("favorited", false);

            User author = userMapper.selectById(record.getUserId());
            if (author != null) {
                item.put("authorId", author.getId());
                item.put("authorName", author.getUsername());
                String avatar = author.getAvatar();
                if (avatar != null && avatar.startsWith("http")) {
                    item.put("authorAvatar", avatar);
                } else {
                    item.put("authorAvatar", author.getUsername() != null
                            ? author.getUsername().substring(0, 1).toUpperCase()
                            : "?");
                }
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
        return Result.success(pageResult);
    }

    @GetMapping("/community/detail/{shareCode}")
    public Result<Note> getCommunityNoteDetail(@PathVariable String shareCode) {
        ShareRecord record = shareRecordMapper.selectOne(
                new QueryWrapper<ShareRecord>()
                        .eq("share_code", shareCode)
                        .eq("permission", 1)
                        .gt("expire_time", LocalDateTime.now())
        );
        if (record == null) return Result.error(ResultCode.SHARE_EXPIRED);

        record.setViewCount(safeInt(record.getViewCount()) + 1);
        shareRecordMapper.updateById(record);

        Note note = noteMapper.selectById(record.getNoteId());
        if (note == null) return Result.error(ResultCode.NOTE_NOT_FOUND);

        User author = userMapper.selectById(note.getUserId());
        if (author != null) note.setAuthor(author.getUsername());
        return Result.success(note);
    }

    @GetMapping("/{code}")
    public Result<Map<String, Object>> getSharedNote(@PathVariable String code) {
        ShareRecord record = shareRecordMapper.selectOne(
                new QueryWrapper<ShareRecord>()
                        .eq("share_code", code)
                        .gt("expire_time", LocalDateTime.now())
        );
        if (record == null) return Result.error(ResultCode.SHARE_EXPIRED);

        record.setViewCount(safeInt(record.getViewCount()) + 1);
        shareRecordMapper.updateById(record);

        Note note = noteMapper.selectById(record.getNoteId());
        if (note == null) return Result.error(ResultCode.NOTE_NOT_FOUND);

        User author = userMapper.selectById(note.getUserId());

        Map<String, Object> data = new HashMap<>();
        data.put("shareId", record.getId());
        data.put("shareCode", record.getShareCode());
        data.put("noteId", note.getId());
        data.put("title", note.getTitle());
        data.put("content", note.getContent());
        data.put("createTime", record.getCreateTime());
        data.put("viewCount", safeInt(record.getViewCount()));
        data.put("likeCount", safeInt(record.getLikeCount()));
        data.put("favoriteCount", safeInt(record.getFavoriteCount()));
        data.put("commentCount", safeInt(record.getCommentCount()));
        data.put("liked", false);
        data.put("favorited", false);

        if (author != null) {
            data.put("authorId", author.getId());
            data.put("author", author.getUsername());
            data.put("authorName", author.getUsername());
            String avatar = author.getAvatar();
            if (avatar != null && avatar.startsWith("http")) {
                data.put("authorAvatar", avatar);
            } else {
                data.put("authorAvatar", author.getUsername() != null
                        ? author.getUsername().substring(0, 1).toUpperCase()
                        : "?");
            }
        } else {
            data.put("author", "匿名用户");
        }

        return Result.success(data);
    }

    @GetMapping("/my-list")
    public Result<List<Map<String, Object>>> getMyShares(HttpServletRequest req) {
        Long userId = getUserIdFromRequest(req);
        if (userId == null) return Result.error(ResultCode.UNAUTHORIZED);

        List<ShareRecord> records = shareRecordMapper.selectList(
                new QueryWrapper<ShareRecord>()
                        .eq("user_id", userId)
                        .orderByDesc("create_time")
        );

        List<Map<String, Object>> result = new ArrayList<>();
        for (ShareRecord record : records) {
            Map<String, Object> item = new HashMap<>();
            item.put("id", record.getId());
            item.put("shareId", record.getId());
            item.put("shareCode", record.getShareCode());
            item.put("permission", record.getPermission());
            item.put("expireTime", record.getExpireTime());
            item.put("viewCount", safeInt(record.getViewCount()));
            item.put("likeCount", safeInt(record.getLikeCount()));
            item.put("favoriteCount", safeInt(record.getFavoriteCount()));
            item.put("commentCount", safeInt(record.getCommentCount()));
            item.put("createTime", record.getCreateTime());

            Note note = noteMapper.selectById(record.getNoteId());
            item.put("noteTitle", note != null ? note.getTitle() : "已删除的笔记");
            item.put("noteId", record.getNoteId());

            result.add(item);
        }
        return Result.success(result);
    }

    @PostMapping("/update-permission")
    public Result<String> updatePermission(@RequestBody Map<String, Object> request, HttpServletRequest req) {
        Long shareId = Long.valueOf(request.get("shareId").toString());
        Integer permission = Integer.valueOf(request.get("permission").toString());
        Long userId = getUserIdFromRequest(req);
        if (userId == null) return Result.error(ResultCode.UNAUTHORIZED);

        ShareRecord record = shareRecordMapper.selectById(shareId);
        if (record == null) return Result.error(404, "分享不存在");
        if (!record.getUserId().equals(userId)) return Result.error(ResultCode.FORBIDDEN);

        record.setPermission(permission);

        Object expireDaysObj = request.get("expireDays");
        if (expireDaysObj != null) {
            try {
                Integer expireDays = Integer.valueOf(expireDaysObj.toString());
                record.setExpireTime(LocalDateTime.now().plusDays(expireDays));
            } catch (NumberFormatException ignored) {}
        }

        shareRecordMapper.updateById(record);
        return Result.success("权限已更新");
    }

    @DeleteMapping("/{id}")
    public Result<String> deleteShare(@PathVariable Long id, HttpServletRequest req) {
        Long userId = getUserIdFromRequest(req);
        if (userId == null) return Result.error(ResultCode.UNAUTHORIZED);

        ShareRecord record = shareRecordMapper.selectById(id);
        if (record == null) return Result.error(404, "分享不存在");
        if (!record.getUserId().equals(userId)) return Result.error(ResultCode.FORBIDDEN);

        shareRecordMapper.deleteById(id);
        COMMENT_STORE.remove(id);
        return Result.success("已取消分享");
    }

    // ===== 点赞 =====
    @PostMapping("/like")
    public Result<Map<String, Object>> toggleLike(@RequestBody Map<String, Object> body) {
        Long shareId = body.get("shareId") != null ? Long.valueOf(body.get("shareId").toString()) : null;
        Integer like = body.get("like") != null ? Integer.valueOf(body.get("like").toString()) : 1;

        if (shareId == null) return Result.error(400, "shareId 不能为空");

        ShareRecord record = shareRecordMapper.selectById(shareId);
        if (record == null) {
            record = shareRecordMapper.selectOne(new QueryWrapper<ShareRecord>().eq("share_code", shareId.toString()));
        }
        if (record == null) return Result.error(404, "分享不存在");

        shareService.incrLike(record.getId(), like == 1);

        ShareRecord updated = shareRecordMapper.selectById(record.getId());
        Map<String, Object> data = new HashMap<>();
        data.put("shareId", updated.getId());
        data.put("likeCount", safeInt(updated.getLikeCount()));
        data.put("liked", like == 1);
        return Result.success(data);
    }

    // ===== 收藏 =====
    @PostMapping("/favorite")
    public Result<Map<String, Object>> toggleFavorite(@RequestBody Map<String, Object> body) {
        Long shareId = body.get("shareId") != null ? Long.valueOf(body.get("shareId").toString()) : null;
        Integer favorite = body.get("favorite") != null ? Integer.valueOf(body.get("favorite").toString()) : 1;

        if (shareId == null) return Result.error(400, "shareId 不能为空");

        ShareRecord record = shareRecordMapper.selectById(shareId);
        if (record == null) {
            record = shareRecordMapper.selectOne(new QueryWrapper<ShareRecord>().eq("share_code", shareId.toString()));
        }
        if (record == null) return Result.error(404, "分享不存在");

        shareService.incrFavorite(record.getId(), favorite == 1);

        ShareRecord updated = shareRecordMapper.selectById(record.getId());
        Map<String, Object> data = new HashMap<>();
        data.put("shareId", updated.getId());
        data.put("favoriteCount", safeInt(updated.getFavoriteCount()));
        data.put("favorited", favorite == 1);
        return Result.success(data);
    }

    // ===== 讨论列表 =====
    @GetMapping("/comment/list")
    public Result<List<Map<String, Object>>> listComments(@RequestParam String shareCode) {
        ShareRecord record = shareRecordMapper.selectOne(
                new QueryWrapper<ShareRecord>().eq("share_code", shareCode)
        );
        if (record == null) return Result.success(new ArrayList<>());

        List<Map<String, Object>> list = COMMENT_STORE.getOrDefault(record.getId(), new ArrayList<>());
        return Result.success(list);
    }

    // ===== 新增讨论 =====
    @PostMapping("/comment/add")
    public Result<Map<String, Object>> addComment(@RequestBody Map<String, Object> body, HttpServletRequest req) {
        String shareCode = body.get("shareCode") != null ? body.get("shareCode").toString() : null;
        String content = body.get("content") != null ? body.get("content").toString().trim() : "";

        if (shareCode == null || content.isEmpty()) {
            return Result.error(400, "参数错误");
        }

        ShareRecord record = shareRecordMapper.selectOne(
                new QueryWrapper<ShareRecord>().eq("share_code", shareCode)
        );
        if (record == null) return Result.error(404, "分享不存在");

        Long userId = getUserIdFromRequest(req);
        User user = userId != null ? userMapper.selectById(userId) : null;
        String authorName = user != null ? user.getUsername() : "匿名用户";

        Map<String, Object> comment = new HashMap<>();
        comment.put("id", System.currentTimeMillis());
        comment.put("content", content);
        comment.put("authorName", authorName);
        comment.put("userId", userId);
        comment.put("createTime", LocalDateTime.now().toString());

        COMMENT_STORE.computeIfAbsent(record.getId(), k -> new ArrayList<>()).add(comment);

        record.setCommentCount(safeInt(record.getCommentCount()) + 1);
        shareRecordMapper.updateById(record);

        return Result.success(comment);
    }

    // ===== 删除讨论 =====
    @PostMapping("/comment/delete")
    public Result<String> deleteComment(@RequestBody Map<String, Object> body) {
        String shareCode = body.get("shareCode") != null ? body.get("shareCode").toString() : null;
        String commentId = body.get("commentId") != null ? body.get("commentId").toString() : null;

        if (shareCode == null || commentId == null) {
            return Result.error(400, "参数错误");
        }

        ShareRecord record = shareRecordMapper.selectOne(
                new QueryWrapper<ShareRecord>().eq("share_code", shareCode)
        );
        if (record == null) return Result.error(404, "分享不存在");

        List<Map<String, Object>> list = COMMENT_STORE.get(record.getId());
        if (list != null) {
            list.removeIf(c -> String.valueOf(c.get("id")).equals(commentId));
            record.setCommentCount(list.size());
            shareRecordMapper.updateById(record);
        }

        return Result.success("已删除");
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