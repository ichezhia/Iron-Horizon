package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.AppScreen
import com.example.ui.GameViewModel
import com.example.ui.screens.BattleScreen
import com.example.ui.screens.MainMenuScreen
import com.example.ui.screens.MapSelectScreen
import com.example.ui.theme.GunmetalDeep
import com.example.ui.theme.IronHorizonTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureImmersiveMode()

        setContent {
            IronHorizonTheme {
                Surface(
                    color = GunmetalDeep,
                    modifier = Modifier.fillMaxSize()
                ) {
                    IronHorizonRoot()
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            configureImmersiveMode()
        }
    }

    private fun configureImmersiveMode() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}

@Composable
private fun IronHorizonRoot(
    gameViewModel: GameViewModel = viewModel()
) {
    val uiState by gameViewModel.uiState.collectAsStateWithLifecycle()

    Crossfade(
        targetState = uiState.currentScreen,
        animationSpec = tween(durationMillis = 240),
        label = "screenCrossfade"
    ) { screen ->
        when (screen) {
            AppScreen.MAIN_MENU -> MainMenuScreen(
                uiState = uiState,
                onPlayClick = { gameViewModel.startBattle() },
                onMapSelectClick = { gameViewModel.openMapSelect() },
                onSelectDifficulty = { gameViewModel.selectDifficulty(it) },
                onToggleTilt = { gameViewModel.toggleTilt() },
                onToggleAudio = { gameViewModel.toggleAudio() }
            )
            AppScreen.MAP_SELECT -> MapSelectScreen(
                selectedSectorId = uiState.selectedSectorId,
                onSelectSector = { gameViewModel.selectSector(it) },
                onDeploy = { gameViewModel.startBattle() },
                onBack = { gameViewModel.returnToMainMenu() }
            )
            AppScreen.BATTLE -> BattleScreen(
                difficulty = uiState.difficulty,
                tiltEnabled = uiState.tiltEnabled,
                audioEnabled = uiState.audioEnabled,
                onToggleTilt = { gameViewModel.toggleTilt() },
                onToggleAudio = { gameViewModel.toggleAudio() },
                onReportScore = { gameViewModel.reportScore(it) },
                onExitToMenu = { gameViewModel.returnToMainMenu() }
            )
        }
    }
}
