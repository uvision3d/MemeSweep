package com.uvision3d.memesweep

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.uvision3d.memesweep.ui.MemeSweepTheme
import com.uvision3d.memesweep.ui.MainScreen
import com.uvision3d.memesweep.ui.PermissionScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.uvision3d.memesweep.ui.UiModeStore.load(this)
        // Weiße Statusleisten-Symbole auf dem grünen Kopfbereich.
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent {
            MemeSweepTheme {
                App()
            }
        }
    }
}

enum class Access { NONE, PARTIAL, FULL }

fun mediaAccess(context: Context): Access {
    fun granted(p: String) =
        ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
    return when {
        Build.VERSION.SDK_INT >= 33 && granted(Manifest.permission.READ_MEDIA_IMAGES) -> Access.FULL
        Build.VERSION.SDK_INT < 33 && granted(Manifest.permission.READ_EXTERNAL_STORAGE) -> Access.FULL
        Build.VERSION.SDK_INT >= 34 && granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> Access.PARTIAL
        else -> Access.NONE
    }
}

fun mediaPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
    )
    Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

@Composable
private fun App() {
    val context = LocalContext.current
    var access by remember { mutableStateOf(mediaAccess(context)) }
    // Berechtigung bei jedem Zurückkehren neu prüfen (kann in den Einstellungen geändert werden).
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { access = mediaAccess(context) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { access = mediaAccess(context) }

    if (access != Access.FULL) {
        PermissionScreen(
            partial = access == Access.PARTIAL,
            onRequest = { permissionLauncher.launch(mediaPermissions()) },
        )
        return
    }

    val vm: ScanViewModel = viewModel()
    val pending by vm.pendingRequest.collectAsStateWithLifecycle()
    val trashLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result -> vm.onTrashResult(result.resultCode == RESULT_OK) }

    LaunchedEffect(pending) {
        pending?.let {
            vm.requestLaunched()
            trashLauncher.launch(IntentSenderRequest.Builder(it).build())
        }
    }

    MainScreen(vm)
}

private const val RESULT_OK = android.app.Activity.RESULT_OK
