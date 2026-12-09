package com.lockin.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.lockin.app.ui.MainViewModel
import com.lockin.app.ui.components.DiagnosticPlacementDialog
import com.lockin.app.ui.components.EmilEaseOut
import com.lockin.app.ui.components.FloatingNavPill
import com.lockin.app.ui.components.ScratchpadCanvasDialog
import com.lockin.app.ui.focus.FocusScreen
import com.lockin.app.ui.mastery.MasteryScreen
import com.lockin.app.ui.recap.BlockerSettingsScreen
import com.lockin.app.ui.recap.RecapScreen
import com.lockin.app.ui.scholarships.ScholarshipsScreen
import com.lockin.app.ui.theme.LockInColors
import com.lockin.app.ui.theme.LockInTheme
import com.lockin.app.ui.today.TodayScreen
import org.koin.androidx.compose.koinViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: MainViewModel = koinViewModel()
            LockInTheme {
                val view = LocalView.current
                val bgArgb = LockInColors.Bg.toArgb()
                SideEffect {
                    @Suppress("DEPRECATION")
                    window.statusBarColor = bgArgb
                    @Suppress("DEPRECATION")
                    window.navigationBarColor = bgArgb
                    val ctrl = WindowCompat.getInsetsController(window, view)
                    ctrl.isAppearanceLightStatusBars = true
                    ctrl.isAppearanceLightNavigationBars = true
                }
                LockInRoot(vm = vm)
            }
        }
    }
}

@Composable
private fun LockInRoot(vm: MainViewModel = koinViewModel()) {
    val context = LocalContext.current
    val state by vm.uiState.collectAsState()
    val scratchpadReq by vm.scratchpadRequest.collectAsState()
    val showDiagnostic by vm.showDiagnostic.collectAsState()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var openBlockerDirectly by rememberSaveable { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            vm.clearStatusMessage()
        }
    }

    if (openBlockerDirectly == 1) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LockInColors.Bg)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            BlockerSettingsScreen(
                state = state,
                vm = vm,
                onBack = { openBlockerDirectly = 0 }
            )
        }
        return
    }

    val navItems = listOf(
        "Today" to R.drawable.ic_calendar,
        "Focus" to R.drawable.ic_timer,
        "Mastery" to R.drawable.ic_atom,
        "Beasiswa" to R.drawable.ic_graduation,
        "Recap" to R.drawable.ic_chart
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFF7F8F3), Color(0xFFF1F4EC), Color(0xFFE9EDE4))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = {
                // Frequent nav taps stay ultra-crisp (<130ms strong ease-out)
                fadeIn(tween(120, easing = EmilEaseOut)) togetherWith fadeOut(tween(90, easing = EmilEaseOut))
            },
            label = "mainTabTransition"
        ) { tab ->
            when (tab) {
                0 -> TodayScreen(
                    state = state,
                    vm = vm,
                    onNavigateToFocus = { selectedTab = 1 },
                    onNavigateToBlocker = { openBlockerDirectly = 1 },
                    onNavigateToScholarships = { selectedTab = 3 }
                )
                1 -> FocusScreen(state = state, vm = vm)
                2 -> MasteryScreen(state = state, vm = vm, onNavigateToFocus = { selectedTab = 1 })
                3 -> ScholarshipsScreen(state = state, vm = vm)
                4 -> RecapScreen(state = state, vm = vm)
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 92.dp, start = 16.dp, end = 16.dp)
        )

        // Eased bottom fade scrim so scrolled cards dissolve cleanly above the floating dock
        // instead of peeking sliced underneath it
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.22f to Color(0xFFE9EDE4).copy(alpha = 0.65f),
                        0.50f to Color(0xFFE9EDE4).copy(alpha = 0.96f),
                        0.72f to Color(0xFFE9EDE4),
                        1.0f to Color(0xFFE9EDE4)
                    )
                )
                .padding(top = 24.dp)
        ) {
            FloatingNavPill(
                items = navItems,
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it }
            )
        }

        scratchpadReq?.let { (prompt, onDone) ->
            ScratchpadCanvasDialog(
                problemPrompt = prompt,
                onDismiss = { vm.closeScratchpad() },
                onAnalysisComplete = onDone
            )
        }

        if (showDiagnostic) {
            DiagnosticPlacementDialog(
                onDismiss = { vm.closeDiagnostic() },
                onCompleted = { summary ->
                    vm.completeDiagnosticPlacement(summary)
                    selectedTab = 1
                }
            )
        }
    }
}
