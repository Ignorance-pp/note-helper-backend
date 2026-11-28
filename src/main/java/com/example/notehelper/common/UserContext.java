package com.example.notehelper.common;

/**
 * 用户上下文 - 使用 ThreadLocal 存储当前请求的用户ID
 * 在同一个线程（同一个请求）中，任何地方都可以获取当前用户信息
 */
public class UserContext {

    private static final ThreadLocal<Long> USER_ID_HOLDER = new ThreadLocal<>();
    private static final ThreadLocal<Integer> USER_ROLE_HOLDER = new ThreadLocal<>();

    /**
     * 设置当前用户ID
     */
    public static void setUserId(Long userId) {
        USER_ID_HOLDER.set(userId);
    }

    /**
     * 获取当前用户ID
     */
    public static Long getUserId() {
        return USER_ID_HOLDER.get();
    }

    /**
     * 设置当前用户角色
     */
    public static void setUserRole(Integer role) {
        USER_ROLE_HOLDER.set(role);
    }

    /**
     * 获取当前用户角色
     */
    public static Integer getUserRole() {
        return USER_ROLE_HOLDER.get();
    }

    /**
     * 清除所有数据（每个请求结束后调用）
     */
    public static void clear() {
        USER_ID_HOLDER.remove();
        USER_ROLE_HOLDER.remove();
    }

    /**
     * 检查是否已登录
     */
    public static boolean isLoggedIn() {
        return USER_ID_HOLDER.get() != null;
    }
}