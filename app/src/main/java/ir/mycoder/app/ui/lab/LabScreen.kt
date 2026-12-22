package ir.mycoder.app.ui.lab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import ir.mycoder.app.data.fs.CommandShell
import ir.mycoder.app.di.ServiceLocator
import ir.mycoder.app.ui.code.CodeViewModel
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive

/** کارگاه: restricted shell console, scaffolds, debug log and chat export. */
@Composable
fun LabScreen() {
    val scope = rememberCoroutineScope()
    var command by remember { mutableStateOf("") }
    var out by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    val debug by ServiceLocator.memory().observeDebug().collectAsState(emptyList())

    Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "شل محدود (فقط ${CommandShell.ALLOWED_BINARIES.take(8).joinToString(", ")}, …) در پوشهٔ ورک‌اسپیس",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedTextField(
                value = command,
                onValueChange = { command = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("ls", style = MaterialTheme.typography.bodySmall) },
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                maxLines = 2,
            )
            TextButton(onClick = {
                val cmd = command
                scope.launch {
                    val result = ServiceLocator.shell().run(cmd, 20_000)
                    out = buildString {
                        append("exit=${result.exitCode}${if (result.blocked) " (مسدود)" else ""}\n")
                        if (result.stdout.isNotBlank()) append(result.stdout)
                        if (result.stderr.isNotBlank()) append("\n[stderr]\n").append(result.stderr.take(2000))
                    }
                }
            }) { Text("اجرا", style = MaterialTheme.typography.labelSmall) }
        }

        out?.let {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp),
            ) {
                Text(
                    it, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace,
                    modifier = Modifier.verticalScroll(rememberScrollState()).padding(8.dp),
                )
            }
        }

        status?.let {
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f).padding(8.dp))
                    TextButton(onClick = { status = null }) { Text("بستن", style = MaterialTheme.typography.labelSmall) }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = {
                scope.launch {
                    val messages = ServiceLocator.projects().messages(CodeViewModel.CODE_PROJECT)
                    val json = buildString {
                        append("{\n  \"project\": \"").append(CodeViewModel.CODE_PROJECT).append("\",\n  \"messages\": [\n")
                        messages.forEachIndexed { i, m ->
                            append("    {\"role\": \"").append(m.role.name.lowercase()).append("\", \"mode\": \"")
                                .append(m.mode.name).append("\", \"content\": ").append(JsonPrimitive(m.content)).append("}")
                            if (i != messages.lastIndex) append(',')
                            append('\n')
                        }
                        append("  ]\n}\n")
                    }
                    ServiceLocator.workspace().write("exports/code-chat.json", json)
                    status = "خروجی چت کد در exports/code-chat.json ذخیره شد (${json.length} کاراکتر)."
                }
            }) { Text("خروجی JSON چت کد", style = MaterialTheme.typography.labelSmall) }
            TextButton(onClick = {
                scope.launch {
                    ServiceLocator.memory().clearDebug()
                    status = "لاگ پاک شد."
                }
            }) { Text("پاک کردن لاگ", style = MaterialTheme.typography.labelSmall) }
            TextButton(onClick = {
                scope.launch {
                    ServiceLocator.memory().add(listOf("یادآوری آزمایشی از کارگاه"))
                    status = "به حافظه اضافه شد."
                }
            }) { Text("افزودن به حافظه", style = MaterialTheme.typography.labelSmall) }
        }

        Text("آخرین رخدادها", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
        ) {
            debug.take(40).forEach { entry ->
                Text(
                    "[${entry.tag}] ${entry.body.take(300)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
