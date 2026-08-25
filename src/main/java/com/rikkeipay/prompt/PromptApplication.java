package com.rikkeipay.prompt;

import com.rikkeipay.prompt.service.PromptRegistryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@SpringBootApplication
@RestController
public class PromptApplication {

    private static final Logger log = LoggerFactory.getLogger(PromptApplication.class);
    private final PromptRegistryService promptRegistryService;

    public PromptApplication(PromptRegistryService promptRegistryService) {
        this.promptRegistryService = promptRegistryService;
    }

    public static void main(String[] args) {
        SpringApplication.run(PromptApplication.class, args);
        log.info("Prompt Application started!");
    }

    @GetMapping("/api/demo-prompt")
    public String demoPrompt() {
        Map<String, Object> variables = new HashMap<>();
        variables.put("user_name", "Nguyen Van A");

        log.info("--- Lần gọi 1 (Sẽ gọi Langfuse Server hoặc Fallback nếu Offline) ---");
        long start1 = System.currentTimeMillis();
        String prompt1 = promptRegistryService.getPrompt("banking_transfer_prompt", variables);
        long end1 = System.currentTimeMillis();
        log.info("Kết quả 1 (Latency: {}ms): {}", (end1 - start1), prompt1);

        log.info("--- Lần gọi 2 (Chắc chắn Hit Cache In-Memory, chỉ mất ~0ms) ---");
        long start2 = System.currentTimeMillis();
        String prompt2 = promptRegistryService.getPrompt("banking_transfer_prompt", variables);
        long end2 = System.currentTimeMillis();
        log.info("Kết quả 2 (Latency: {}ms): {}", (end2 - start2), prompt2);

        return "Check console log for details!";
    }
}
