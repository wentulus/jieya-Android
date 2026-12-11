package com.example.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AmbientSoundscape
import com.example.audio.HapticEngine
import com.example.audio.SereneAudioEngine
import com.example.audio.StereoMode
import com.example.audio.ThemeMode
import com.example.data.SerenePreferences
import com.example.data.SereneSettingsState
import com.example.ui.scenes.gears.GearConfigSnapshot
import com.example.ui.scenes.gears.GearPreset
import com.example.ui.scenes.gears.GearPresetSerialization
import com.example.ui.scenes.gears.GearSerialization
import com.example.ui.scenes.gears.GearState
import com.example.ui.scenes.gears.MediaAudioTrack
import com.example.ui.scenes.gears.defaultGearPresets
import com.example.ui.scenes.gears.defaultInitialGears
import com.example.ui.scenes.gears.toSnapshot
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SleepTimerUiState(
    val isActive: Boolean = false,
    val remainingSeconds: Int = 0
)

fun formatSleepCountdown(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "%02d:%02d".format(mins, secs)
}

class SereneViewModel(application: Application) : AndroidViewModel(application) {
    private val preferences = SerenePreferences(application)
    val audioEngine = SereneAudioEngine(application)
    val hapticEngine = HapticEngine(application)

    val settingsState: StateFlow<SereneSettingsState> = preferences.settingsState
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = SereneSettingsState()
        )

    private val _prefsLoaded = MutableStateFlow(false)
    val prefsLoaded: StateFlow<Boolean> = _prefsLoaded.asStateFlow()

    private val _sleepTimerState = MutableStateFlow(SleepTimerUiState())
    val sleepTimerState: StateFlow<SleepTimerUiState> = _sleepTimerState.asStateFlow()
    private var sleepTimerJob: Job? = null

    val isHeadphonesConnected: StateFlow<Boolean> = audioEngine.isHeadphonesConnected

    // Synchronous real-time counters so UI stops immediately when gears/bubbles stop (no queued DataStore lag)
    private val _gearSessionCount = MutableStateFlow(0L)
    val gearSessionCount: StateFlow<Long> = _gearSessionCount.asStateFlow()
    private val _gearTodayCount = MutableStateFlow(0L)
    val gearTodayCount: StateFlow<Long> = _gearTodayCount.asStateFlow()
    private val _gearTotalCount = MutableStateFlow(0L)
    val gearTotalCount: StateFlow<Long> = _gearTotalCount.asStateFlow()

    private val _bubbleSessionCount = MutableStateFlow(0L)
    val bubbleSessionCount: StateFlow<Long> = _bubbleSessionCount.asStateFlow()
    private val _bubbleTodayCount = MutableStateFlow(0L)
    val bubbleTodayCount: StateFlow<Long> = _bubbleTodayCount.asStateFlow()
    private val _bubbleTotalCount = MutableStateFlow(0L)
    val bubbleTotalCount: StateFlow<Long> = _bubbleTotalCount.asStateFlow()

    private var pendingGearDelta = 0L
    private var pendingBubbleDelta = 0L
    private var countFlushJob: Job? = null

    // Persistent gear array & presets held in ViewModel across navigation/restarts
    val gears = mutableStateListOf<GearState>().apply {
        addAll(defaultInitialGears())
    }
    var selectedGearId by mutableIntStateOf(1)
    private var nextGearId: Int = 4

    val gearPresets = mutableStateListOf<GearPreset>()

    // Shared active gear state for unified Sound Picker route
    var activeSoundTargetGear: GearState? = null
    var reopenGearSettingsAfterSoundPicker by mutableStateOf(false)
    private val _activeGearSnapshot = MutableStateFlow<GearConfigSnapshot?>(null)
    val activeGearSnapshot: StateFlow<GearConfigSnapshot?> = _activeGearSnapshot.asStateFlow()

    // Cached short audio tracks from MediaStore so Sound Picker opens without stutter
    var cachedMediaTracks by mutableStateOf<List<MediaAudioTrack>?>(null)

    init {
        try {
            audioEngine.start()
        } catch (_: Throwable) {
        }
        viewModelScope.launch {
            val savedJson = preferences.gearsLayoutJson.first()
            if (savedJson != null) {
                val restored = GearSerialization.fromJson(savedJson)
                gears.clear()
                gears.addAll(restored)
                selectedGearId = restored.firstOrNull()?.id ?: -1
                nextGearId = (restored.maxOfOrNull { it.id } ?: 0) + 1
                for (g in restored) {
                    g.allCustomUris().forEach { audioEngine.preloadCustomTriggerUri(it) }
                }
            }
        }
        viewModelScope.launch {
            val savedPresetsJson = preferences.gearPresetsJson.first()
            if (savedPresetsJson != null) {
                val restored = GearPresetSerialization.fromJson(savedPresetsJson)
                gearPresets.clear()
                gearPresets.addAll(restored)
            } else {
                val defaults = defaultGearPresets()
                gearPresets.clear()
                gearPresets.addAll(defaults)
                preferences.saveGearPresetsJson(GearPresetSerialization.toJson(defaults))
            }
        }
        viewModelScope.launch {
            val initial = preferences.settingsState.first()
            _gearTodayCount.value = initial.gearTodayCount + pendingGearDelta
            _gearTotalCount.value = initial.gearTotalCount + pendingGearDelta
            _bubbleTodayCount.value = initial.bubbleTodayCount + pendingBubbleDelta
            _bubbleTotalCount.value = initial.bubbleTotalCount + pendingBubbleDelta
            _prefsLoaded.value = true
        }
        viewModelScope.launch {
            preferences.settingsState.collect { state ->
                audioEngine.stereoMode = state.stereoMode
                audioEngine.ambientVolume = state.ambientVolume
                audioEngine.currentSoundscape = state.soundscape
                hapticEngine.isEnabled = state.hapticsEnabled
            }
        }
    }

    fun allocateNextGearId(): Int = nextGearId++

    fun persistGears() {
        val snapshotJson = GearSerialization.toJson(gears.toList())
        viewModelScope.launch {
            preferences.saveGearsLayoutJson(snapshotJson)
        }
    }

    fun clearAllGears() {
        gears.clear()
        selectedGearId = -1
        persistGears()
    }

    fun applyGearPreset(preset: GearPreset) {
        val cloned = preset.gears.map { g -> g.copyWithId(allocateNextGearId()) }
        gears.clear()
        gears.addAll(cloned)
        selectedGearId = cloned.firstOrNull()?.id ?: -1
        for (g in cloned) {
            g.allCustomUris().forEach { audioEngine.preloadCustomTriggerUri(it) }
        }
        persistGears()
    }

    fun saveCurrentGearsAsPreset(rawName: String) {
        if (gears.isEmpty()) return
        val name = rawName.trim().ifBlank { "我的搭配 #${gearPresets.size + 1}" }
        val cloned = gears.map { g -> g.copyWithId(g.id) }
        val preset = GearPreset(
            id = "custom_${System.currentTimeMillis()}",
            name = name,
            gears = cloned
        )
        gearPresets.add(preset)
        val json = GearPresetSerialization.toJson(gearPresets.toList())
        viewModelScope.launch { preferences.saveGearPresetsJson(json) }
    }

    fun deleteGearPreset(presetId: String) {
        gearPresets.removeAll { it.id == presetId }
        val json = GearPresetSerialization.toJson(gearPresets.toList())
        viewModelScope.launch { preferences.saveGearPresetsJson(json) }
    }

    fun setSoundTarget(gear: GearState) {
        activeSoundTargetGear = gear
        _activeGearSnapshot.value = gear.toSnapshot()
    }

    fun refreshGearSnapshot(gear: GearState) {
        _activeGearSnapshot.value = gear.toSnapshot()
        persistGears()
    }

    fun onAppForegrounded() {
        hapticEngine.isForeground = true
        audioEngine.start()
        audioEngine.stereoMode = settingsState.value.stereoMode
        audioEngine.currentSoundscape = settingsState.value.soundscape
    }

    fun onAppBackgrounded() {
        flushPendingCountsNow()
        hapticEngine.isForeground = false
        hapticEngine.cancelAll()
        audioEngine.pauseForBackground()
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setStereoMode(mode: StereoMode) {
        audioEngine.stereoMode = mode
        audioEngine.refreshHeadphoneConnection()
        hapticEngine.triggerGearTick(0.55f)
        viewModelScope.launch { preferences.setStereoMode(mode) }
    }

    fun selectSoundscape(soundscape: AmbientSoundscape) {
        viewModelScope.launch { preferences.setSoundscape(soundscape) }
    }

    fun updateAmbientVolume(volume: Float) {
        viewModelScope.launch { preferences.setAmbientVolume(volume) }
    }

    fun setSleepTimerMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(5, 60)
        viewModelScope.launch { preferences.setSleepTimerMinutes(clamped) }
        if (_sleepTimerState.value.isActive) {
            startSleepCountdown(clamped)
        }
    }

    fun toggleSleepTimer(enabled: Boolean) {
        hapticEngine.triggerGearTick(0.48f)
        if (!enabled) {
            sleepTimerJob?.cancel()
            sleepTimerJob = null
            audioEngine.sleepFadeMultiplier = 1f
            _sleepTimerState.value = SleepTimerUiState(isActive = false, remainingSeconds = 0)
        } else {
            val mins = settingsState.value.sleepTimerMinutes.coerceIn(5, 60)
            startSleepCountdown(mins)
        }
    }

    private fun startSleepCountdown(minutes: Int) {
        sleepTimerJob?.cancel()
        audioEngine.sleepFadeMultiplier = 1f
        val totalSeconds = minutes.coerceIn(5, 60) * 60
        _sleepTimerState.value = SleepTimerUiState(isActive = true, remainingSeconds = totalSeconds)
        sleepTimerJob = viewModelScope.launch {
            var remaining = totalSeconds
            while (remaining > 4) {
                delay(1000L)
                remaining--
                _sleepTimerState.value = SleepTimerUiState(isActive = true, remainingSeconds = remaining)
            }
            // Smooth 4-second audio fade-out without overwriting the user's saved ambientVolume
            val fadeSteps = 40
            for (step in 1..fadeSteps) {
                delay(100L)
                val progress = step.toFloat() / fadeSteps
                audioEngine.sleepFadeMultiplier = (1f - progress).coerceIn(0f, 1f)
                if (step % 10 == 0) {
                    remaining = (remaining - 1).coerceAtLeast(0)
                    _sleepTimerState.value = SleepTimerUiState(isActive = true, remainingSeconds = remaining)
                }
            }
            preferences.setSoundscape(AmbientSoundscape.NONE)
            audioEngine.currentSoundscape = AmbientSoundscape.NONE
            audioEngine.sleepFadeMultiplier = 1f
            _sleepTimerState.value = SleepTimerUiState(isActive = false, remainingSeconds = 0)
        }
    }

    fun toggleHaptics(enabled: Boolean) {
        viewModelScope.launch { preferences.setHapticsEnabled(enabled) }
    }

    fun toggleGearShake(enabled: Boolean) {
        hapticEngine.triggerGearTick(0.45f)
        viewModelScope.launch { preferences.setGearShakeEnabled(enabled) }
    }

    fun setWaterStoneSound(soundId: String) {
        viewModelScope.launch { preferences.setWaterStoneSound(soundId) }
    }

    fun setWaterWallSound(soundId: String) {
        viewModelScope.launch { preferences.setWaterWallSound(soundId) }
    }

    fun setWaterPebbleCount(count: Int) {
        viewModelScope.launch { preferences.setWaterPebbleCount(count) }
    }

    fun setWaterSensitivity(sensitivity: Float) {
        viewModelScope.launch { preferences.setWaterSensitivity(sensitivity) }
    }

    fun setBubbleSound(soundId: String) {
        viewModelScope.launch { preferences.setBubbleSound(soundId) }
    }

    fun setBubbleRadiusDp(radiusDp: Float) {
        viewModelScope.launch { preferences.setBubbleRadiusDp(radiusDp) }
    }

    fun setBubbleVolume(volume: Float) {
        viewModelScope.launch { preferences.setBubbleVolume(volume) }
    }

    fun setBubbleMode(modeId: String) {
        viewModelScope.launch { preferences.setBubbleMode(modeId) }
    }

    fun setBubbleFallingSpeed(speed: Float) {
        viewModelScope.launch { preferences.setBubbleFallingSpeed(speed) }
    }

    fun setParticleTimbreId(id: String) {
        viewModelScope.launch { preferences.setParticleTimbreId(id) }
    }

    fun setParticlePaletteIdx(idx: Int) {
        viewModelScope.launch { preferences.setParticlePaletteIdx(idx) }
    }

    fun setParticleSharpness(sharpness: Float) {
        viewModelScope.launch { preferences.setParticleSharpness(sharpness) }
    }

    fun setParticleRandomTimbre(enabled: Boolean) {
        viewModelScope.launch { preferences.setParticleRandomTimbre(enabled) }
    }

    fun setParticleRandomPalette(enabled: Boolean) {
        viewModelScope.launch { preferences.setParticleRandomPalette(enabled) }
    }

    fun setParticleRandomSharpness(enabled: Boolean) {
        viewModelScope.launch { preferences.setParticleRandomSharpness(enabled) }
    }

    fun markGameHintSeen(gameKey: String) {
        viewModelScope.launch { preferences.markGameHintSeen(gameKey) }
    }

    fun recordGearTrigger(delta: Long = 1L) {
        _gearSessionCount.value += delta
        _gearTodayCount.value += delta
        _gearTotalCount.value += delta
        pendingGearDelta += delta
        scheduleCountFlush()
    }

    fun clearGearCounts() {
        pendingGearDelta = 0L
        _gearSessionCount.value = 0L
        _gearTodayCount.value = 0L
        _gearTotalCount.value = 0L
        viewModelScope.launch { preferences.clearGearCounts() }
    }

    fun recordBubblePop(delta: Long = 1L) {
        _bubbleSessionCount.value += delta
        _bubbleTodayCount.value += delta
        _bubbleTotalCount.value += delta
        pendingBubbleDelta += delta
        scheduleCountFlush()
    }

    fun clearBubbleCounts() {
        pendingBubbleDelta = 0L
        _bubbleSessionCount.value = 0L
        _bubbleTodayCount.value = 0L
        _bubbleTotalCount.value = 0L
        viewModelScope.launch { preferences.clearBubbleCounts() }
    }

    private fun scheduleCountFlush() {
        countFlushJob?.cancel()
        countFlushJob = viewModelScope.launch {
            delay(250L)
            flushPendingCountsNow()
        }
    }

    private fun flushPendingCountsNow() {
        val gearDelta = pendingGearDelta
        val bubbleDelta = pendingBubbleDelta
        pendingGearDelta = 0L
        pendingBubbleDelta = 0L
        if (gearDelta > 0L || bubbleDelta > 0L) {
            viewModelScope.launch {
                if (gearDelta > 0L) preferences.incrementGearCount(gearDelta)
                if (bubbleDelta > 0L) preferences.incrementBubbleCount(bubbleDelta)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        flushPendingCountsNow()
        hapticEngine.cancelAll()
        audioEngine.release()
    }
}
