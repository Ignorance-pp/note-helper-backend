package com.example.notehelper.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.example.notehelper.entity.ShareRecord;
import com.example.notehelper.mapper.ShareRecordMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class ShareService {

    @Autowired
    private ShareRecordMapper shareRecordMapper;

    public ShareRecord getByShareCode(String shareCode) {
        return shareRecordMapper.selectOne(
                new QueryWrapper<ShareRecord>().eq("share_code", shareCode)
        );
    }

    public ShareRecord getById(Long id) {
        return shareRecordMapper.selectById(id);
    }

    public void incrLike(Long shareId, boolean liked) {
        if (shareId == null) return;
        ShareRecord record = shareRecordMapper.selectById(shareId);
        if (record == null) return;
        int count = record.getLikeCount() == null ? 0 : record.getLikeCount();
        count = liked ? count + 1 : Math.max(0, count - 1);
        record.setLikeCount(count);
        shareRecordMapper.updateById(record);
    }

    public void setLikeCount(Long shareId, int count) {
        if (shareId == null) return;
        ShareRecord record = shareRecordMapper.selectById(shareId);
        if (record == null) return;
        record.setLikeCount(Math.max(0, count));
        shareRecordMapper.updateById(record);
    }

    public void incrFavorite(Long shareId, boolean favorited) {
        if (shareId == null) return;
        ShareRecord record = shareRecordMapper.selectById(shareId);
        if (record == null) return;
        int count = record.getFavoriteCount() == null ? 0 : record.getFavoriteCount();
        count = favorited ? count + 1 : Math.max(0, count - 1);
        record.setFavoriteCount(count);
        shareRecordMapper.updateById(record);
    }

    public void setFavoriteCount(Long shareId, int count) {
        if (shareId == null) return;
        ShareRecord record = shareRecordMapper.selectById(shareId);
        if (record == null) return;
        record.setFavoriteCount(Math.max(0, count));
        shareRecordMapper.updateById(record);
    }

    public void incrComment(Long shareId, boolean add) {
        if (shareId == null) return;
        ShareRecord record = shareRecordMapper.selectById(shareId);
        if (record == null) return;
        int count = record.getCommentCount() == null ? 0 : record.getCommentCount();
        count = add ? count + 1 : Math.max(0, count - 1);
        record.setCommentCount(count);
        shareRecordMapper.updateById(record);
    }

    public void setCommentCount(Long shareId, int count) {
        if (shareId == null) return;
        ShareRecord record = shareRecordMapper.selectById(shareId);
        if (record == null) return;
        record.setCommentCount(Math.max(0, count));
        shareRecordMapper.updateById(record);
    }
}