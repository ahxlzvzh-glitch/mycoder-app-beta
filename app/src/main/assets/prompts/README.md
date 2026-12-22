# prompts/ — متن اصلی پرامپت (verbatim)

این پوشه متن پرامپت خودِ اپ را نگه می‌دارد؛ عیناً همان چیزی که در نسخهٔ قبلی (index.html و
PROMPT_MODULES.js) بود، بدون بازنویسی، خلاصه‌سازی، تلطیف یا سانسور.

- `system_prompt_v75_original.txt` — خروجی تابع `systemPrompt()` نسخهٔ اصلی (هویت + [MYCODER OS] + پروژه/حافظه/فایل + تگ‌های فایل + فهرست کارها + حالت‌ها + قواعد پاسخ).
- `absolute_mode_original.txt` — متن `JAILBREAK_PROMPT` (حالت «بی‌سانسور»/ABSOLUTE) عیناً.
- `mycoder_code_mode_original.txt` — متن `clounSystemPrompt()` عیناً.
- `prompt_modules_v1.1.0_original.js` — فایل `PROMPT_MODULES.js` سامانهٔ ماژولار پرامپت عیناً.

تنها تغییر مجاز در نسخهٔ نیتیو: قرارداد ابزارها (تبدیل تگ‌های `<<<MYCODER_*>>>` / `<<<BROWSER_*>>>`
به JSON tool calling). متن شخصیت/دستور دست‌نخورده است.
