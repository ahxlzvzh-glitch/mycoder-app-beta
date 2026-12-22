package ir.mycoder.app.ui.chat

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import ir.mycoder.app.di.ServiceLocator
import ir.mycoder.app.domain.model.AgentMode
import ir.mycoder.app.domain.model.ModelCatalog
import ir.mycoder.app.ui.components.MessageBubble
import ir.mycoder.app.ui.components.uriToDataUri
import ir.mycoder.app.ui.voice.rememberSpeaker
import ir.mycoder.app.ui.voice.rememberVoiceInput

@Composable
fun ChatScreen(onRequestMic: () -> Unit, vm: ChatViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    val speaker = rememberSpeaker()
    var input by remember { mutableStateOf("") }
    var showModels by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { uriToDataUri(context, it)?.let(vm::attachImage) }
    }
    val voice = rememberVoiceInput(onText = { input = it }, languageTag = { state.language.speechTag })

    LaunchedEffect(state.messages.size, state.streaming.length) {
        val total = state.messages.size + if (state.streaming.isNotBlank()) 1 else 0
        if (total > 0) runCatching { listState.animateScrollToItem(state.messages.size) }
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp)) {

        // header row: model + mode + language
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                AssistChip(
                    onClick = { showModels = true },
                    label = { Text(ModelCatalog.label(state.model), style = MaterialTheme.typography.labelSmall) },
                )
                DropdownMenu(expanded = showModels, onDismissRequest = { showModels = false }) {
                    ModelCatalog.models.forEach { info ->
                        DropdownMenuItem(
                            text = { Text(info.label + if (info.vision) " · تصویر" else "") },
                            onClick = { vm.setModel(info.id); showModels = false },
                        )
                    }
                }
            }
            AgentMode.entries.forEach { mode ->
                FilterChip(
                    selected = state.mode == mode,
                    onClick = { vm.setMode(mode) },
                    label = { Text(mode.name.lowercase(), style = MaterialTheme.typography.labelSmall) },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (state.gatewayReady) "گیت‌وی متصل است" else "گیت‌وی تنظیم نشده",
                style = MaterialTheme.typography.labelSmall,
                color = if (state.gatewayReady) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
            )
            if (state.phase.isNotBlank()) {
                Text(state.phase, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = { vm.newChat() }) { Text("چت تازه", style = MaterialTheme.typography.labelSmall) }
        }

        if (state.todos.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text("پلن کاری", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    state.todos.take(10).forEach {
                        Text("• $it", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        if (state.toolFeed.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 130.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(8.dp),
            ) {
                Text("ابزارها", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                state.toolFeed.takeLast(6).forEach {
                    Text(it, style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        state.notice?.let { notice ->
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(notice, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = { vm.dismissError() }) { Text("بستن", style = MaterialTheme.typography.labelSmall) }
                }
            }
        }

        state.error?.let { error ->
            Surface(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), shape = RoundedCornerShape(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = { vm.dismissError() }) { Text("باشه", style = MaterialTheme.typography.labelSmall) }
                }
            }
        }

        state.help?.let { help ->
            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(10.dp)) {
                Text(help, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(state.messages, key = { it.id }) { message ->
                MessageBubble(message = message, onSpeak = { speaker.speak(it) })
            }
            if (state.streaming.isNotBlank()) {
                item(key = "streaming") {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(0.95f),
                    ) {
                        Text(
                            text = state.streaming,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }
        }

        if (state.attachments.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${state.attachments.size} تصویر پیوست", style = MaterialTheme.typography.labelSmall)
                TextButton(onClick = { vm.clearAttachments() }) { Text("حذف", style = MaterialTheme.typography.labelSmall) }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(onClick = { pickImage.launch("image/*") }) {
                Icon(Icons.Filled.Add, contentDescription = "پیوست تصویر")
            }
            IconButton(onClick = { onRequestMic(); voice() }) {
                Icon(Icons.Filled.Mic, contentDescription = "صدا")
            }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f).heightIn(max = 140.dp),
                placeholder = { Text("پیام یا /help …", style = MaterialTheme.typography.bodySmall) },
                textStyle = MaterialTheme.typography.bodyMedium,
                maxLines = 6,
            )
            if (state.running) {
                IconButton(onClick = { vm.stop() }) { Icon(Icons.Filled.Stop, contentDescription = "توقف") }
            } else {
                IconButton(onClick = { vm.send(input); input = "" }) {
                    Icon(Icons.Filled.Send, contentDescription = "ارسال")
                }
            }
        }

        val settingsState by ServiceLocator.settings().state.collectAsState()
        if (settingsState.useTools) {
            Text(
                text = "ابزارها روشن‌اند: خواندن/نوشتن فایل، شل محدود، وب و مرورگر ابزار.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
    }
}
