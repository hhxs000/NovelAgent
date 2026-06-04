package com.hhxs.novelagent.modules.health;

import com.hhxs.novelagent.modules.document.service.IDocumentService;
import org.codelibs.jhighlight.fastutil.Hash;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/health")
public class HealthController {

    private final ChatClient chatClient;
    private final VectorStore vectorStore;

    public HealthController(ChatClient.Builder chatClient, PgVectorStore vectorStore) {
        this.chatClient = chatClient.build();
        this.vectorStore = vectorStore;
    }

    @GetMapping("/chat")
    public String chat() {
        String content = chatClient.prompt("你好，这是一个接口健康测试").call().content();
        return content;
    }

    @GetMapping("/embedding")
    public String embedding() {
        Map<String, Object> map = new HashMap<>();
        map.put("h_id",1);
        Document document = new Document("接口健康测试，请忽略", map);
        vectorStore.add(Collections.singletonList(document));
        return "success";
    }
}
