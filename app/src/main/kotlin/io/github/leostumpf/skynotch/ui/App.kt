package io.github.leostumpf.skynotch.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.leostumpf.skynotch.ui.calibrate.CalibrateScreen

val NightBlue = darkColorScheme(
    primary = Color(0xFF8AB4FF),
    onPrimary = Color(0xFF0B1530),
    secondary = Color(0xFFFFD166),
    background = Color(0xFF070B18),
    surface = Color(0xFF0E1428),
    surfaceVariant = Color(0xFF182038),
    surfaceContainer = Color(0xFF121A30),
    surfaceContainerHigh = Color(0xFF18213A),
    onBackground = Color(0xFFE3E8F5),
    onSurface = Color(0xFFE3E8F5),
    onSurfaceVariant = Color(0xFFAFB8CF),
)

/** Rot auf Schwarz, damit die Augen dunkeladaptiert bleiben. */
val NightRed = darkColorScheme(
    primary = Color(0xFFFF5A4F),
    onPrimary = Color(0xFF200000),
    secondary = Color(0xFFD03A30),
    background = Color(0xFF000000),
    surface = Color(0xFF0A0000),
    surfaceVariant = Color(0xFF1A0503),
    surfaceContainer = Color(0xFF120202),
    surfaceContainerHigh = Color(0xFF1A0404),
    onBackground = Color(0xFFD9473D),
    onSurface = Color(0xFFD9473D),
    onSurfaceVariant = Color(0xFFA8362E),
    outline = Color(0xFF6A1A14),
)

private fun icon(path: String) = ImageVector.Builder("i", 24.dp, 24.dp, 24f, 24f)
    .addPath(PathParser().parsePathString(path).toNodes(), fill = androidx.compose.ui.graphics.SolidColor(Color.White))
    .build()

private val IcTonight = icon("M12,3A9,9 0 1,0 21,12A7,7 0 1,1 12,3Z")
private val IcOutlook = icon("M7,2V4H5A2,2 0 0,0 3,6V20A2,2 0 0,0 5,22H19A2,2 0 0,0 21,20V6A2,2 0 0,0 19,4H17V2H15V4H9V2H7M5,9H19V20H5V9Z")
private val IcSettings = icon("M3,6H21V8H3Z M3,11H21V13H3Z M3,16H21V18H3Z M7,4H9V10H7Z M15,9H17V15H15Z M10,14H12V20H10Z")

@Composable
fun App(vm: MainViewModel = viewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    val scheme: ColorScheme = if (settings?.nightMode == true) NightRed else NightBlue
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var calibrating by rememberSaveable { mutableStateOf(false) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    MaterialTheme(colorScheme = scheme) {
        val cur = settings
        if (calibrating && cur != null) {
            CalibrateScreen(
                cur,
                onApply = { fov -> vm.update { it.copy(fov = fov) }; calibrating = false },
                onCancel = { calibrating = false },
            )
            return@MaterialTheme
        }
        Scaffold(
            containerColor = scheme.background,
            bottomBar = {
                NavigationBar(containerColor = scheme.surfaceContainer) {
                    listOf("Heute" to IcTonight, "Vorschau" to IcOutlook, "Einstellungen" to IcSettings).forEachIndexed { i, (label, ic) ->
                        NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Icon(ic, null) }, label = { Text(label) })
                    }
                }
            },
        ) { pad ->
            val s = settings
            Box(Modifier.fillMaxSize().padding(pad)) {
                if (s == null) {
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                } else when (tab) {
                    0 -> TonightScreen(state, s, vm::selectNight, vm::refresh)
                    1 -> OutlookScreen(state, s) { vm.selectNight(it); tab = 0 }
                    else -> SettingsScreen(s, state, vm) { calibrating = true }
                }
            }
        }
    }
}
