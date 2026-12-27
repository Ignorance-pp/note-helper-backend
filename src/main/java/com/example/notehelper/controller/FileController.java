package com.example.notehelper.controller;

import com.example.notehelper.common.Result;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.util.UUID;

@RestController
@RequestMapping("/file")
public class FileController {

    // 图片保存的本地目录
    private static final String UPLOAD_DIR = System.getProperty("user.dir") + "/uploads/";

    @PostMapping("/upload")
    public Result<String> uploadImage(@RequestParam("file") MultipartFile file,
                                      HttpServletRequest request) {
        if (file.isEmpty()) {
            return Result.error("上传失败，请选择文件");
        }

        try {
            // 1. 确保目录存在
            File dir = new File(UPLOAD_DIR);
            if (!dir.exists()) {
                dir.mkdirs();
            }

            // 2. 生成唯一文件名，防止重名覆盖
            String originalFilename = file.getOriginalFilename();
            String suffix = originalFilename != null ? originalFilename.substring(originalFilename.lastIndexOf(".")) : ".png";
            String newFileName = UUID.randomUUID().toString().replace("-", "") + suffix;

            // 3. 保存文件
            File dest = new File(UPLOAD_DIR + newFileName);
            file.transferTo(dest);

            // 4. 返回可访问的 URL (这里假设你的本地端口是 8080，如有不同请修改)
            // 提示：前端在真机调试时，localhost 需替换为电脑的局域网 IP
            String host = request.getHeader("Host"); // 或从配置读
            String fileUrl = "http://" + host + "/uploads/" + newFileName;

            return Result.success(fileUrl);

        } catch (IOException e) {
            e.printStackTrace();
            return Result.error("上传失败: " + e.getMessage());
        }
    }
}