package ir.mycoder.app.ui.settings

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import ir.mycoder.app.data.security.SecretStore
import ir.mycoder.app.di.ServiceLocator
import ir.mycoder.app.domain.model.ModelCatalog
import ir.mycoder.app.domain.model.ReplyLanguage
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by ServiceLocator.settings().state.collectAsState()
    var gateway by remember { mutableStateOf(settings.gatewayUrl) }
    var token by remember { mutableStateOf("") }
    var showModels by remember { mutableStateOf(false) }
    var showLangs by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                    )
                }
                ServiceLocator.settings().setWorkspace(uri.toString())
                status = "پوشهٔ ذخیره‌سازی ثبت شد (برای وارد/صادر کردن فایل‌ها)."
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Card("گیت‌وی") {
            Text(
                "آدرس Worker خودت را بگذار. توکن همان مقداری است که در secrets گیت‌وی تعریف کرده‌ای " +
                    "(رمز مشترک قدیمی هاردکد شده بود و حذف شده است).",
                style = MaterialTheme.typography.bodySmall,
            )
            if (ServiceLocator.gatewayIsPlaceholder()) {
                Text(
                    "فعلاً placeholder: ${ServiceLocator.GATEWAY_PLACEHOLDER}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            OutlinedTextField(
                value = gateway,
                onValueChange = { gateway = it },
                label = { Text("Gateway URL") },
                textStyle = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = token,
                onValueChange = { token = it },
                label = { Text("Gateway token") },
                visualTransformation = PasswordVisualTransformation(),
                textStyle = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = {
                    scope.launch {
                        ServiceLocator.settings().setGateway(gateway)
                        if (token.isNotBlank()) ServiceLocator.settings().setToken(token)
                        token = ""
                        status = "ذخیره شد" + if (ServiceLocator.settings().state.value.configured) " · آماده است." else " · ناقص است."
                    }
                }) { Text("ذخیره", style = MaterialTheme.typography.labelSmall) }
                TextButton(onClick = {
                    scope.launch {
                        val ok = ServiceLocator.gateway().health()
                        status = if (ok) "سلامت گیت‌وی: OK" else "گیت‌وی جواب نداد."
                    }
                }) { Text("تست اتصال", style = MaterialTheme.typography.labelSmall) }
                TextButton(onClick = {
                    SecretStore(context).clear()
                    scope.launch { ServiceLocator.settings().load(); status = "توکن و آدرس پاک شد." }
                }) { Text("پاک کردن کلیدها", style = MaterialTheme.typography.labelSmall) }
            }
            Text(
                if (ServiceLocator.settings().state.value.hasToken) "توکن ذخیره شده است (رمزگذاری‌شده)" else "توکنی ذخیره نشده",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Card("مدل و زبان") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box {
                    TextButton(onClick = { showModels = true }) {
                        Text("مدل: ${ModelCatalog.label(settings.model)}", style = MaterialTheme.typography.labelSmall)
                    }
                    DropdownMenu(expanded = showModels, onDismissRequest = { showModels = false }) {
                        ModelCatalog.models.forEach { info ->
                            DropdownMenuItem(
                                text = { Text(info.label) },
                                onClick = { scope.launch { ServiceLocator.settings().setModel(info.id) }; showModels = false },
                            )
                        }
                    }
                }
                Box {
                    TextButton(onClick = { showLangs = true }) {
                        Text("زبان: ${settings.language.code}", style = MaterialTheme.typography.labelSmall)
                    }
                    DropdownMenu(expanded = showLangs, onDismissRequest = { showLangs = false }) {
                        ReplyLanguage.entries.forEach { lang ->
                            DropdownMenuItem(
                                text = { Text(lang.code) },
                                onClick = { scope.launch { ServiceLocator.settings().setLanguage(lang) }; showLangs = false },
                            )
                        }
                    }
                }
            }
        }

        Card("ابزارها") {
            Toggle("ابزارهای عامل (JSON tool calling)", settings.useTools) {
                scope.launch { ServiceLocator.settings().setUseTools(it) }
            }
            Toggle("شل محدود", settings.shellEnabled) {
                scope.launch { ServiceLocator.settings().setShellEnabled(it) }
            }
            Toggle("مرورگر ابزار و اسکرین‌شات", settings.browserEnabled) {
                scope.launch { ServiceLocator.settings().setBrowserEnabled(it) }
            }
        }

        Card("پوشهٔ ذخیره‌سازی (SAF)") {
            Text(
                text = settings.workspaceUri ?: "(انتخاب نشده)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "این اپ MANAGE_EXTERNAL_STORAGE نمی‌خواهد؛ با انتخاب پوشه می‌توانی فایل‌ها را وارد/صادر کنی.",
                style = MaterialTheme.typography.bodySmall,
            )
            TextButton(onClick = { pickFolder.launch(null) }) { Text("انتخاب پوشه", style = MaterialTheme.typography.labelSmall) }
        }

        status?.let {
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f).padding(8.dp))
                    TextButton(onClick = { status = null }) { Text("بستن", style = MaterialTheme.typography.labelSmall) }
                }
            }
        }

        Text(
            "پس از تنظیم، در «چت» یا «کد» درخواست بفرست. اگر گیت‌وی بالا نیست، راهنمای gateway/README-FA.md را ببین.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Card(title: String, content: @Composable () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
