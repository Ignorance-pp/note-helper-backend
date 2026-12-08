package com.example.notehelper.controller;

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

@RestController
@RequestMapping("/user")
public class UserController {

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private LoginLogMapper loginLogMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    // ✅ 新增：注入微信配置参数（需要在 application.properties 中配置）
    @Value("${wx.appid}")
    private String wxAppId;

    @Value("${wx.secret}")
    private String wxSecret;

    // ========== 1. 普通登录 ==========
    @PostMapping("/login")
    public Result<Map<String, Object>> login(@RequestBody Map<String, String> request) {
        String username = request.get("username");
        String password = request.get("password");

        if (username == null || password == null) {
            return Result.paramError("用户名和密码不能为空");
        }

        User user = userMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<User>()
                        .eq("username", username)
        );

        if (user == null) {
            return Result.error(ResultCode.USER_NOT_FOUND);
        }

        if (!passwordEncoder.matches(password, user.getPassword())) {
            return Result.error(ResultCode.PASSWORD_ERROR);
        }

        if (user.getStatus() != 1) {
            return Result.error(400, "账号已被禁用");
        }

        // ✅ 将签发 Token 的重复代码抽离成了 getLoginResult 方法，下面会调用
        return getLoginResult(user);
    }

    // ========== 2. 普通注册 (✅ 增加了正则校验，修复了注册即禁用的Bug) ==========
    @PostMapping("/register")
    public Result<Map<String, Object>> register(@RequestBody Map<String, String> request) {
        String username = request.get("username");
        String password = request.get("password");

        if (username == null || password == null || username.trim().isEmpty() || password.trim().isEmpty()) {
            return Result.paramError("用户名或密码不能为空");
        }
        username = username.trim();

        // ✅ 升级：用户名正则校验（4-20位，字母、数字、下划线）
        if (!username.matches("^[a-zA-Z0-9_]{4,20}$")) {
            return Result.paramError("用户名必须是4-20位字母、数字或下划线");
        }

        // ✅ 升级：密码正则校验（至少8位，必须包含字母和数字）
        if (!password.matches("^(?=.*[A-Za-z])(?=.*\\d)[A-Za-z\\d]{8,}$")) {
            return Result.paramError("密码至少8位，且必须包含字母和数字");
        }

        Long count = userMapper.selectCount(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<User>()
                        .eq("username", username)
        );
        if (count > 0) {
            return Result.error(ResultCode.USER_EXISTS);
        }

        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(password));
        user.setRole(0);
        // ✅ 修复：原来你写的是 0（禁用状态），导致注册完登录不了，现在改为 1（正常状态）
        user.setStatus(1);
        user.setCreateTime(LocalDateTime.now());
        userMapper.insert(user);

        Map<String, Object> data = new HashMap<>();
        data.put("userId", user.getId());
        data.put("username", user.getUsername());

        return Result.success("注册成功", data);
    }

    // ========== 3. 微信快捷登录 (✅ 修复了解析异常) ==========
    @PostMapping("/wxlogin")
    public Result<Map<String, Object>> wxLogin(@RequestBody Map<String, String> request) {
        String code = request.get("code");
        if (code == null || code.isEmpty()) {
            return Result.paramError("缺少微信授权code");
        }

        try {
            // 请求微信官方接口
            RestTemplate restTemplate = new RestTemplate();
            String url = "https://api.weixin.qq.com/sns/jscode2session?appid=" + wxAppId
                    + "&secret=" + wxSecret + "&js_code=" + code + "&grant_type=authorization_code";

            // ✅ 修复核心：先用 String 接收，防止微信返回 text/plain 导致解析报错
            String responseStr = restTemplate.getForObject(url, String.class);
            System.out.println("微信接口返回原始数据: " + responseStr); // 方便调试看错误信息

            // 手动将 JSON 字符串解析为 Map
            com.fasterxml.jackson.databind.ObjectMapper objectMapper = new com.fasterxml.jackson.databind.ObjectMapper();
            Map<String, Object> res = objectMapper.readValue(responseStr, Map.class);

            // 判断微信是否返回了错误码
            if (res.containsKey("errcode") && (Integer) res.get("errcode") != 0) {
                return Result.error("微信登录失败: " + res.get("errmsg"));
            }

            String openid = (String) res.get("openid");
            if (openid == null || openid.isEmpty()) {
                return Result.error("未能获取到 openid，请检查 AppID 和 Secret 是否正确");
            }

            // 查库看这个微信号是否注册过 (用 wx_openid 作为用户名)
            User user = userMapper.selectOne(
                    new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<User>()
                            .eq("username", "wx_" + openid)
            );

            // 如果是新用户，自动帮他建号
            if (user == null) {
                user = new User();
                user.setUsername("wx_" + openid);
                user.setPassword(passwordEncoder.encode("wx_123456")); // 随机默认密码
                user.setRole(0);
                user.setStatus(1);
                user.setCreateTime(LocalDateTime.now());
                userMapper.insert(user);
            }

            if (user.getStatus() != 1) {
                return Result.error(400, "账号已被禁用");
            }

            return getLoginResult(user);

        } catch (Exception e) {
            e.printStackTrace();
            return Result.error("微信登录异常: " + e.getMessage());
        }
    }
    // ========== 工具方法：统一签发 Token ==========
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

        return Result.success(data);
    }
    // ========== 4. 更新用户资料（头像/昵称） ==========
    @PostMapping("/updateInfo")
    public Result<String> updateInfo(@RequestBody Map<String, String> request,
                                     jakarta.servlet.http.HttpServletRequest httpRequest) { // ✅ 直接在这里用全限定名，防止忘记导包
        Long userId = (Long) httpRequest.getAttribute("userId");
        if (userId == null) return Result.error(401, "用户未登录");

        String avatar = request.get("avatar");
        String nickname = request.get("nickname");

        User user = userMapper.selectById(userId);
        if (user == null) return Result.error("用户不存在");

        if (avatar != null && !avatar.isEmpty()) {
            user.setAvatar(avatar); // 更新头像链接
        }
        if (nickname != null && !nickname.isEmpty()) {
            user.setUsername(nickname); // 更新用户名（如果是微信昵称）
        }

        userMapper.updateById(user);
        return Result.success("资料更新成功");
    }
}