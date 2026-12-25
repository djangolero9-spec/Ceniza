package com.example.data.local

import android.app.ActivityManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display
import com.example.data.model.BattleCard
import com.example.data.model.EffectiveQualityTier
import com.example.data.model.EquipmentCard
import com.example.data.model.GameSettings
import com.example.data.model.LoadoutConfig
import com.example.data.model.PerkCard
import com.example.data.model.QualityMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("brote_cero_prefs", Context.MODE_PRIVATE)
    val detectedTier: EffectiveQualityTier = detectHardwareTier(context.applicationContext)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<GameSettings> = _settings.asStateFlow()

    private val _loadout = MutableStateFlow(loadLoadout())
    val loadout: StateFlow<LoadoutConfig> = _loadout.asStateFlow()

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

    private fun loadLoadout(): LoadoutConfig {
        val eqRaw = prefs.getString(KEY_DECK_EQUIPMENT, null)
        val btRaw = prefs.getString(KEY_DECK_BATTLE, null)
        val pkRaw = prefs.getString(KEY_DECK_PERKS, null)

        val eq = eqRaw?.split(',')?.mapNotNull { runCatching { EquipmentCard.valueOf(it) }.getOrNull() }
            ?.distinct()?.take(LoadoutConfig.MAX_EQUIPMENT).orEmpty()
            .ifEmpty { EquipmentCard.DEFAULT_DECK }

        val bt = btRaw?.split(',')?.mapNotNull { runCatching { BattleCard.valueOf(it) }.getOrNull() }
            ?.distinct()?.take(LoadoutConfig.MAX_BATTLE).orEmpty()
            .ifEmpty { BattleCard.DEFAULT_DECK }

        val pk = pkRaw?.split(',')?.mapNotNull { runCatching { PerkCard.valueOf(it) }.getOrNull() }
            ?.distinct()?.take(LoadoutConfig.MAX_PERKS)
            ?: PerkCard.DEFAULT_PERKS

        return LoadoutConfig(equipmentDeck = eq, battleDeck = bt, perks = pk)
    }

    fun updateLoadout(config: LoadoutConfig) {
        val normalized = LoadoutConfig(
            equipmentDeck = config.equipmentDeck.distinct().take(LoadoutConfig.MAX_EQUIPMENT).ifEmpty { EquipmentCard.DEFAULT_DECK },
            battleDeck = config.battleDeck.distinct().take(LoadoutConfig.MAX_BATTLE).ifEmpty { BattleCard.DEFAULT_DECK },
            perks = config.perks.distinct().take(LoadoutConfig.MAX_PERKS)
        )
        prefs.edit()
            .putString(KEY_DECK_EQUIPMENT, normalized.equipmentDeck.joinToString(",") { it.name })
            .putString(KEY_DECK_BATTLE, normalized.battleDeck.joinToString(",") { it.name })
            .putString(KEY_DECK_PERKS, normalized.perks.joinToString(",") { it.name })
            .apply()
        _loadout.value = normalized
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
        private const val KEY_DECK_EQUIPMENT = "deck_equipment_v7"
        private const val KEY_DECK_BATTLE = "deck_battle_v7"
        private const val KEY_DECK_PERKS = "deck_perks_v7"
    }
}
