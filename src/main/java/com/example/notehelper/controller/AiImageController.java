package com.example.notehelper.controller;

import com.example.notehelper.common.Result;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.util.*;

@RestController
@RequestMapping("/ai")
public class AiImageController {

    @Value("${dashscope.api-key}")
    private String apiKey;

    @Value("${dashscope.image-host}")
    private String imageHost;

    private static final String UPLOAD_DIR = System.getProperty("user.dir") + "/uploads/";

    @PostMapping("/generate-avatar")
    public Result<String> generateAvatar(@RequestBody Map<String, String> request,
                                         HttpServletRequest httpRequest) {
        Long userId = (Long) httpRequest.getAttribute("userId");
        if (userId == null) return Result.error(401, "用户未登录");

        String userPrompt = request.getOrDefault("prompt", "").trim();
        if (userPrompt.isEmpty()) userPrompt = "friendly cartoon robot assistant";

        String finalPrompt = userPrompt
                + ", flat illustration, centered composition, soft pastel colors, clean background, avatar style, high quality, cute";

        try {
            String url = "https://" + imageHost + "/api/v1/services/aigc/multimodal-generation/generation";

            Map<String, Object> payload = new HashMap<>();
            payload.put("model", "qwen-image-3.0");

            Map<String, Object> input = new HashMap<>();
            Map<String, Object> userMsg = new HashMap<>();
            userMsg.put("role", "user");
            userMsg.put("content", Collections.singletonList(
                    Collections.singletonMap("text", finalPrompt)
            ));
            input.put("messages", Collections.singletonList(userMsg));
            payload.put("input", input);

            Map<String, Object> params = new HashMap<>();
            params.put("prompt_extend", true);
            params.put("negative_prompt", "ugly, deformed, distorted, messy, blurry, low quality, watermark, text");
            params.put("size", "1024*1024");
            params.put("watermark", false);
            params.put("n", 1);
            payload.put("parameters", params);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("Authorization", "Bearer " + apiKey);

            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(payload, headers);
            RestTemplate restTemplate = new RestTemplate();

            ResponseEntity<String> response = restTemplate.exchange(
                    url, HttpMethod.POST, entity, String.class);

            if (!response.getStatusCode().is2xxSuccessful()) {
                return Result.error("生图失败: " + response.getStatusCode());
            }

            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(response.getBody());
            JsonNode contentNode = root.path("output").path("choices").get(0)
                    .path("message").path("content");

            String tempUrl = null;
            if (contentNode.isArray()) {
                for (JsonNode item : contentNode) {
                    if (item.has("image")) {
                        tempUrl = item.get("image").asText();
                        break;
                    }
                }
            }
            if (tempUrl == null) return Result.error("生图失败，未返回图片");

            // ✅ 用原生 URL 下载，避免 RestTemplate 对签名 URL 重新编码
            String fileName = "ai-avatar-" + UUID.randomUUID().toString().replace("-", "") + ".png";
            File dir = new File(UPLOAD_DIR);
            if (!dir.exists()) dir.mkdirs();
            File dest = new File(UPLOAD_DIR + fileName);

            // 关键：把签名 URL 里的 '+' 还原为 %2B，防止被当作空格
            String safeUrl = tempUrl.replace("+", "%2B");
            URL downloadUrl = new URL(safeUrl);
            try (InputStream in = downloadUrl.openStream();
                 FileOutputStream fos = new FileOutputStream(dest)) {
                byte[] buffer = new byte[8192];
                int len;
                while ((len = in.read(buffer)) != -1) {
                    fos.write(buffer, 0, len);
                }
            }

            String host = httpRequest.getHeader("Host");
            if (host == null || host.isEmpty()) {
                host = "localhost:8080";
            }
            String permanentUrl = "http://" + host + "/uploads/" + fileName;
            return Result.success(permanentUrl);

        } catch (Exception e) {
            e.printStackTrace();
            return Result.error("AI 生图失败: " + e.getMessage());
        }
    }
}