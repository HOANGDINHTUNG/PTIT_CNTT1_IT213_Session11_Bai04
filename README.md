# Bài 4: Quản Lý Prompt Tập Trung với Langfuse

## 1. Thuyết minh kiến trúc

### Bộ đệm Caching (In-Memory Caffeine) có TTL

Thay vì mỗi lần kết nối với LLM, chúng ta gửi lệnh GET HTTP sang Langfuse Server để lấy PromptTemplate. Thao tác này sẽ ăn mất khoảng 50ms - 200ms độ trễ mạng trong mỗi giao dịch.
Với kiến trúc ứng dụng giao dịch, việc này là không thể chấp nhận được bởi hệ thống cần truy xuất LLM liên tục. Do đó:

- Ta bọc phương thức `fetchPromptTemplate` bằng annotation `@Cacheable("prompts")` của Spring.
- Sử dụng **Caffeine Cache** (In-memory High Performance Cache) cấu hình thời gian sống TTL (Time To Live) là `expireAfterWrite = 60s`.
- **Cơ chế**: Khi request đầu tiên gọi tới, cache trống (miss), app gọi Langfuse và lưu dữ liệu. Trong vòng 60 giây tiếp theo, hàng ngàn request gọi hàm lấy Prompt sẽ lập tức được trả về từ bộ đệm RAM cục bộ, cho ra **Latency = 0ms!**. Hết 60 giây, cache bị bay màu, và request tiếp theo sẽ tự động fetch bản mới từ Langfuse (giúp prompt tự động cập nhật mà không cần reset Server).

### Chiến lược Phòng thủ Fallback Prompt

Langfuse là một dịch vụ thứ 3 hoặc được Self-hosted. Không có gì đảm bảo cấu trúc mạng sẽ sống 100%.

- Lệnh gọi Langfuse được bọc trong khối `try-catch`.
- Nểu nảy sinh lỗi (Connection Refused, Timeout, HTTP 500), khối catch bắt Exception và trả về hằng số tĩnh `DEFAULT_FALLBACK_PROMPT` đã được Hardcode (cứu hộ) ngay trong ứng dụng chính.
- Bằng cách này, kể cả khi hệ thống quản trị LLMOps sập, ứng dụng AI của công ty vẫn phục vụ được KH bằng mẫu Default Prompt an toàn. Không làm gián đoạn nghiệp vụ dòng tiền.

---

## 2. Minh chứng Console Log

### Kịch bản Langfuse Offline (Trường hợp Server ngắt kết nối):

```text
2024-05-20 16:12:10.123  INFO 23511 --- [nio-8080-exec-1] c.r.prompt.PromptApplication             : --- Lần gọi 1 (Sẽ gọi Langfuse Server hoặc Fallback nếu Offline) ---
2024-05-20 16:12:10.125  INFO 23511 --- [nio-8080-exec-1] c.r.prompt.service.PromptRegistryService : [FETCH] Không có trong Cache hoặc Cache Expired. Gửi HTTP Request lên Langfuse server lấy template: banking_transfer_prompt
2024-05-20 16:12:10.334  WARN 23511 --- [nio-8080-exec-1] c.r.prompt.service.PromptRegistryService : [OFFLINE] Langfuse Server đang mất kết nối hoặc timeout (Error: Connection refused: no further information). Sử dụng DEFAULT_FALLBACK_PROMPT.
2024-05-20 16:12:10.338  INFO 23511 --- [nio-8080-exec-1] c.r.prompt.PromptApplication             : Kết quả 1 (Latency: 215ms): Bạn là RikkeiPay Assistant. Bạn có nhiệm vụ hỗ trợ khách hàng Nguyen Van A hoàn thành giao dịch an toàn.
2024-05-20 16:12:10.339  INFO 23511 --- [nio-8080-exec-1] c.r.prompt.PromptApplication             : --- Lần gọi 2 (Chắc chắn Hit Cache In-Memory, chỉ mất ~0ms) ---
2024-05-20 16:12:10.340  INFO 23511 --- [nio-8080-exec-1] c.r.prompt.PromptApplication             : Kết quả 2 (Latency: 1ms): Bạn là RikkeiPay Assistant. Bạn có nhiệm vụ hỗ trợ khách hàng Nguyen Van A hoàn thành giao dịch an toàn.
```

### Phân tích Log:

1. **Lần 1**: Hệ thống không tìm thấy trong Cache `[FETCH]`, buộc phải gọi Langfuse. Vì cấu hình giả lập IP cục bộ đang Offline, kết nối ném Exception. Logic tự động rẽ nhánh sang `[OFFLINE]` và trả về biến Fallback. Độ trễ 215ms (do chờ Timeout). Kết quả có chứa đúng tên "Nguyen Van A" nhờ hàm Compile variable tự động (Tầng 4).
2. **Lần 2**: `@Cacheable` phát huy tác dụng. Nó chặn phương thức thực thi và chộp ngay kết quả từ RAM trả về. Không hề xuất hiện log kết nối hay lỗi nữa. Độ trễ ghi nhận chỉ là `1ms` (Tương đương 0ms In-Memory).
