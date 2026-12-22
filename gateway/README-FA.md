# گیت‌وی MyCoder (Cloudflare Worker)

توضیح کوتاه: در نسخهٔ قدیمی، کلید سرویس‌دهندهٔ مدل و یک پسورد مشترک داخل خود اپ (HTML) گذاشته شده بود.
در نسخهٔ نیتیو، اپ هیچ کلیدی ندارد؛ فقط آدرس همین Worker و یک **توکن کاربر** را در تنظیمات می‌گذارد.
کلید واقعی سرویس‌دهنده فقط در Secrets کلادفلر می‌ماند.

## چرا گیت‌وی لازم است؟
- اپ اندروید نمی‌تواند کلید سرویس‌دهنده را امن نگه دارد (APK قابل دی‌کامپایل است).
- با Worker می‌توانی مدل‌های مختلف را از یک نقطه سرو کنی، لیمیت بگذاری و لاگ بگیری.
- اپ فقط با `Authorization: Bearer <توکن خودت>` حرف می‌زند.

## قرارداد (API)
- `GET /v1/health` → `{"ok":true, ...}` (اپ در «آزمایشگاه» همین را تست می‌کند)
- `POST /v1/chat` (SSE) با بدنه:
  ```json
  {
    "model": "claude-sonnet-4.5",
    "system": "دستور سیستمی",
    "messages": [{"role":"user","content":"..."}],
    "tools": [ {"type":"function","function":{"name":"read_file","parameters":{...}}} ],
    "tool_choice": "auto"
  }
  ```
  پاسخ (هر خط یک رویداد):
  ```
  data: {"delta":"..."}
  data: {"tool_calls":[{"id":"call_1","name":"read_file","arguments":{"path":"AGENTS.md"}}]}
  data: [DONE]
  ```
- `POST /v1/image` → `{"image":"data:image/png;base64,..."}` یا `{"image":"https://..."}`

Worker خودش بدنه را به فرمت OpenAI-compatible تبدیل می‌کند و استریم بالا‌دستی را دوباره در همین قالب می‌فرستد.

## راه‌اندازی گام‌به‌گام
1. حساب Cloudflare بساز (رایگان): <https://dash.cloudflare.com/sign-up>
2. در ترمینال:
   ```bash
   npm install -g wrangler        # یا: npx wrangler
   wrangler login                 # مرورگر باز می‌شود و خودت تأیید می‌کنی
   cd gateway
   wrangler secret put MYCODER_TOKEN
   ```
   مقدار توکن را خودت بساز؛ یک رشتهٔ تصادفی بلند (مثلاً ۴۰ کاراکتر). همین مقدار را در «تنظیمات» اپ وارد می‌کنی.
3. کلید سرویس‌دهنده:
   ```bash
   wrangler secret put UPSTREAM_KEY
   ```
4. اگر provider دیگری داری، در `wrangler.toml` مقدار `UPSTREAM_BASE` و `DEFAULT_MODEL` و `MODEL_MAP` را عوض کن.
5. انتشار:
   ```bash
   wrangler deploy
   ```
   خروجی چیزی مثل این می‌دهد: `https://mycoder-gateway.<your-subdomain>.workers.dev`
6. تست:
   ```bash
   curl https://mycoder-gateway.<sub>.workers.dev/v1/health
   curl -N -X POST https://mycoder-gateway.<sub>.workers.dev/v1/chat \
     -H "Authorization: Bearer <MYCODER_TOKEN>" \
     -H "Content-Type: application/json" \
     -d '{"model":"claude-sonnet-4.5","messages":[{"role":"user","content":"سلام"}]}'
   ```
7. در اپ: **تنظیمات ← گیت‌وی**، آدرس `https://...workers.dev` (بدون `/` آخر) و همان توکن را بگذار، بعد «تست اتصال» بزن.

## نکات امنیتی
- `MYCODER_TOKEN` را جایی منتشر نکن. اگر لو رفت، یک‌بار `wrangler secret put MYCODER_TOKEN` با مقدار جدید بزن و در اپ هم عوض کن.
- همهٔ درخواست‌ها باید `https` باشند؛ اپ ترافیک cleartext را رد می‌کند.
- اگر می‌خواهی فقط خودت استفاده کنی، می‌توانی در داشبورد کلادفلر یک Cloudflare Access هم روی Worker بگذاری.
- اگر provider فعلی‌ات OpenAI-compatible نیست، در `worker.js` تابع `upstreamChatBody` و `forwardChat` را مطابق API همان provider تنظیم کن.
