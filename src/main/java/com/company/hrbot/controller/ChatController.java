package com.company.hrbot.controller;

import com.company.hrbot.dto.ChatApiResponse;
import com.company.hrbot.dto.ChatRequest;
import com.company.hrbot.service.HrToolsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/chat")
@Tag(name = "Chat", description = "HR Chatbot conversation API")
public class ChatController {

    private final ChatClient chatClient;
    private final ChatMemory chatMemory;
    private final HrToolsService hrToolsService;

    @Value("classpath:prompts/system-prompt.st")
    private Resource systemPromptResource;

    public ChatController(ChatClient chatClient, ChatMemory chatMemory, HrToolsService hrToolsService) {
        this.chatClient = chatClient;
        this.chatMemory = chatMemory;
        this.hrToolsService = hrToolsService;
    }

    @PostMapping("/message")
    @Operation(summary = "Send a chat message", description = "Send a message to the HR chatbot. Spring AI handles RAG, function calling, and conversation memory automatically.")
    public ResponseEntity<ChatApiResponse> sendMessage(@RequestBody @Valid ChatRequest request) {
        String conversationId = request.conversationId() != null
                ? request.conversationId()
                : UUID.randomUUID().toString();

        String response = chatClient.prompt()
                .user(request.message())
                .advisors(advisorSpec -> advisorSpec
                        .param(ChatMemory.CONVERSATION_ID, conversationId)
                )
                .tools(hrToolsService)
                .system(s -> s.text(systemPromptResource)
                        .param("employeeId", request.employeeId()))
                .call()
                .content();
        return ResponseEntity.ok(new ChatApiResponse(conversationId, response, Instant.now()));
    }

    @DeleteMapping("/history/{conversationId}")
    @Operation(summary = "Clear conversation history")
    public ResponseEntity<Void> clearHistory(@PathVariable String conversationId) {
        chatMemory.clear(conversationId);
        return ResponseEntity.noContent().build();
    }
}
