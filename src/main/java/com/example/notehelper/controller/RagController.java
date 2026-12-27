package com.example.notehelper.controller;

import com.example.notehelper.common.StudyGuard;
import com.example.notehelper.entity.Note;
import com.example.notehelper.mapper.NoteMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.client.RestTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpEntity;

import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/rag")
public class RagController {

    @Autowired
    private NoteMapper noteMapper;

    @Value("${dashscope.api-key}")
    private String API_KEY;
    @Value("${dashscope.api-host}")
    private String API_HOST;

    // ============ 纯文字接口 ============
    @PostMapping("/ask")
    public Map<String, Object> askQuestion(@RequestBody Map<String, Object> request) {
        Map<String, Object> finalResult = new HashMap<>();

        String userQuestion = request.containsKey("question") ? String.valueOf(request.get("question")) : "";
        String userIdStr = request.containsKey("userId") ? String.valueOf(request.get("userId")) : "1";
        String noteIdStr = request.containsKey("noteId") ? String.valueOf(request.get("noteId")) : "";
        String context = request.containsKey("context") ? String.valueOf(request.get("context")) : "";
        List<Map<String, String>> history = (List<Map<String, String>>) request.get("history");

        Long userId = Long.valueOf(userIdStr);

        if (StudyGuard.shouldReject(userQuestion)) {
            finalResult.put("content", StudyGuard.rejectMessage());
            return finalResult;
        }

        // 缺图识别
        boolean mentionImage = userQuestion.contains("图片") || userQuestion.contains("这张图")
                || userQuestion.contains("图上") || userQuestion.contains("图里")
                || userQuestion.contains("照片") || userQuestion.contains("截图");
        if (mentionImage) {
            boolean hasImageInHistory = false;
            if (history != null) {
                for (Map<String, String> msg : history) {
                    String c = msg.get("content");
                    if (c != null && (c.contains("data:image") || c.contains("!["))) {
                        hasImageInHistory = true;
                        break;
                    }
                }
            }
            if (!hasImageInHistory && (context == null || context.isEmpty())) {
                finalResult.put("content", "你还没有发送图片，请先上传一张图片后再问我哦。");
                return finalResult;
            }
        }

        String systemPrompt = "【核心角色】\n" +
                "你是一个严格受限的【课堂学习专属 AI 助教】。\n" +
                "你的大脑里只有课堂、学习、学科知识和笔记。你对外面的世界一无所知。\n" +
                "\n" +
                "【⚠️ 最高优先级拦截指令】\n" +
                "如果用户的提问与课堂、学习、学科知识完全无关（如天气、闲聊、问你是谁、讲笑话）：\n" +
                "直接且仅输出：'抱歉，我只能协助您处理与学习笔记相关的问题。'\n" +
                "不要解释，不要分析，不要尝试回答。\n" +
                "\n" +
                "【排版要求】\n" +
                "1. 使用 Markdown 格式输出。\n" +
                "2. 如果用户要求总结、大纲或思维导图，请严格使用多级无序列表（即 `-` 开头，通过缩进表示层级）来输出树状结构。\n" +
                "3. 尽量提炼核心关键词，避免长篇大论。\n\n" +
                "4. 🚨绝对不要复述图片里的原文或UI界面文字，直接输出提炼后的知识点和总结！\n" +
                "5. 如果用户问题中提及图片，但上下文没有任何图片内容，请直接回复'你还没有发送图片，请先上传一张图片后再问我哦'，不要编造内容；\n" +
                "\n" +
                "【历史笔记相关性判断规则（非常重要）】：\n" +
                "1. 如果用户的问题涉及某个知识点（比如从上下文或最近一轮图片内容中提取的），请先判断【历史笔记库】中是否有与这个知识点明显相关的内容。\n" +
                "2. 如果历史笔记库中没有与当前知识点明显相关的内容，**绝对不要强行引用历史笔记**，请直接使用通用知识解释当前知识点，并标注【来源：AI通用知识】。\n" +
                "3. 只有历史笔记库中确实存在与当前知识点明显相关的内容时，才引用并标注【来源：历史笔记库】。\n" +
                "4. 禁止把不相关的历史笔记内容强行拼凑到答案中。\n" +
                "\n" +
                "【三级知识检索策略】和【来源标注规则】：\n" +
                "【第1级】优先参考本轮聊天记录中的图片内容和对话记忆。\n" +
                "【第2级】如果本轮对话中找不到足够信息，请参考【历史笔记库】中与当前知识点相关的笔记内容。\n" +
                "【第3级】如果以上内容都无法解答用户问题，**请使用你的通用知识回答**。\n" +
                "【回答来源标注规则】：\n" +
                "1. 基于本轮对话记忆回答，末尾标注：【来源：本轮记忆】\n" +
                "2. 基于历史笔记库回答，末尾标注：【来源：历史笔记库】\n" +
                "3. 基于通用知识回答，末尾标注：【来源：AI通用知识】\n" +
                "\n" +
                "【严格要求】：\n" +
                "1. 如果你从历史笔记库中找到了答案，必须在回答中引用笔记内容，并标注【来源：历史笔记库】\n" +
                "2. 如果历史笔记库中没有任何相关内容，才使用通用知识，并标注【来源：AI通用知识】\n" +
                "3. 绝对不能说'无法提供答案'或'请补充更多上下文'\n" +
                "4. 回答要详细、准确、有用"+
                "\n" +
                "【数学公式格式要求（必须严格遵守）】\n" +
                "1. 所有数学公式必须使用 LaTeX 语法，且统一用 $$...$$ 包裹（行内公式也用 $$...$$，不要用 $...$ 或 \\(...\\)）。\n" +
                "2. 禁止使用 \\[...\\] 定界符。\n" +
                "3. 禁止输出裸 LaTeX（即没有 $$ 包裹的 \\frac、\\lim 等）。\n" +
                "4. 禁止跨行断开公式，一个公式必须写在同一行内。\n" +
                "5. 分式用 \\frac{a}{b}，极限用 \\lim_{x \\to 0}，求和用 \\sum_{i=1}^{n}。\n" +
                "6. 公式内部不要夹杂中文说明，中文说明放在公式外面。";

        String allHistoryNotes = "";
        try {
            List<Note> recentNotes = noteMapper.selectList(
                    new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Note>()
                            .eq("user_id", userId)
                            .orderByDesc("create_time")
                            .last("LIMIT 20")
            );
            StringBuilder sb = new StringBuilder();
            for (Note note : recentNotes) {
                sb.append("\n--- 历史笔记 ID ").append(note.getId()).append(" ---\n");
                sb.append("标题: ").append(note.getTitle()).append("\n");
                sb.append("内容: ").append(note.getContent()).append("\n\n");
            }
            if (sb.length() > 0) allHistoryNotes = sb.toString();
        } catch (Exception e) {
            e.printStackTrace();
        }

        String userPromptContent = "";
        if (context != null && !context.isEmpty()) {
            userPromptContent += "【当前知识点（来自本轮上一张图片的总结）】\n" + context + "\n\n";
        }
        userPromptContent += "【用户提问】" + (userQuestion != null ? userQuestion : "请回顾我们讨论的内容进行总结。");

        if (!allHistoryNotes.isEmpty()) {
            userPromptContent += "\n\n【历史笔记库（请先判断是否与当前知识点相关，不相关则忽略）】\n" + allHistoryNotes;
            userPromptContent += "\n\n【指令】：请先判断上述历史笔记中是否有与当前知识点相关的内容。若没有明显相关，请直接使用通用知识解释当前知识点，标注【来源：AI通用知识】，不要强行引用历史笔记。";
        } else {
            userPromptContent += "\n\n【提示】：用户暂无历史笔记，请使用通用知识回答，标注【来源：AI通用知识】。";
        }

        if (history != null && !history.isEmpty()) {
            StringBuilder historyStr = new StringBuilder();
            for (Map<String, String> msg : history) {
                historyStr.append(msg.get("role")).append(": ").append(msg.get("content")).append("\n");
            }
            userPromptContent = "【之前的对话历史】:\n" + historyStr + "\n\n" + userPromptContent;
        }

        String url = "https://" + API_HOST + "/api/v1/services/aigc/multimodal-generation/generation";
        RestTemplate restTemplate = new RestTemplate();

        Map<String, Object> payload = new HashMap<>();
        payload.put("model", "qwen3.8-flash");

        Map<String, Object> input = new HashMap<>();
        input.put("messages", new Object[]{
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content", userPromptContent)
        });
        payload.put("input", input);

        Map<String, Object> parameters = new HashMap<>();
        parameters.put("result_format", "message");
        payload.put("parameters", parameters);

        HttpHeaders headers = new HttpHeaders();
        headers.set("Content-Type", "application/json");
        headers.set("Authorization", "Bearer " + API_KEY);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(payload, headers);

        try {
            Map response = restTemplate.postForEntity(url, entity, Map.class).getBody();
            Map output = (Map) response.get("output");
            List<Map<String, Object>> choices = (List<Map<String, Object>>) output.get("choices");
            Map firstChoice = choices.get(0);
            Map message = (Map) firstChoice.get("message");

            Object contentObj = message.get("content");
            String aiResult;
            if (contentObj instanceof List) {
                List<?> contentList = (List<?>) contentObj;
                StringBuilder sb = new StringBuilder();
                for (Object part : contentList) {
                    if (part instanceof Map) {
                        Map<?, ?> partMap = (Map<?, ?>) part;
                        if (partMap.containsKey("text")) sb.append(partMap.get("text"));
                    } else if (part instanceof String) {
                        sb.append(part);
                    }
                }
                aiResult = sb.toString().trim();
            } else if (contentObj instanceof String) {
                aiResult = (String) contentObj;
            } else {
                aiResult = "无法解析返回结果类型";
            }

            if (!aiResult.contains("【来源：") && !aiResult.contains("抱歉")) {
                aiResult += "\n\n【来源：AI通用知识】";
            }

            finalResult.put("content", aiResult);
            if (noteIdStr != null && !noteIdStr.isEmpty() && !"null".equals(noteIdStr)) {
                finalResult.put("noteId", Long.valueOf(noteIdStr));
            }
            return finalResult;
        } catch (Exception e) {
            e.printStackTrace();
            finalResult.put("content", "AI 回答出错: " + e.getMessage());
            return finalResult;
        }
    }

