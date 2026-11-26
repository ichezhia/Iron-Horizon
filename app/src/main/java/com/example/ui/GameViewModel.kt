package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import com.example.game.map.CombatCatalog
import com.example.game.model.AiDifficulty
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class AppScreen {
    MAIN_MENU,
    MAP_SELECT,
    BATTLE
}

data class AppUiState(
    val currentScreen: AppScreen = AppScreen.MAIN_MENU,
    val selectedSectorId: String = CombatCatalog.MAP_ABANDONED_TOWN,
    val difficulty: AiDifficulty = AiDifficulty.MEDIUM,
    val bestScore: Int = 0,
    val tiltEnabled: Boolean = true,
    val audioEnabled: Boolean = true
)

class GameViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("iron_horizon_prefs", Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(
        AppUiState(
            difficulty = AiDifficulty.fromName(prefs.getString(KEY_DIFFICULTY, AiDifficulty.MEDIUM.name)),
            bestScore = prefs.getInt(KEY_BEST_SCORE, 0),
            tiltEnabled = prefs.getBoolean(KEY_TILT_ENABLED, true),
            audioEnabled = prefs.getBoolean(KEY_AUDIO_ENABLED, true)
        )
    )
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    fun openMapSelect() {
        _uiState.update { it.copy(currentScreen = AppScreen.MAP_SELECT) }
    }

    fun startBattle() {
        _uiState.update { it.copy(currentScreen = AppScreen.BATTLE) }
    }

    fun returnToMainMenu() {
        _uiState.update { it.copy(currentScreen = AppScreen.MAIN_MENU) }
    }

    fun selectSector(sectorId: String) {
        val sector = CombatCatalog.sectors.find { it.id == sectorId } ?: return
        if (sector.unlocked) {
            _uiState.update { it.copy(selectedSectorId = sectorId) }
        }
    }

    fun selectDifficulty(difficulty: AiDifficulty) {
        prefs.edit().putString(KEY_DIFFICULTY, difficulty.name).apply()
        _uiState.update { it.copy(difficulty = difficulty) }
    }

    fun toggleTilt() {
        val next = !_uiState.value.tiltEnabled
        prefs.edit().putBoolean(KEY_TILT_ENABLED, next).apply()
        _uiState.update { it.copy(tiltEnabled = next) }
    }

    fun toggleAudio() {
        val next = !_uiState.value.audioEnabled
        prefs.edit().putBoolean(KEY_AUDIO_ENABLED, next).apply()
        _uiState.update { it.copy(audioEnabled = next) }
    }

    fun reportScore(score: Int) {
        if (score > _uiState.value.bestScore) {
            prefs.edit().putInt(KEY_BEST_SCORE, score).apply()
            _uiState.update { it.copy(bestScore = score) }
        }
    }

    companion object {
        private const val KEY_DIFFICULTY = "ai_difficulty"
        private const val KEY_BEST_SCORE = "best_score"
        private const val KEY_TILT_ENABLED = "tilt_enabled"
        private const val KEY_AUDIO_ENABLED = "audio_enabled"
    }
}
