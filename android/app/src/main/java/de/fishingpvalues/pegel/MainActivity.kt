package de.fishingpvalues.pegel

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.fishingpvalues.pegel.audio.EngineStatus
import de.fishingpvalues.pegel.ui.PegelApp
import de.fishingpvalues.pegel.ui.PegelViewModel
import de.fishingpvalues.pegel.ui.PermissionScreen
import de.fishingpvalues.pegel.ui.actions
import de.fishingpvalues.pegel.ui.theme.PegelTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        DebugHooks.apply(intent)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { PegelTheme { Root() } }
    }

    @Composable
    private fun Root() {
        var granted by remember { mutableStateOf(hasMic()) }
        var asked by remember { mutableStateOf(false) }
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            granted = it
            asked = true
        }
        // the person may grant it in system settings and come back
        LifecycleResumeEffect(Unit) {
            granted = hasMic()
            onPauseOrDispose { }
        }
        if (!granted) {
            val permanent = asked && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)
            PermissionScreen(
                permanentlyDenied = permanent,
                onAllow = { launcher.launch(Manifest.permission.RECORD_AUDIO) },
                onOpenSettings = {
                    startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", packageName, null)
                        ),
                    )
                },
            )
            return
        }
        val app = applicationContext
        val vm: PegelViewModel = viewModel(
            factory = viewModelFactory {
                initializer {
                    PegelViewModel(
                        AppGraph.settings(app),
                        { AppGraph.micFactory(app) },
                        playerFactory = { AppGraph.playerFactory(app) },
                        now = AppGraph.now,
                    )
                }
            },
        )
        // measure only while visible: no background microphone use
        LifecycleStartEffect(vm) {
            vm.start()
            onStopOrDispose { vm.stop() }
        }
        val state by vm.state.collectAsStateWithLifecycle()
        val view = LocalView.current
        val keepOn = state.settings.keepScreenOn && state.status == EngineStatus.Running
        DisposableEffect(keepOn) {
            view.keepScreenOn = keepOn
            onDispose { view.keepScreenOn = false }
        }
        val actions = remember(vm) { vm.actions() }
        PegelApp(state, actions)
    }

    private fun hasMic() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
}