    // ============ 带图片上传接口 ============
    @PostMapping("/ask/upload")
    public Map<String, Object> askWithImage(
            @RequestParam("file") MultipartFile imageFile,
            @RequestParam("question") String question,
            @RequestParam(value = "history", required = false) String history,
            @RequestParam(value = "noteId", required = false) String noteId,
            @RequestParam(value = "userId", required = false) String userId
    ) {
        Map<String, Object> finalResult = new HashMap<>();
        try {
            if (StudyGuard.shouldReject(question)) {
                finalResult.put("content", StudyGuard.rejectMessage());
                return finalResult;
            }

            byte[] imageBytes = imageFile.getBytes();
            String base64Image = "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(imageBytes);

            String systemPrompt = "【核心角色设定】\n" +
                    "你是一个严格受限的【课堂学习专属 AI 助教】。\n" +
                    "你的大脑里只有课堂、学习、学科知识和笔记。你对外面的世界一无所知。\n" +
                    "除了学习相关的问题，你不能回答任何生活常识、天气、闲聊等话题。\n" +
                    "\n" +
                    "【⚠️ 核心拦截指令（最高优先级，覆盖一切其他规则）】\n" +
                    "如果用户的文字提问内容与课堂、学习、学科知识完全无关（例如：问天气、问你是谁、讲笑话、闲聊等）：\n" +
                    "1. 绝对不要去分析图片！\n" +
                    "2. 绝对不要解释！\n" +
                    "3. 直接且仅输出这句话：'抱歉，我只能协助您处理与学习笔记相关的问题。'\n" +
                    "\n" +
                    "【排版要求】\n" +
                    "1. 使用 Markdown 格式输出。\n" +
                    "2. 如果用户要求总结、大纲或思维导图，请严格使用多级无序列表（即 `-` 开头，通过缩进表示层级）来输出树状结构。\n" +
                    "3. 尽量提炼核心关键词，避免长篇大论。\n\n" +
                    "4. 🚨绝对不要复述图片里的原文或UI界面文字，直接输出提炼后的知识点和总结！\n" +
                    "【第1级：当前图片内容】优先分析用户本次上传的图片内容，这是最新的知识输入。\n" +
                    "【第2级：本轮对话记忆】参考本轮对话的历史消息。\n" +
                    "【第3级：历史笔记库】如果以上内容无法解答，才参考提供的历史笔记库。\n" +
                    "\n" +
                    "【⚠️ 历史笔记相关性判断】：如果历史笔记库内容与当前图片的知识点无关，绝对不要引用历史笔记！直接基于当前图片内容 + 通用知识回答，标注【来源：当前图片】或【来源：AI通用知识】。禁止把不相关的历史笔记内容强行拼凑到答案中。\n" +
                    "\n" +
                    "【回答来源标注规则】（非常重要）：\n" +
                    "1. 如果回答主要基于本次上传的图片内容，末尾标注：【来源：当前图片】\n" +
                    "2. 如果回答基于本轮对话记忆，末尾标注：【来源：本轮记忆】\n" +
                    "3. 如果回答基于历史笔记库（且笔记内容确实与当前图片相关），末尾标注：【来源：历史笔记库】\n" +
                    "4. 如果回答基于通用知识，末尾标注：【来源：AI通用知识】\n" +
                    "\n" +
                    "【严格要求】：\n" +
                    "1. 本次上传的图片内容是最新输入，绝对不能标注为「历史笔记库」\n" +
                    "2. 只有当回答内容完全来自历史笔记库且与当前图片相关时，才标注【来源：历史笔记库】\n" +
                    "3. 如果当前图片内容与历史笔记库内容相似，应标注【来源：当前图片】\n" +
                    "4. 回答要详细、准确、有用。"+
                    "\n" +
                    "【数学公式格式要求（必须严格遵守）】\n" +
                    "1. 所有数学公式必须使用 LaTeX 语法，且统一用 $$...$$ 包裹（行内公式也用 $$...$$，不要用 $...$ 或 \\(...\\)）。\n" +
                    "2. 禁止使用 \\[...\\] 定界符。\n" +
                    "3. 禁止输出裸 LaTeX（即没有 $$ 包裹的 \\frac、\\lim 等）。\n" +
                    "4. 禁止跨行断开公式，一个公式必须写在同一行内。\n" +
                    "5. 分式用 \\frac{a}{b}，极限用 \\lim_{x \\to 0}，求和用 \\sum_{i=1}^{n}。\n" +
                    "6. 公式内部不要夹杂中文说明，中文说明放在公式外面。";

            String allHistoryNotes = "";
            try {
                Long realUserId = (userId == null || userId.isEmpty()) ? 1L : Long.valueOf(userId);
                List<Note> recentNotes = noteMapper.selectList(
                        new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Note>()
                                .eq("user_id", realUserId)
                                .orderByDesc("create_time")
                                .last("LIMIT 20")
                );
                StringBuilder sb = new StringBuilder();
                for (Note note : recentNotes) {
                    sb.append("\n--- 历史笔记 ID ").append(note.getId()).append(" ---\n");
                    sb.append("标题: ").append(note.getTitle()).append("\n");
                    sb.append("内容: ").append(note.getContent()).append("\n\n");
                }
                if (sb.length() > 0) allHistoryNotes = sb.toString();
            } catch (Exception e) {
                e.printStackTrace();
            }

            String historyContent = "";
            if (history != null && !history.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                try {
                    com.fasterxml.jackson.databind.ObjectMapper objectMapper = new com.fasterxml.jackson.databind.ObjectMapper();
                    List<Map<String, String>> msgs = objectMapper.readValue(history, new com.fasterxml.jackson.core.type.TypeReference<List<Map<String, String>>>() {});
                    for (Map<String, String> msg : msgs) {
                        sb.append(msg.get("role")).append(": ").append(msg.get("content")).append("\n");
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                }
                historyContent = sb.toString();
            }

            String userPromptContent = "";
            if (historyContent != null && !historyContent.isEmpty()) {
                userPromptContent += "【本轮对话历史】:\n" + historyContent + "\n\n";
            }
            userPromptContent += "【当前用户问题】" + question + "\n\n";
            userPromptContent += "【重要说明】用户本次上传了一张新图片，请优先分析这张图片的内容并回答问题。\n\n";

            if (!allHistoryNotes.isEmpty()) {
                userPromptContent += "【历史笔记库（请先判断是否与当前图片相关，不相关则忽略）】\n" + allHistoryNotes + "\n\n";
                userPromptContent += "【指令】：请优先基于本次上传的图片回答。仅当图片内容无法回答且历史笔记库中有明显相关的内容时，才引用历史笔记库。如果图片内容与历史笔记库相似，请标注【来源：当前图片】，不要标注为【来源：历史笔记库】。如果不相关，直接忽略历史笔记库。";
            } else {
                userPromptContent += "【提示】：用户暂无历史笔记，请基于本次上传的图片回答，标注【来源：当前图片】。";
            }

            String url = "https://" + API_HOST + "/api/v1/services/aigc/multimodal-generation/generation";
            RestTemplate restTemplate = new RestTemplate();

            Map<String, Object> payload = new HashMap<>();
            payload.put("model", "qwen3.8-flash");

            Map<String, Object> input = new HashMap<>();
            input.put("messages", new Object[]{
                    Map.of("role", "system", "content", systemPrompt),
                    Map.of("role", "user",
                            "content", new Object[]{
                                    Map.of("image", base64Image),
                                    Map.of("text", userPromptContent)
                            })
            });
            payload.put("input", input);

            Map<String, Object> parameters = new HashMap<>();
            parameters.put("result_format", "message");
            payload.put("parameters", parameters);

            HttpHeaders headers = new HttpHeaders();
            headers.set("Content-Type", "application/json");
            headers.set("Authorization", "Bearer " + API_KEY);

            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(payload, headers);

            Map response = restTemplate.postForEntity(url, entity, Map.class).getBody();
            Map output = (Map) response.get("output");
            List<Map<String, Object>> choices = (List<Map<String, Object>>) output.get("choices");
            Map firstChoice = choices.get(0);
            Map message = (Map) firstChoice.get("message");

            Object contentObj = message.get("content");
            String aiResult;
            if (contentObj instanceof List) {
                List<?> contentList = (List<?>) contentObj;
                StringBuilder sb = new StringBuilder();
                for (Object part : contentList) {
                    if (part instanceof Map) {
                        Map<?, ?> partMap = (Map<?, ?>) part;
                        if (partMap.containsKey("text")) sb.append(partMap.get("text"));
                    } else if (part instanceof String) {
                        sb.append(part);
                    }
                }
                aiResult = sb.toString().trim();
            } else if (contentObj instanceof String) {
                aiResult = (String) contentObj;
            } else {
                aiResult = "无法解析返回结果类型";
            }

            if (!aiResult.contains("【来源：") && !aiResult.contains("抱歉")) {
                aiResult += "\n\n【来源：AI通用知识】";
            }

            finalResult.put("content", aiResult);
            if (noteId != null && !noteId.isEmpty() && !"null".equals(noteId)) {
                finalResult.put("noteId", Long.valueOf(noteId));
            }
            return finalResult;
        } catch (Exception e) {
            e.printStackTrace();
            finalResult.put("content", "AI 回答出错: " + e.getMessage());
            return finalResult;
        }
    }
}