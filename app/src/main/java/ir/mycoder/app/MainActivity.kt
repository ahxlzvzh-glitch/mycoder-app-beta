package ir.mycoder.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import ir.mycoder.app.di.ServiceLocator
import ir.mycoder.app.ui.nav.AppNav
import ir.mycoder.app.ui.theme.MyCoderTheme
import kotlinx.coroutines.launch

/**
 * Native entry point. No WebView, no bundled index.html: the whole UI is Compose and the
 * only WebView in the project is the tool renderer in ui/browser/BrowserToolActivity.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ServiceLocator.init(this)
        lifecycleScope.launch { ServiceLocator.settings().load() }

        setContent {
            MyCoderTheme {
                AppNav(
                    onRequestMic = { requestPermissions() },
                )
            }
        }
    }

    private fun requestPermissions() {
        val wanted = buildList {
            if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) !=
                PackageManager.PERMISSION_GRANTED
            ) add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (wanted.isNotEmpty()) ActivityCompat.requestPermissions(this, wanted.toTypedArray(), 7)
    }
}
