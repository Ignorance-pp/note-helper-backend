package com.example.notehelper.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class AdminPageController {

    /**
     * 后台登录页
     */
    @GetMapping("/admin/login")
    public String loginPage() {
        return "admin/login";
    }

    /**
     * 后台首页
     */
    @GetMapping("/admin/index")
    public String indexPage() {
        return "admin/index";
    }
}