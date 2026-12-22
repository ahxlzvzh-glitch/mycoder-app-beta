package ir.mycoder.app.ui.files

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import ir.mycoder.app.data.fs.WorkspaceSync
import ir.mycoder.app.data.fs.WorkspaceZipper
import ir.mycoder.app.di.ServiceLocator
import ir.mycoder.app.ui.code.CodeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun FilesScreen(projectId: String = CodeViewModel.CODE_PROJECT) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val files by ServiceLocator.fileRepo().observe(projectId).collectAsState(emptyList())
    var editing by remember { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }

    val pickImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                    )
                }
                val count = ServiceLocator.saf().importFrom(uri)
                ServiceLocator.settings().setWorkspace(uri.toString())
                WorkspaceSync.sync(ServiceLocator.workspace(), ServiceLocator.fileRepo(), projectId)
                status = "از پوشه $count فایل وارد شد."
            }
        }
    }
    val pickExport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            scope.launch {
                val count = ServiceLocator.saf().exportTo(uri)
                status = "$count فایل به پوشهٔ انتخابی صادر شد."
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = {
                scope.launch {
                    WorkspaceSync.sync(ServiceLocator.workspace(), ServiceLocator.fileRepo(), projectId)
                    status = "همگام شد."
                }
            }) { Text("همگام‌سازی", style = MaterialTheme.typography.labelSmall) }
            TextButton(onClick = { pickImport.launch(null) }) { Text("وارد کردن از پوشه", style = MaterialTheme.typography.labelSmall) }
            TextButton(onClick = { pickExport.launch(null) }) { Text("صادر کردن به پوشه", style = MaterialTheme.typography.labelSmall) }
            TextButton(onClick = {
                scope.launch {
                    val zip = WorkspaceZipper(context, ServiceLocator.workspace()).zip()
                    if (zip == null) status = "ساخت زیپ ناموفق بود."
                    else {
                        status = "زیپ ساخته شد: ${zip.name}"
                        val intent = WorkspaceZipper(context, ServiceLocator.workspace()).shareIntent(zip)
                        runCatching { context.startActivity(Intent.createChooser(intent, "اشتراک ورک‌اسپیس")) }
                    }
                }
            }) { Text("زیپ و اشتراک", style = MaterialTheme.typography.labelSmall) }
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
            text = "ورک‌اسپیس: ${ServiceLocator.workspace().rootPath}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        editing?.let { path ->
            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(10.dp)) {
                Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
                    Text(path, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 320.dp),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        maxLines = 18,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) { ServiceLocator.workspace().write(path, draft) }
                                ServiceLocator.fileRepo().write(projectId, path, draft)
                                status = "ذخیره شد: $path"
                                editing = null
                            }
                        }) { Text("ذخیره", style = MaterialTheme.typography.labelSmall) }
                        TextButton(onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) { ServiceLocator.workspace().delete(path) }
                                ServiceLocator.fileRepo().delete(projectId, path)
                                status = "حذف شد: $path"
                                editing = null
                            }
                        }) { Text("حذف فایل", style = MaterialTheme.typography.labelSmall) }
                        TextButton(onClick = { editing = null }) { Text("بستن", style = MaterialTheme.typography.labelSmall) }
                    }
                }
            }
        }

        LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items(files, key = { it.path }) { file ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().clickable {
                        editing = file.path
                        draft = file.content
                    },
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(file.path, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
                        Text(
                            text = "${file.content.lines().size} خط · ${file.content.length} کاراکتر",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
