package com.rikkeipay.prompt.service;

import com.langfuse.client.LangfuseClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class PromptRegistryService {
    private static final Logger log = LoggerFactory.getLogger(PromptRegistryService.class);

    private final LangfuseClient langfuseClient;

    // Tầng 3: Xây dựng Defender Fallback Prompt trong trường hợp Server sập (Offline)
    private static final String DEFAULT_FALLBACK_PROMPT = 
        "Bạn là RikkeiPay Assistant. Bạn có nhiệm vụ hỗ trợ khách hàng {{user_name}} hoàn thành giao dịch an toàn.";

    public PromptRegistryService(LangfuseClient langfuseClient) {
        this.langfuseClient = langfuseClient;
    }

    /**
     * Tầng 2: In-Memory Cache (Caffeine). Nếu hit cache, API không được gọi, giảm latency xuống 0ms.
     * Chú ý: Caching được key theo tên của prompt. Bản thân `variables` không nằm trong key 
     * vì ta xử lý variable compile sau khi đã có template.
     */
    @Cacheable(value = "prompts", key = "#promptName")
    public String fetchPromptTemplate(String promptName) {
        log.info("[FETCH] Không có trong Cache hoặc Cache Expired. Gửi HTTP Request lên Langfuse server lấy template: {}", promptName);
        
        try {
            // Tầng 1: Remote Fetch
            // Lấy prompt version production từ Langfuse
            var prompt = langfuseClient.getPrompt(promptName);
            log.info("[SUCCESS] Đã lấy thành công prompt template từ Langfuse.");
            // Giả lập lấy source / giá trị text của Prompt (thực tế tuỳ SDK Langfuse TextPrompt)
            // Vì SDK Langfuse Java beta có cấu trúc khác nhau, ở đây mock extraction.
            Object source = prompt.getPromptObj(); 
            if (source != null) {
               return source.toString();
            } else {
               // Bóc tách text thông thường
               return prompt.name(); // Fallback to mock structure
            }
        } catch (Exception e) {
            // Tầng 3: Defensive Fallback
            log.warn("[OFFLINE] Langfuse Server đang mất kết nối hoặc timeout (Error: {}). Sử dụng DEFAULT_FALLBACK_PROMPT.", e.getMessage());
            return DEFAULT_FALLBACK_PROMPT;
        }
    }

    /**
     * Phương thức chính được gọi bởi Controller / AI Service
     */
    public String getPrompt(String promptName, Map<String, Object> variables) {
        String template = fetchPromptTemplate(promptName);
        return compileVariables(template, variables);
    }

    /**
     * Tầng 4: Compile Variables
     * Thay thế các biến giữ chỗ {{key}} bằng values.
     */
    private String compileVariables(String template, Map<String, Object> variables) {
        if (variables == null || variables.isEmpty()) return template;
        
        String compiled = template;
        for (Map.Entry<String, Object> entry : variables.entrySet()) {
            String placeholder = "{{" + entry.getKey() + "}}";
            compiled = compiled.replace(placeholder, String.valueOf(entry.getValue()));
        }
        return compiled;
    }
}
