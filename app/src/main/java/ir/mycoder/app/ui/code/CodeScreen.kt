package ir.mycoder.app.ui.code

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import ir.mycoder.app.domain.model.AgentMode
import ir.mycoder.app.domain.model.Scaffolds

@Composable
fun CodeScreen(vm: CodeViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    var prompt by remember { mutableStateOf("") }
    var showScaffolds by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AgentMode.entries.forEach { mode ->
                FilterChip(
                    selected = state.mode == mode,
                    onClick = { vm.setMode(mode) },
                    label = { Text(mode.name.lowercase(), style = MaterialTheme.typography.labelSmall) },
                )
            }
            IconButton(onClick = { vm.syncFromDisk() }) {
                Icon(Icons.Filled.Refresh, contentDescription = "همگام‌سازی")
            }
            Box {
                TextButton(onClick = { showScaffolds = true }) {
                    Text("اسکافولد", style = MaterialTheme.typography.labelSmall)
                }
                DropdownMenu(expanded = showScaffolds, onDismissRequest = { showScaffolds = false }) {
                    Scaffolds.all.forEach { s ->
                        DropdownMenuItem(
                            text = { Text(s.title) },
                            onClick = { vm.applyScaffold(s.key); showScaffolds = false },
                        )
                    }
                }
            }
        }

        Text(
            text = "${state.fileCount} فایل ایندکس‌شده · ${if (state.gatewayReady) "گیت‌وی آماده" else "گیت‌وی تنظیم نشده"} · ${state.phase}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        state.notice?.let {
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f).padding(8.dp))
                    TextButton(onClick = { vm.dismiss() }) { Text("باشه", style = MaterialTheme.typography.labelSmall) }
                }
            }
        }
        state.error?.let {
            Surface(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), shape = RoundedCornerShape(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f).padding(8.dp))
                    TextButton(onClick = { vm.dismiss() }) { Text("باشه", style = MaterialTheme.typography.labelSmall) }
                }
            }
        }

        if (state.todos.isNotEmpty()) {
            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Text("پلن", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    state.todos.take(12).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                }
            }
        }

        // file tree
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().heightIn(max = 190.dp),
        ) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(8.dp)) {
                Text("نقشهٔ فایل‌ها", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                Text(
                    text = state.tree.ifBlank { "(خالی)" },
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }

        if (state.toolFeed.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 120.dp).clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surface).padding(8.dp).verticalScroll(rememberScrollState()),
            ) {
                state.toolFeed.takeLast(8).forEach {
                    Text(it, style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.background,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(10.dp)) {
                val body = when {
                    state.output.isNotBlank() -> state.output
                    state.plan.isNotBlank() -> state.plan
                    else -> "(خروجی اینجاست)"
                }
                Text(body, style = MaterialTheme.typography.bodySmall)
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                modifier = Modifier.weight(1f).heightIn(max = 120.dp),
                placeholder = {
                    Text(
                        when (state.mode) {
                            AgentMode.PLAN -> "در حالت Plan بخواه نقشه بدهد؛ چیزی تغییر نمی‌کند."
                            AgentMode.BUILD -> "در حالت Build بخواه پیاده‌سازی کند."
                            AgentMode.DEBUG -> "در حالت Debug بخواه خطا را ریشه‌یابی کند."
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                textStyle = MaterialTheme.typography.bodyMedium,
                maxLines = 5,
            )
            if (state.running) {
                IconButton(onClick = { vm.stop() }) { Icon(Icons.Filled.Stop, contentDescription = "توقف") }
            } else {
                IconButton(onClick = { vm.run(prompt); prompt = "" }) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "اجرا")
                }
            }
        }
    }
}
