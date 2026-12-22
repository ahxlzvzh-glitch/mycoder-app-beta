# پرامپت اپ — عیناً حفظ شده

این پروژه بازنویسی نیتیو MyCoder است. **متن پرامپت خودِ اپ (شخصیت و دستورها) تغییر نکرده** و
عیناً همان چیزی است که در نسخهٔ قبلی بود.

## منبع اصلی

| چه چیزی | کجای نسخهٔ قبلی بود |
| --- | --- |
| پرامپت سیستمی چت | `index.html` → تابع `systemPrompt()` |
| حالت بی‌سانسور | `index.html` → ثابت `JAILBREAK_PROMPT` |
| حالت MyCoder Code | `index.html` → تابع `clounSystemPrompt()` |
| سامانهٔ ماژولار پرامپت | فایل `PROMPT_MODULES.js` (نسخهٔ ۱.۱.۰) |

## در این پروژه

- `app/src/main/assets/prompts/` → کپی خوانا و verbatim همهٔ موارد بالا.
- `app/src/main/java/ir/mycoder/app/domain/agent/SystemPromptOriginal.kt` → همان متن‌ها به‌صورت
  ثابت‌های Kotlin؛ `PromptBuilder` همین‌ها را در پرامپت اجرا می‌گذارد.

## تنها تغییر

قرارداد فراخوانی ابزار: در نسخهٔ HTML، ابزارها با تگ‌های متنی `<<<MYCODER_*>>>` / `<<<BROWSER_*>>>`
صدا زده می‌شدند؛ در نسخهٔ نیتیو همان ابزارها با **JSON tool calling** (`tools` + `tool_calls`)
صدا زده می‌شوند. متن پرامپت، لحن، حالت‌ها و قواعد دست‌نخورده مانده‌اند.
