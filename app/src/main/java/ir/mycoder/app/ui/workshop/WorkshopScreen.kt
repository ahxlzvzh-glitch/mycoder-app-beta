package ir.mycoder.app.ui.workshop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ir.mycoder.app.BuildConfig
import ir.mycoder.app.di.ServiceLocator
import ir.mycoder.app.domain.model.ModelCatalog
import kotlinx.coroutines.launch

/** آزمایشگاه: diagnostics, memory, security summary, model catalogue. */
@Composable
fun WorkshopScreen() {
    val scope = rememberCoroutineScope()
    var health by remember { mutableStateOf<String?>(null) }
    var memory by remember { mutableStateOf<List<String>>(emptyList()) }
    val todos by ServiceLocator.todos.collectAsState()
    val settings by ServiceLocator.settings().state.collectAsState()

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Section("سلامت گیت‌وی") {
            Text(
                text = if (settings.configured) settings.gatewayUrl else "آدرس/توکن در تنظیمات کامل نیست",
                style = MaterialTheme.typography.bodySmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = {
                    scope.launch {
                        health = null
                        val ok = ServiceLocator.gateway().health()
                        health = if (ok) "گیت‌وی جواب داد (GET /v1/health)." else "گیت‌وی جواب نداد؛ آدرس/توکن/اینترنت را چک کن."
                    }
                }) { Text("تست اتصال", style = MaterialTheme.typography.labelSmall) }
            }
            health?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary) }
        }

        Section("حافظهٔ بلندمدت") {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { scope.launch { memory = ServiceLocator.memory().read() } }) {
                    Text("نمایش (${memory.size})", style = MaterialTheme.typography.labelSmall)
                }
                TextButton(onClick = { scope.launch { ServiceLocator.memory().clear(); memory = emptyList() } }) {
                    Text("پاک کردن", style = MaterialTheme.typography.labelSmall)
                }
            }
            memory.take(20).forEach { Text("• ${it.take(220)}", style = MaterialTheme.typography.bodySmall) }
        }

        Section("پلن فعلی") {
            if (todos.isEmpty()) Text("(خالی)", style = MaterialTheme.typography.bodySmall)
            todos.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
        }

        Section("امنیت این بیلد") {
            listOf(
                "- کلید سرویس‌دهندهٔ مدل داخل اپ نیست؛ همه‌چیز از گیت‌وی می‌گذرد.",
                "- توکن گیت‌وی در EncryptedSharedPreferences (Keystore) ذخیره می‌شود و از بکاپ خارج است.",
                "- دسترسی MANAGE_EXTERNAL_STORAGE حذف شده؛ فایل‌ها فقط با SAF یا در سندباکس اپ.",
                "- شل فقط allow-list و بدون نویسه‌های شل و بدون مسیر مطلق.",
                "- ترافیک cleartext ممنوع (network_security_config).",
            ).forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
        }

        Section("کتابخانهٔ مدل‌ها") {
            ModelCatalog.models.forEach { info ->
                Text(
                    "• ${info.label} (${info.id})${if (info.vision) " · تصویری" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }

        Section("درباره") {
            Text("نسخهٔ اپ: ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall)
            Text("شناسه: ${BuildConfig.APPLICATION_ID}", style = MaterialTheme.typography.bodySmall)
            Text(
                "کلاینت شامل HTML/WebView‌محور نیست؛ تنها WebView پروژه در ابزار مرورگر است.",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = "شل از طریق ShellPort و مدل از طریق ModelGatewayPort سرو می‌شود.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}
