# MyCoder (نسخهٔ نیتیو — بدون HTML)

اپ اندروید **Kotlin + Jetpack Compose** برای MyCoder. کل پوستهٔ HTML/WebView/Capacitor نسخهٔ قبلی
حذف و با معماری نیتیو بازنویسی شده است.

## چه چیزی تغییر کرد نسبت به نسخهٔ HTML
| قبل (نسخهٔ HTML/Capacitor) | بعد (این پروژه) |
| --- | --- |
| یک فایل `index.html` با ~۶۰۰۰ خط JS، همه چیز در WebView | UI کامپوزی، هر صفحه یک `Screen` + `ViewModel` |
| فراخوانی ابزار با تگ‌های متنی `<<<MYCODER_*>>>` / `<<<BROWSER_*>>>` | **JSON tool calling** (`tools` + `tool_calls`) |
| ذخیره‌سازی در `localStorage` / IndexedDB | **Room** (`mycoder.db`) |
| کلید سرویس‌دهنده و پسورد مشترک داخل JS | کلیدها فقط در **گیت‌وی**؛ اپ فقط توکن کاربر (Keystore) |
| `MANAGE_EXTERNAL_STORAGE` + دسترسی به کل حافظه | **SAF** (انتخاب پوشه) + سندباکس خود اپ |
| شل آزاد | شل **allow-list**، بدون متاکاراکتر و بدون مسیر مطلق |

## معماری
```
app/src/main/java/ir/mycoder/app/
├── domain/            # هستهٔ مستقل از UI (بدون Android/Compose/WebView)
│   ├── model/         # Project, ChatMessage, AgentMode, ReplyLanguage, ToolCall…
│   ├── port/          # ModelGatewayPort, FileSystemPort, ShellPort, BrowserPort, MemoryStorePort
│   ├── tools/         # ToolSpecs (JSON schema) + ToolCallCodec + ToolRuntime
│   └── agent/         # AgentEngine (لوپ استریم/ابزار)، Prompts, RefusalClassifier, SlashCommands
├── data/              # پیاده‌سازی پورت‌ها
│   ├── local/         # Room (entities, dao, database)
│   ├── repo/          # SettingsRepository, ProjectRepository, FileRepository, MemoryRepository
│   ├── remote/        # GatewayClient (SSE به Worker)
│   ├── fs/            # LocalWorkspace, CommandShell, SafBridge, KeepAliveService, Zip
│   ├── security/      # SecretStore (EncryptedSharedPreferences)
│   └── web/           # WebSearchRepository, BrowserController
├── ui/                # Compose: chat, code, files, lab, workshop, settings, voice, browser, theme
├── di/ServiceLocator.kt
└── MainActivity.kt / MyCoderApp.kt
```
وابستگی‌ها به یک‌طرف: `ui → domain`، `data → domain`. هستهٔ `domain` هیچ‌جا `android.*` یا HTML ندارد.

## کارکردها
- **چت چندمدلی** از طریق گیت‌وی (SSE استریم، پیوست تصویر برای مدل‌های بینا، صدای ورودی/خروجی نیتیو).
- **MyCoder Code** با حالت‌های Plan/Build/Debug روی ورک‌اسپیس واقعی، اسکافولد پروژه، همگام‌سازی ایندکس فایل‌ها.
- **فایل‌ها**: مرور/edit/hash‌سازی روی Room + دیسک، import/export با SAF، خروجی زیپ.
- **کارگاه**: شل محدود، خروجی JSON چت، لاگ دیباگ، حافظه.
- **آزمایشگاه**: تست سلامت گیت‌وی، حافظه، خلاصهٔ امنیت، کتابخانهٔ مدل‌ها.
- **تنظیمات**: آدرس/توکن گیت‌وی، مدل، زبان پاسخ (۸ حالت)، سوییچ ابزارها، پوشهٔ SAF.
- **ابزار مرورگر**: یک `Activity` مجزا با WebView فقط به‌عنوان **رندر صفحه** برای اسکرین‌شات/DOM (بدون bridge، بدون فایل، بدون HTML محلی).

## پرامپت اپ (دست‌نخورده و عیناً)

متن شخصیت و دستور خودِ اپ **بازنویسی نشده**؛ عیناً همان متن نسخهٔ قبلی است:

- `app/src/main/assets/prompts/system_prompt_v75_original.txt` — خروجی `systemPrompt()` نسخهٔ قبلی (هویت + `[MYCODER OS]` + پروژه/حافظه/فایل + تگ‌های فایل + فهرست کارها + حالت‌ها + قواعد پاسخ).
- `app/src/main/assets/prompts/absolute_mode_original.txt` — متن `JAILBREAK_PROMPT` (حالت بی‌سانسور/ABSOLUTE) عیناً.
- `app/src/main/assets/prompts/mycoder_code_mode_original.txt` — متن `clounSystemPrompt()` عیناً.
- `app/src/main/assets/prompts/prompt_modules_v1.1.0_original.js` — `PROMPT_MODULES.js` عیناً.
- `app/src/main/java/ir/mycoder/app/domain/agent/SystemPromptOriginal.kt` — همان متن‌ها به‌صورت ثابت‌های Kotlin که `PromptBuilder` استفاده می‌کند.

تنها تغییر مجاز: قرارداد ابزارها (`<<<MYCODER_*>>>` / `<<<BROWSER_*>>>` → JSON tool calling در `ToolCallCodec`).

## بیلد
CI (توصیه‌شده): هر push به `main` یا تگ → `.github/workflows/build-apk.yml` خودش `assembleDebug`
و `assembleRelease` را می‌سازد و APK را artifact می‌کند (تگ → release).

لوکال:
```bash
./gradlew assembleDebug            # APK دیباگ
./gradlew assembleRelease          # نیاز به keystore.properties یا fallback به دیباگ کی
```
نیازمندی‌ها: JDK 17، Android SDK با platform 35 و build-tools 35.0.0.

امضای release (اختیاری، هرگز کامیت نکن):
```properties
# keystore.properties
storeFile=/absolute/path/mycoder.jks
storePassword=…
keyAlias=…
keyPassword=…
```
اگر این فایل نباشد، APK ریلیز با کی دیباگ امضا می‌شود (برای تست نصب‌شدنی است، برای انتشار در گوگل‌پلی نیست).

## گیت‌وی
اپ بدون Worker کار نمی‌کند؛ کلید سرویس‌دهنده جایی در APK نیست. راه‌اندازی: `gateway/README-FA.md`.

## آپلود روی گیت‌هاب
راهنمای گام‌به‌گام فارسی: [`راهنمای-ساخت-و-آپلود.md`](راهنمای-ساخت-و-آپلود.md)
