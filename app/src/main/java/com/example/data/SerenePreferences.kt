package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.audio.AmbientSoundscape
import com.example.audio.ParticleTimbre
import com.example.audio.StereoMode
import com.example.audio.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Context.sereneDataStore: DataStore<Preferences> by preferencesDataStore(name = "serene_prefs")

data class SereneSettingsState(
    val themeMode: ThemeMode = ThemeMode.WARM_CREAM,
    val stereoMode: StereoMode = StereoMode.AUTO,
    val soundscape: AmbientSoundscape = AmbientSoundscape.NONE,
    val ambientVolume: Float = 0.45f,
    val sleepTimerMinutes: Int = 15,
    val hapticsEnabled: Boolean = true,
    val gearShakeEnabled: Boolean = false,
    val gearTodayCount: Long = 0L,
    val gearTotalCount: Long = 0L,
    val bubbleTodayCount: Long = 0L,
    val bubbleTotalCount: Long = 0L,
    val bubbleSoundId: String = "DEFAULT_BUBBLE",
    val bubbleRadiusDp: Float = 25f,
    val bubbleVolume: Float = 0.90f,
    val bubbleModeId: String = "regular",
    val bubbleFallingSpeed: Float = 1.0f,
    val particleTimbreId: String = ParticleTimbre.HARP.id,
    val particlePaletteIdx: Int = 0,
    val particleSharpness: Float = 0.30f,
    val particleRandomTimbre: Boolean = true,
    val particleRandomPalette: Boolean = true,
    val particleRandomSharpness: Boolean = true,
    val waterPebbleCount: Int = 36,
    val waterSensitivity: Float = 2.2f,
    val waterStoneSoundId: String = "DEFAULT_STONE",
    val waterWallSoundId: String = "DEFAULT_WALL",
    val seenHintGears: Boolean = false,
    val seenHintBubbles: Boolean = false,
    val seenHintParticles: Boolean = false,
    val seenHintWater: Boolean = false
)

