package com.example.data.local

import android.app.ActivityManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display
import com.example.data.model.EffectiveQualityTier
import com.example.data.model.GameSettings
import com.example.data.model.QualityMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("brote_cero_prefs", Context.MODE_PRIVATE)
    val detectedTier: EffectiveQualityTier = detectHardwareTier(context.applicationContext)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<GameSettings> = _settings.asStateFlow()

    private fun loadSettings(): GameSettings {
        val modeName = prefs.getString(KEY_QUALITY_MODE, QualityMode.AUTO.name) ?: QualityMode.AUTO.name
        val mode = runCatching { QualityMode.valueOf(modeName) }.getOrDefault(QualityMode.AUTO)
        return GameSettings(
            qualityMode = mode,
            autoDegradeOnLowFps = prefs.getBoolean(KEY_AUTO_DEGRADE, true),
            showFpsCounter = prefs.getBoolean(KEY_SHOW_FPS, true),
            hapticsEnabled = prefs.getBoolean(KEY_HAPTICS, true),
            soundEnabled = prefs.getBoolean(KEY_SOUND, true),
            sfxVolume = prefs.getFloat(KEY_SFX_VOL, 0.85f).coerceIn(0f, 1f),
            ambientVolume = prefs.getFloat(KEY_AMB_VOL, 0.35f).coerceIn(0f, 1f),
            detectedTier = detectedTier
        )
    }

    fun updateQualityMode(mode: QualityMode) {
        prefs.edit().putString(KEY_QUALITY_MODE, mode.name).apply()
        _settings.value = _settings.value.copy(qualityMode = mode)
    }

    fun updateAutoDegrade(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_DEGRADE, enabled).apply()
        _settings.value = _settings.value.copy(autoDegradeOnLowFps = enabled)
    }

    fun updateShowFps(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_FPS, enabled).apply()
        _settings.value = _settings.value.copy(showFpsCounter = enabled)
    }

    fun updateHaptics(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HAPTICS, enabled).apply()
        _settings.value = _settings.value.copy(hapticsEnabled = enabled)
    }

    fun updateSound(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SOUND, enabled).apply()
        _settings.value = _settings.value.copy(soundEnabled = enabled)
    }

    fun updateSfxVolume(vol: Float) {
        val clamped = vol.coerceIn(0f, 1f)
        prefs.edit().putFloat(KEY_SFX_VOL, clamped).apply()
        _settings.value = _settings.value.copy(sfxVolume = clamped)
    }

    fun updateAmbientVolume(vol: Float) {
        val clamped = vol.coerceIn(0f, 1f)
        prefs.edit().putFloat(KEY_AMB_VOL, clamped).apply()
        _settings.value = _settings.value.copy(ambientVolume = clamped)
    }

    fun resolveInitialTier(settings: GameSettings = _settings.value): EffectiveQualityTier =
        when (settings.qualityMode) {
            QualityMode.AUTO -> settings.detectedTier
            QualityMode.LOW -> EffectiveQualityTier.LOW
            QualityMode.MEDIUM -> EffectiveQualityTier.MEDIUM
            QualityMode.HIGH -> EffectiveQualityTier.HIGH
        }

    private fun detectHardwareTier(context: Context): EffectiveQualityTier {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRamGb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)
        val isLowRamDevice = am?.isLowRamDevice ?: false
        val cores = Runtime.getRuntime().availableProcessors()
        val dm = context.getSystemService(DisplayManager::class.java)
        val refreshRate = dm?.getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate ?: 60f

        return when {
            isLowRamDevice || totalRamGb < 3.4 || cores <= 4 -> EffectiveQualityTier.LOW
            totalRamGb >= 7.0 && (cores >= 8 || refreshRate >= 89f) -> EffectiveQualityTier.HIGH
            else -> EffectiveQualityTier.MEDIUM
        }
    }

    companion object {
        private const val KEY_QUALITY_MODE = "quality_mode"
        private const val KEY_AUTO_DEGRADE = "auto_degrade_fps"
        private const val KEY_SHOW_FPS = "show_fps"
        private const val KEY_HAPTICS = "haptics"
        private const val KEY_SOUND = "sound"
        private const val KEY_SFX_VOL = "sfx_volume"
        private const val KEY_AMB_VOL = "ambient_volume"
    }
}
