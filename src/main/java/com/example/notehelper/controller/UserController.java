package com.example.notehelper.controller;

import com.example.notehelper.common.Result;
import com.example.notehelper.common.ResultCode;
import com.example.notehelper.entity.LoginLog;
import com.example.notehelper.entity.User;
import com.example.notehelper.mapper.LoginLogMapper;
import com.example.notehelper.mapper.UserMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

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

    @PostMapping("/register")
    public Result<Map<String, Object>> register(@RequestBody Map<String, String> request) {
        String username = request.get("username");
        String password = request.get("password");

        if (username == null || password == null || username.isEmpty() || password.isEmpty()) {
            return Result.paramError("用户名或密码不能为空");
        }

        if (username.length() < 3) {
            return Result.paramError("用户名至少3个字符");
        }

        if (password.length() < 6) {
            return Result.paramError("密码至少6个字符");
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
        user.setStatus(0);
        user.setCreateTime(LocalDateTime.now());
        userMapper.insert(user);

        Map<String, Object> data = new HashMap<>();
        data.put("userId", user.getId());
        data.put("username", user.getUsername());

        return Result.success("注册成功", data);
    }
}