class SerenePreferences(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val STEREO_MODE = stringPreferencesKey("stereo_mode")
        val SOUNDSCAPE = stringPreferencesKey("soundscape")
        val AMBIENT_VOL = floatPreferencesKey("ambient_vol")
        val SLEEP_TIMER_MINUTES = intPreferencesKey("sleep_timer_minutes")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val GEAR_SHAKE_ENABLED = booleanPreferencesKey("gear_shake_enabled")

        val GEAR_TODAY_COUNT = longPreferencesKey("gear_today_count")
        val GEAR_TODAY_DATE = stringPreferencesKey("gear_today_date")
        val GEAR_TOTAL_COUNT = longPreferencesKey("gear_total_count")

        val BUBBLE_TODAY_COUNT = longPreferencesKey("bubble_today_count")
        val BUBBLE_TODAY_DATE = stringPreferencesKey("bubble_today_date")
        val BUBBLE_TOTAL_COUNT = longPreferencesKey("bubble_total_count")
        val BUBBLE_SOUND = stringPreferencesKey("bubble_sound")
        val BUBBLE_RADIUS_DP = floatPreferencesKey("bubble_radius_dp")
        val BUBBLE_VOLUME = floatPreferencesKey("bubble_volume")
        val BUBBLE_MODE = stringPreferencesKey("bubble_mode")
        val BUBBLE_FALLING_SPEED = floatPreferencesKey("bubble_falling_speed")

        val PARTICLE_TIMBRE_ID = stringPreferencesKey("particle_timbre_id")
        val PARTICLE_PALETTE_IDX = intPreferencesKey("particle_palette_idx")
        val PARTICLE_SHARPNESS = floatPreferencesKey("particle_sharpness")
        val PARTICLE_RANDOM_TIMBRE = booleanPreferencesKey("particle_random_timbre")
        val PARTICLE_RANDOM_PALETTE = booleanPreferencesKey("particle_random_palette")
        val PARTICLE_RANDOM_SHARPNESS = booleanPreferencesKey("particle_random_sharpness")

        val GEARS_LAYOUT_JSON = stringPreferencesKey("gears_layout_json")
        val GEAR_PRESETS_JSON = stringPreferencesKey("gear_presets_json")

        val WATER_PEBBLE_COUNT = intPreferencesKey("water_pebble_count")
        val WATER_SENSITIVITY = floatPreferencesKey("water_sensitivity")
        val WATER_STONE_SOUND = stringPreferencesKey("water_stone_sound")
        val WATER_WALL_SOUND = stringPreferencesKey("water_wall_sound")

        val SEEN_HINT_GEARS = booleanPreferencesKey("seen_hint_gears")
        val SEEN_HINT_BUBBLES = booleanPreferencesKey("seen_hint_bubbles")
        val SEEN_HINT_PARTICLES = booleanPreferencesKey("seen_hint_particles")
        val SEEN_HINT_WATER = booleanPreferencesKey("seen_hint_water")
    }

    private fun currentDateKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    val gearsLayoutJson: Flow<String?> = context.sereneDataStore.data.map { prefs ->
        prefs[Keys.GEARS_LAYOUT_JSON]
    }

    val gearPresetsJson: Flow<String?> = context.sereneDataStore.data.map { prefs ->
        prefs[Keys.GEAR_PRESETS_JSON]
    }

    val settingsState: Flow<SereneSettingsState> = context.sereneDataStore.data.map { prefs ->
        val today = currentDateKey()
        val gearDate = prefs[Keys.GEAR_TODAY_DATE] ?: today
        val bubbleDate = prefs[Keys.BUBBLE_TODAY_DATE] ?: today

        SereneSettingsState(
            themeMode = ThemeMode.fromId(prefs[Keys.THEME_MODE] ?: ThemeMode.WARM_CREAM.id),
            stereoMode = StereoMode.fromId(prefs[Keys.STEREO_MODE] ?: StereoMode.AUTO.id),
            soundscape = AmbientSoundscape.fromId(prefs[Keys.SOUNDSCAPE] ?: AmbientSoundscape.NONE.id),
            ambientVolume = (prefs[Keys.AMBIENT_VOL] ?: 0.45f).coerceIn(0f, 1f),
            sleepTimerMinutes = (prefs[Keys.SLEEP_TIMER_MINUTES] ?: 15).coerceIn(5, 60),
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            gearShakeEnabled = prefs[Keys.GEAR_SHAKE_ENABLED] ?: false,
            gearTodayCount = if (gearDate == today) (prefs[Keys.GEAR_TODAY_COUNT] ?: 0L) else 0L,
            gearTotalCount = prefs[Keys.GEAR_TOTAL_COUNT] ?: 0L,
            bubbleTodayCount = if (bubbleDate == today) (prefs[Keys.BUBBLE_TODAY_COUNT] ?: 0L) else 0L,
            bubbleTotalCount = prefs[Keys.BUBBLE_TOTAL_COUNT] ?: 0L,
            bubbleSoundId = prefs[Keys.BUBBLE_SOUND] ?: "DEFAULT_BUBBLE",
            bubbleRadiusDp = (prefs[Keys.BUBBLE_RADIUS_DP] ?: 25f).coerceIn(16f, 42f),
            bubbleVolume = (prefs[Keys.BUBBLE_VOLUME] ?: 0.90f).coerceIn(0f, 1f),
            bubbleModeId = if (prefs[Keys.BUBBLE_MODE] == "falling") "falling" else "regular",
            bubbleFallingSpeed = (prefs[Keys.BUBBLE_FALLING_SPEED] ?: 1.0f).coerceIn(0.2f, 5.0f),
            particleTimbreId = ParticleTimbre.fromId(prefs[Keys.PARTICLE_TIMBRE_ID] ?: ParticleTimbre.HARP.id).id,
            particlePaletteIdx = (prefs[Keys.PARTICLE_PALETTE_IDX] ?: 0).coerceIn(0, 5),
            particleSharpness = (prefs[Keys.PARTICLE_SHARPNESS] ?: 0.30f).coerceIn(0f, 1f),
            particleRandomTimbre = prefs[Keys.PARTICLE_RANDOM_TIMBRE] ?: true,
            particleRandomPalette = prefs[Keys.PARTICLE_RANDOM_PALETTE] ?: true,
            particleRandomSharpness = prefs[Keys.PARTICLE_RANDOM_SHARPNESS] ?: true,
            waterPebbleCount = (prefs[Keys.WATER_PEBBLE_COUNT] ?: 36).coerceIn(16, 52),
            waterSensitivity = (prefs[Keys.WATER_SENSITIVITY] ?: 2.2f).coerceIn(0.4f, 2.2f),
            waterStoneSoundId = prefs[Keys.WATER_STONE_SOUND] ?: "DEFAULT_STONE",
            waterWallSoundId = prefs[Keys.WATER_WALL_SOUND] ?: "DEFAULT_WALL",
            seenHintGears = prefs[Keys.SEEN_HINT_GEARS] ?: false,
            seenHintBubbles = prefs[Keys.SEEN_HINT_BUBBLES] ?: false,
            seenHintParticles = prefs[Keys.SEEN_HINT_PARTICLES] ?: false,
            seenHintWater = prefs[Keys.SEEN_HINT_WATER] ?: false
        )
    }

    suspend fun saveGearsLayoutJson(json: String) {
        context.sereneDataStore.edit { it[Keys.GEARS_LAYOUT_JSON] = json }
    }

    suspend fun saveGearPresetsJson(json: String) {
        context.sereneDataStore.edit { it[Keys.GEAR_PRESETS_JSON] = json }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.sereneDataStore.edit { it[Keys.THEME_MODE] = mode.id }
    }

    suspend fun setStereoMode(mode: StereoMode) {
        context.sereneDataStore.edit { it[Keys.STEREO_MODE] = mode.id }
    }

    suspend fun setSoundscape(soundscape: AmbientSoundscape) {
        context.sereneDataStore.edit { it[Keys.SOUNDSCAPE] = soundscape.id }
    }

    suspend fun setAmbientVolume(volume: Float) {
        context.sereneDataStore.edit { it[Keys.AMBIENT_VOL] = volume.coerceIn(0f, 1f) }
    }

    suspend fun setSleepTimerMinutes(minutes: Int) {
        context.sereneDataStore.edit { it[Keys.SLEEP_TIMER_MINUTES] = minutes.coerceIn(5, 60) }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.sereneDataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setGearShakeEnabled(enabled: Boolean) {
        context.sereneDataStore.edit { it[Keys.GEAR_SHAKE_ENABLED] = enabled }
    }

    suspend fun setBubbleSound(id: String) {
        context.sereneDataStore.edit { it[Keys.BUBBLE_SOUND] = id }
    }

    suspend fun setBubbleRadiusDp(radiusDp: Float) {
        context.sereneDataStore.edit { it[Keys.BUBBLE_RADIUS_DP] = radiusDp.coerceIn(16f, 42f) }
    }

    suspend fun setBubbleVolume(volume: Float) {
        context.sereneDataStore.edit { it[Keys.BUBBLE_VOLUME] = volume.coerceIn(0f, 1f) }
    }

    suspend fun setBubbleMode(modeId: String) {
        context.sereneDataStore.edit {
            it[Keys.BUBBLE_MODE] = if (modeId == "falling") "falling" else "regular"
        }
    }

    suspend fun setBubbleFallingSpeed(speed: Float) {
        context.sereneDataStore.edit { it[Keys.BUBBLE_FALLING_SPEED] = speed.coerceIn(0.2f, 5.0f) }
    }

    suspend fun setParticleTimbreId(id: String) {
        context.sereneDataStore.edit { it[Keys.PARTICLE_TIMBRE_ID] = ParticleTimbre.fromId(id).id }
    }

    suspend fun setParticlePaletteIdx(idx: Int) {
        context.sereneDataStore.edit { it[Keys.PARTICLE_PALETTE_IDX] = idx.coerceIn(0, 5) }
    }

    suspend fun setParticleSharpness(sharpness: Float) {
        context.sereneDataStore.edit { it[Keys.PARTICLE_SHARPNESS] = sharpness.coerceIn(0f, 1f) }
    }

    suspend fun setParticleRandomTimbre(enabled: Boolean) {
        context.sereneDataStore.edit { it[Keys.PARTICLE_RANDOM_TIMBRE] = enabled }
    }

    suspend fun setParticleRandomPalette(enabled: Boolean) {
        context.sereneDataStore.edit { it[Keys.PARTICLE_RANDOM_PALETTE] = enabled }
    }

    suspend fun setParticleRandomSharpness(enabled: Boolean) {
        context.sereneDataStore.edit { it[Keys.PARTICLE_RANDOM_SHARPNESS] = enabled }
    }

    suspend fun setWaterPebbleCount(count: Int) {
        context.sereneDataStore.edit { it[Keys.WATER_PEBBLE_COUNT] = count.coerceIn(16, 52) }
    }

    suspend fun setWaterSensitivity(sensitivity: Float) {
        context.sereneDataStore.edit { it[Keys.WATER_SENSITIVITY] = sensitivity.coerceIn(0.4f, 2.2f) }
    }

    suspend fun setWaterStoneSound(id: String) {
        context.sereneDataStore.edit { it[Keys.WATER_STONE_SOUND] = id }
    }

    suspend fun setWaterWallSound(id: String) {
        context.sereneDataStore.edit { it[Keys.WATER_WALL_SOUND] = id }
    }

    suspend fun markGameHintSeen(gameKey: String) {
        val key = when (gameKey) {
            "gears" -> Keys.SEEN_HINT_GEARS
            "bubbles" -> Keys.SEEN_HINT_BUBBLES
            "particles" -> Keys.SEEN_HINT_PARTICLES
            "water" -> Keys.SEEN_HINT_WATER
            else -> return
        }
        context.sereneDataStore.edit { it[key] = true }
    }

    suspend fun incrementGearCount(delta: Long) {
        if (delta <= 0L) return
        val today = currentDateKey()
        context.sereneDataStore.edit { prefs ->
            val storedDate = prefs[Keys.GEAR_TODAY_DATE]
            val curToday = if (storedDate == today) (prefs[Keys.GEAR_TODAY_COUNT] ?: 0L) else 0L
            prefs[Keys.GEAR_TODAY_DATE] = today
            prefs[Keys.GEAR_TODAY_COUNT] = curToday + delta
            prefs[Keys.GEAR_TOTAL_COUNT] = (prefs[Keys.GEAR_TOTAL_COUNT] ?: 0L) + delta
        }
    }

    suspend fun clearGearCounts() {
        val today = currentDateKey()
        context.sereneDataStore.edit { prefs ->
            prefs[Keys.GEAR_TODAY_DATE] = today
            prefs[Keys.GEAR_TODAY_COUNT] = 0L
            prefs[Keys.GEAR_TOTAL_COUNT] = 0L
        }
    }

    suspend fun incrementBubbleCount(delta: Long) {
        if (delta <= 0L) return
        val today = currentDateKey()
        context.sereneDataStore.edit { prefs ->
            val storedDate = prefs[Keys.BUBBLE_TODAY_DATE]
            val curToday = if (storedDate == today) (prefs[Keys.BUBBLE_TODAY_COUNT] ?: 0L) else 0L
            prefs[Keys.BUBBLE_TODAY_DATE] = today
            prefs[Keys.BUBBLE_TODAY_COUNT] = curToday + delta
            prefs[Keys.BUBBLE_TOTAL_COUNT] = (prefs[Keys.BUBBLE_TOTAL_COUNT] ?: 0L) + delta
        }
    }

    suspend fun clearBubbleCounts() {
        val today = currentDateKey()
        context.sereneDataStore.edit { prefs ->
            prefs[Keys.BUBBLE_TODAY_DATE] = today
            prefs[Keys.BUBBLE_TODAY_COUNT] = 0L
            prefs[Keys.BUBBLE_TOTAL_COUNT] = 0L
        }
    }
}
