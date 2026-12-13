package com.example.notehelper.controller;

import cn.hutool.captcha.CaptchaUtil;
import cn.hutool.captcha.LineCaptcha;
import com.example.notehelper.common.Result;
import com.example.notehelper.common.ResultCode;
import com.example.notehelper.entity.LoginLog;
import com.example.notehelper.entity.User;
import com.example.notehelper.mapper.LoginLogMapper;
import com.example.notehelper.mapper.UserMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;
import jakarta.servlet.http.HttpServletRequest;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@RestController
@RequestMapping("/user")
public class UserController {

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private LoginLogMapper loginLogMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Value("${wx.appid}")
    private String wxAppId;

    @Value("${wx.secret}")
    private String wxSecret;

    // 用于存放验证码的本地缓存，Key 为 UUID，Value 为验证码文本
    private static final Map<String, String> CAPTCHA_CACHE = new ConcurrentHashMap<>();

    // ✅ 核心修复：必须加上 http://localhost:8080 完整前缀
    private static final String DEFAULT_AVATAR = "http://localhost:8080/uploads/default-avatar.png";

    // ========== 0. 获取图形验证码 ==========
    @GetMapping("/captcha")
    public Result<Map<String, String>> getCaptcha() {
        LineCaptcha lineCaptcha = CaptchaUtil.createLineCaptcha(120, 40, 4, 20);
        String uuid = UUID.randomUUID().toString();
        CAPTCHA_CACHE.put(uuid, lineCaptcha.getCode());
        String base64Image = "data:image/png;base64," + lineCaptcha.getImageBase64();
        Map<String, String> data = new HashMap<>();
        data.put("image", base64Image);
        data.put("uuid", uuid);
        return Result.success(data);
    }

    // ========== 1. 普通登录 ==========
    @PostMapping("/login")
    public Result<Map<String, Object>> login(@RequestBody Map<String, String> request) {
        String username = request.get("username");
        String password = request.get("password");

        if (username == null || password == null) {
            return Result.paramError("用户名和密码不能为空");
        }

        username = username.trim();

        User user = userMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<User>()
                        .eq("username", username)
        );

        if (user == null) return Result.error(ResultCode.USER_NOT_FOUND);
        if (!passwordEncoder.matches(password, user.getPassword())) return Result.error(ResultCode.PASSWORD_ERROR);
        if (user.getStatus() != 1) return Result.error(400, "账号已被禁用");

