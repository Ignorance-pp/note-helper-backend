package com.example.notehelper.controller;

import com.example.notehelper.entity.User;
import com.example.notehelper.mapper.UserMapper;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@Controller
@RequestMapping("/admin")
public class AdminLoginController {

    @Autowired
    private UserMapper userMapper;

    @PostMapping("/login/do")
    @ResponseBody
    public Map<String, Object> doLogin(@RequestParam String username,
                                       @RequestParam String password,
                                       HttpSession session) {
        Map<String, Object> result = new HashMap<>();

        User user = userMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<User>()
                        .eq("username", username)
        );

        if (user == null) {
            result.put("code", 401);
            result.put("msg", "用户不存在");
            return result;
        }

        // 简单密码比对（生产环境建议用 BCrypt）
        if (!password.equals(user.getPassword())) {
            result.put("code", 401);
            result.put("msg", "密码错误");
            return result;
        }

        // 检查角色是否为管理员（role=1）
        if (user.getRole() == null || user.getRole() != 1) {
            result.put("code", 403);
            result.put("msg", "无权限访问后台");
            return result;
        }

        // ✅ 保存到 Session
        session.setAttribute("adminUser", user);

        result.put("code", 200);
        result.put("msg", "登录成功");
        result.put("data", user);
        return result;
    }

    @GetMapping("/logout")
    public String logout(HttpSession session) {
        session.removeAttribute("adminUser");
        return "redirect:/admin/login";
    }
}