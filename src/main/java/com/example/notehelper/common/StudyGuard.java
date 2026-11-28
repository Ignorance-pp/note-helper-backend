package com.example.notehelper.common;

import java.util.Arrays;
import java.util.List;

public class StudyGuard {

    // 强拦截词（命中即拒绝，几乎不可能是学习问题）
    private static final List<String> HARD_BLOCK = Arrays.asList(
            "天气", "气温", "下雨", "下雪",
            "笑话", "段子", "讲个故事", "聊聊天", "闲聊",
            "唱歌", "唱一首", "写诗", "作诗", "写首歌",
            "打游戏", "游戏推荐", "贪吃蛇", "王者", "吃鸡", "怎么玩", "攻略", "游戏怎么", // 增加具体游戏
            "吃了吗", "吃啥", "今天几号", "今天星期", "现在几点",
            "你是谁", "你叫什么", "你是什么", "你有女朋友"
    );

    // 白名单：若问题命中这些词，即使命中强拦截也放行
    private static final List<String> SOFT_WHITELIST = Arrays.asList(
            "学习", "笔记", "课程", "考试", "作业", "知识点",
            "公式", "定理", "函数", "积分", "程序", "代码",
            "英语", "数学", "物理", "化学", "历史", "地理", "专业", "编程" // 增加了"编程"
    );

    public static boolean shouldReject(String question) {
        if (question == null || question.trim().isEmpty()) {
            return false;
        }
        String q = question.trim();

        // 1. 白名单优先：包含学习相关词，放行
        for (String w : SOFT_WHITELIST) {
            if (q.contains(w)) {
                return false;
            }
        }

        // 2. 强拦截词：命中即拒绝
        for (String w : HARD_BLOCK) {
            if (q.contains(w)) {
                return true;
            }
        }
        return false;
    }

    public static String rejectMessage() {
        return "抱歉，我只能协助您处理与学习笔记相关的问题。";
    }
}