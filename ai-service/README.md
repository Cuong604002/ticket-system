# Ticket AI Service

AI Service độc lập dùng FastAPI và Google Gemini Developer API qua SDK Python chính thức `google-genai`. Service chỉ phân loại nội dung Ticket; Java Backend vẫn phụ trách trạng thái và Auto Routing. Chưa kết nối Java, React hoặc MySQL.

## Cấu hình Gemini

1. Tạo API key trong [Google AI Studio](https://aistudio.google.com/apikey).
2. Chọn một model Flash đang khả dụng cho project/tài khoản của bạn và kiểm tra tier, quota, giá hiện tại trong [Gemini API pricing](https://ai.google.dev/gemini-api/docs/pricing) và [rate limits](https://ai.google.dev/gemini-api/docs/rate-limits). Model ID được đọc từ `GEMINI_MODEL`, không được mặc định trong code.
3. Tại thư mục `ai-service`, tạo file `.env` từ mẫu:

   ```powershell
   Copy-Item .env.example .env
   notepad .env
   ```

4. Thay các giá trị mẫu trong `.env` bằng key và model ID bạn đã chọn:

   ```dotenv
   GEMINI_API_KEY=your-real-key-from-google-ai-studio
   GEMINI_MODEL=your-enabled-flash-model-id
   GEMINI_TIMEOUT_MS=30000
   ```

Không commit `.env`, không gửi key qua chat, không đưa key vào React/Java và không in key ra console. `.env` đã nằm trong `.gitignore`. `.env.example` chỉ chứa giá trị giả.

**Lưu ý dữ liệu:** theo trang giá chính thức, nội dung gửi qua Free Tier có thể được dùng để cải thiện sản phẩm của Google. Vì vậy chỉ chạy kiểm thử với nội dung Ticket giả; không gửi dữ liệu khách hàng thật qua Free Tier. Tình trạng model, miễn phí và quota có thể khác theo project và thay đổi theo thời gian.

## Cài đặt trên Windows PowerShell

Mở PowerShell tại `F:\DuAn_BA\ticket-system\ai-service`:

```powershell
python -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install --upgrade pip
python -m pip install -r requirements.txt
```

Nếu PowerShell chặn kích hoạt môi trường ảo, có thể gọi Python trong môi trường trực tiếp:

```powershell
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
```

## Chạy service

Khi môi trường ảo đã kích hoạt:

```powershell
uvicorn app.main:app --reload --host 127.0.0.1 --port 8000
```

Hoặc không kích hoạt môi trường:

```powershell
.\.venv\Scripts\python.exe -m uvicorn app.main:app --reload --host 127.0.0.1 --port 8000
```

`--reload` phù hợp khi phát triển. Không mở service ra mạng ngoài bằng `0.0.0.0` nếu chưa cấu hình bảo vệ phù hợp.

## API

### Health check

```http
GET http://127.0.0.1:8000/health
```

Response:

```json
{
  "status": "UP",
  "service": "ticket-ai-service"
}
```

### Phân loại Ticket

```http
POST http://127.0.0.1:8000/internal/v1/classifications
Content-Type: application/json
```

Dùng dữ liệu giả khi thử:

```json
{
  "requestId": "test-request-001",
  "content": "I paid for a sample order, but its status has not changed."
}
```

Response có dạng:

```json
{
  "requestId": "test-request-001",
  "category": "PAYMENT",
  "confidenceScore": 0.82,
  "modelVersion": "configured-model-id",
  "abstained": false,
  "reason": "The message is about a payment not being reflected."
}
```

Đây là ví dụ định dạng, không phải kết quả kiểm thử. `confidenceScore` là mức tự đánh giá do model sinh ra, **không phải xác suất đã hiệu chuẩn**; hiện không có confidence threshold hay nghiệp vụ nào dựa trên score. `abstained` được service đặt `true` khi category là `UNCATEGORIZED`. Nếu nội dung không đủ hoặc mơ hồ, prompt yêu cầu Gemini trả `UNCATEGORIZED`.

Service không yêu cầu Gemini chọn phòng ban hoặc trạng thái Ticket. Backend Java hiện chưa kết nối đến AI Service ở giai đoạn này.

### Lỗi

- Request thiếu `requestId`/`content`, nội dung rỗng hoặc vượt giới hạn: HTTP `422`.
- Thiếu `GEMINI_API_KEY` hoặc `GEMINI_MODEL`: HTTP `503` với tên biến cần cấu hình; key không được in ra.
- Gemini từ chối API key hoặc quyền: HTTP `502`.
- Model ID không tồn tại/khả dụng: HTTP `502` với hướng dẫn kiểm tra `GEMINI_MODEL`.
- Quota/rate limit: HTTP `429`.
- Timeout: HTTP `504`.
- Upstream lỗi, JSON hỏng hoặc category sai schema: HTTP `502`.

Lỗi Gemini không bị đổi âm thầm thành `UNCATEGORIZED`; service không trả category/score khi lời gọi thất bại. Nội dung Ticket và API key không được ghi vào log bởi code ứng dụng.

Giới hạn nội dung mặc định là 10.000 ký tự. Có thể cấu hình trước khi chạy bằng PowerShell:

```powershell
$env:MAX_CONTENT_LENGTH = "12000"
```

## Kiểm thử tự động

```powershell
python -m pytest -q
```

Test dùng mock cho SDK, không cần API key và không gọi Gemini thật.

## Swagger UI và Postman

1. Chạy service theo hướng dẫn ở trên.
2. Mở `http://127.0.0.1:8000/docs`.
3. Thử `GET /health`; sau đó thử `POST /internal/v1/classifications` với JSON giả phía trên.
4. Trong Postman, tạo request tương tự, chọn **Body → raw → JSON**.

Kiểm thử thật sẽ gọi Gemini và có thể tiêu thụ quota. Chạy tối đa một request với dữ liệu giả sau khi đã tự cấu hình key/model; không dùng ticket khách hàng thật. Chưa có kiểm thử Gemini thật trong quá trình triển khai này.