        return getLoginResult(user);
    }

    // ========== 2. 普通注册 ==========
    @PostMapping("/register")
    public Result<Map<String, Object>> register(@RequestBody Map<String, String> request) {
        String username = request.get("username");
        String password = request.get("password");
        String captcha = request.get("captcha");
        String uuid = request.get("uuid");

        if (username == null || password == null || captcha == null || uuid == null) {
            return Result.paramError("用户名、密码或验证码不能为空");
        }

        String realCaptcha = CAPTCHA_CACHE.get(uuid);
        CAPTCHA_CACHE.remove(uuid);

        if (realCaptcha == null || !realCaptcha.equalsIgnoreCase(captcha.trim())) {
            return Result.paramError("验证码错误或已过期，请重试");
        }

        username = username.trim();

        if (!username.matches("^[\\u4e00-\\u9fa5a-zA-Z0-9_]{2,15}$")) {
            return Result.paramError("用户名必须是2-15位中文、字母、数字或下划线");
        }

        if (!password.matches("^(?=.*[A-Za-z])(?=.*\\d)[A-Za-z\\d]{8,}$")) {
            return Result.paramError("密码至少8位，且必须包含字母和数字");
        }

        Long count = userMapper.selectCount(new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<User>().eq("username", username));
        if (count > 0) return Result.error(ResultCode.USER_EXISTS);

        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(password));
        user.setRole(0);
        user.setStatus(1);
        user.setAvatar(DEFAULT_AVATAR); // ✅ 分配完整网络路径的默认头像
        user.setCreateTime(LocalDateTime.now());
        userMapper.insert(user);

        Map<String, Object> data = new HashMap<>();
        data.put("userId", user.getId());
        data.put("username", user.getUsername());
        return Result.success("注册成功", data);
    }

    // ========== 3. 微信快捷登录 ==========
    @PostMapping("/wxlogin")
    public Result<Map<String, Object>> wxLogin(@RequestBody Map<String, String> request) {
        String code = request.get("code");
        if (code == null || code.isEmpty()) return Result.paramError("缺少微信授权code");

        try {
            RestTemplate restTemplate = new RestTemplate();
            String url = "https://api.weixin.qq.com/sns/jscode2session?appid=" + wxAppId + "&secret=" + wxSecret + "&js_code=" + code + "&grant_type=authorization_code";
            String responseStr = restTemplate.getForObject(url, String.class);
            Map<String, Object> res = new com.fasterxml.jackson.databind.ObjectMapper().readValue(responseStr, Map.class);

            if (res.containsKey("errcode") && (Integer) res.get("errcode") != 0) return Result.error("微信登录失败: " + res.get("errmsg"));
            String openid = (String) res.get("openid");
            if (openid == null || openid.isEmpty()) return Result.error("未能获取到openid");

            User user = userMapper.selectOne(new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<User>().eq("username", "wx_" + openid));
            if (user == null) {
                user = new User();
                user.setUsername("wx_" + openid);
                user.setPassword(passwordEncoder.encode("wx_123456"));
                user.setRole(0);
                user.setStatus(1);
                user.setAvatar(DEFAULT_AVATAR); // ✅ 微信新用户默认头像
                user.setCreateTime(LocalDateTime.now());
                userMapper.insert(user);
            }
            if (user.getStatus() != 1) return Result.error(400, "账号已被禁用");
            return getLoginResult(user);
        } catch (Exception e) {
            e.printStackTrace();
            return Result.error("微信登录异常: " + e.getMessage());
        }
    }

    // ========== 4. 更新用户资料 ==========
    @PostMapping("/updateInfo")
    public Result<String> updateInfo(@RequestBody Map<String, String> request, HttpServletRequest httpRequest) {
        Long userId = (Long) httpRequest.getAttribute("userId");
        if (userId == null) return Result.error(401, "用户未登录");

        String avatar = request.get("avatar");
        String nickname = request.get("nickname");

        User user = userMapper.selectById(userId);
        if (user == null) return Result.error("用户不存在");

        if (avatar != null && !avatar.isEmpty()) user.setAvatar(avatar);
        if (nickname != null && !nickname.isEmpty()) user.setUsername(nickname);

        userMapper.updateById(user);
        return Result.success("资料更新成功");
    }

    // ========== 5. 修改密码 ==========
    @PostMapping("/updatePassword")
    public Result<String> updatePassword(@RequestBody Map<String, String> request, HttpServletRequest httpRequest) {
        Long userId = (Long) httpRequest.getAttribute("userId");
        if (userId == null) return Result.error(401, "用户未登录");

        String oldPassword = request.get("oldPassword");
        String newPassword = request.get("newPassword");

        if (oldPassword == null || newPassword == null) return Result.paramError("密码不能为空");
        if (!newPassword.matches("^(?=.*[A-Za-z])(?=.*\\d)[A-Za-z\\d]{8,}$")) return Result.paramError("新密码需至少8位字母加数字");

        User user = userMapper.selectById(userId);
        if (!passwordEncoder.matches(oldPassword, user.getPassword())) return Result.error("原密码错误");

        user.setPassword(passwordEncoder.encode(newPassword));
        userMapper.updateById(user);
        return Result.success("密码修改成功");
    }

    // ========== 6. 获取当前登录用户信息 ==========
    @GetMapping("/info")
    public Result<User> getUserInfo(HttpServletRequest httpRequest) {
        Long userId = (Long) httpRequest.getAttribute("userId");
        if (userId == null) return Result.error(401, "用户未登录");

        User user = userMapper.selectById(userId);
        if (user == null) return Result.error("用户不存在");

        user.setPassword(null);
        return Result.success(user);
    }

    // ========== 工具方法：签发 Token ==========
    private Result<Map<String, Object>> getLoginResult(User user) {
        String token = UUID.randomUUID().toString();
        LoginLog log = new LoginLog();
        log.setUserId(user.getId());
        log.setToken(token);
        log.setLoginTime(LocalDateTime.now());
        log.setExpireTime(LocalDateTime.now().plusDays(7));
        loginLogMapper.insert(log);

        user.setLastLoginTime(LocalDateTime.now());
        userMapper.updateById(user);

        Map<String, Object> data = new HashMap<>();
        data.put("token", token);
        data.put("userId", user.getId());
        data.put("username", user.getUsername());
        data.put("role", user.getRole());
        data.put("avatar", user.getAvatar());
        return Result.success(data);
    }
}