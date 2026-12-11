package com.example.ui.scenes.gears

import androidx.compose.ui.graphics.Color
import com.example.audio.AsmrTriggerSound
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

enum class GearType(
    val displayName: String,
    val description: String
) {
    NORMAL("平面齿轮", "支持正转与倒转双方向音效"),
    SPHERICAL("球形齿轮", "可全向旋转，支持正逆横竖四方向独立音效")
}

enum class GearSoundMode(
    val displayName: String,
    val description: String
) {
    SINGLE("单音效", "无论怎么拨动都只响同一音效"),
    MULTI("多音效", "按方向分别选2种或4种音效"),
    SWIPE_RANDOM("划动随机", "每次划到该齿轮时切换一次音效"),
    ALWAYS_RANDOM("时刻随机", "每次齿牙触发都随机切换音效")
}

enum class GearChannelMode(
    val displayName: String,
    val shortLabel: String,
    val description: String
) {
    POSITIONAL("按位置定位", "按位置", "根据齿轮在屏幕上的左右位置自然分布声像"),
    MONO_CENTER("不区分声道", "不区分", "左右声道均衡居中发声"),
    DIRECTIONAL_LR("正右逆左", "正右逆左", "正转用右声道，逆转用左声道"),
    SWIPE_RANDOM_LR("划动随机声道", "划动随机", "每次手指划动随机左或右声道"),
    ALWAYS_RANDOM_LR("时刻随机声道", "时刻随机", "每一次发声都随机左或右声道")
}

enum class GearSoundSlot(
    val sphericalLabel: String,
    val normalLabel: String
) {
    POS_H("正横转", "正转"),
    NEG_H("逆横转", "倒转"),
    POS_V("正竖转", "正竖转"),
    NEG_V("逆竖转", "逆竖转");

    fun labelFor(type: GearType): String =
        if (type == GearType.SPHERICAL) sphericalLabel else normalLabel

    companion object {
        fun slotsFor(type: GearType): List<GearSoundSlot> =
            if (type == GearType.SPHERICAL) entries else listOf(POS_H, NEG_H)
    }
}

data class GearPalette(
    val bodyLight: Color,
    val bodyMid: Color,
    val bodyDark: Color,
    val hubColor: Color,
    val accentColor: Color,
    val name: String
)

// Refined anodized metal, titanium, champagne brass & frosted ceramic finishes
val RefinedGearPalettes = listOf(
    GearPalette(
        bodyLight = Color(0xFFDADEE8),
        bodyMid = Color(0xFF9EA6B8),
        bodyDark = Color(0xFF5D6475),
        hubColor = Color(0xFFECEFF6),
        accentColor = Color(0xFF7986CB),
        name = "拉丝钛灰"
    ),
    GearPalette(
        bodyLight = Color(0xFFEBD9BE),
        bodyMid = Color(0xFFC2A882),
        bodyDark = Color(0xFF7A6345),
        hubColor = Color(0xFFF6EDE0),
        accentColor = Color(0xFFD4A259),
        name = "香槟精铜"
    ),
    GearPalette(
        bodyLight = Color(0xFFC9DCD9),
        bodyMid = Color(0xFF84A9A3),
        bodyDark = Color(0xFF476964),
        hubColor = Color(0xFFE9F2F0),
        accentColor = Color(0xFF4DB6AC),
        name = "青瓷氧化"
    ),
    GearPalette(
        bodyLight = Color(0xFFD9CEE2),
        bodyMid = Color(0xFF9A8BB0),
        bodyDark = Color(0xFF574B6B),
        hubColor = Color(0xFFF0EAF5),
        accentColor = Color(0xFF9575CD),
        name = "暮岩紫钢"
    ),
    GearPalette(
        bodyLight = Color(0xFFE6CECE),
        bodyMid = Color(0xFFB58E92),
        bodyDark = Color(0xFF6B4A4E),
        hubColor = Color(0xFFF6EAEB),
        accentColor = Color(0xFFE57373),
        name = "玫瑰镀金"
    ),
    GearPalette(
        bodyLight = Color(0xFF8C93A4),
        bodyMid = Color(0xFF4A5060),
        bodyDark = Color(0xFF222632),
        hubColor = Color(0xFFB8BFCE),
        accentColor = Color(0xFF64B5F6),
        name = "黑曜精钢"
    )
)

data class GearRipple(
    val xPx: Float,
    val yPx: Float,
    val baseRadiusPx: Float,
    val color: Color,
    var progress: Float = 0f
)

data class SnapResult(
    val normX: Float,
    val normY: Float,
    val snappedGridX: Float?,
    val snappedGridY: Float?,
    val blockedByOverlap: Boolean = false
)

class GearState(
    val id: Int,
    var normX: Float,
    var normY: Float,
    var gearType: GearType = GearType.NORMAL,
    var radiusDp: Float = 68f,
    var teethCount: Int = 16,
    var inertia: Float = 0.50f,          // Default 50% inertia
    var volume: Float = 0.90f,
    var sensitivityRange: Float = 2.1f,  // Default midpoint sensitivity range (1.0..3.2)
    var soundMode: GearSoundMode = GearSoundMode.SINGLE,
    var channelMode: GearChannelMode = GearChannelMode.POSITIONAL,
    var posHorizSound: AsmrTriggerSound = AsmrTriggerSound.WOODEN_FISH,
    var negHorizSound: AsmrTriggerSound = AsmrTriggerSound.WOODEN_FISH,
    var posVertSound: AsmrTriggerSound = AsmrTriggerSound.MECH_SWITCH,
    var negVertSound: AsmrTriggerSound = AsmrTriggerSound.MECH_SWITCH,
    var customPosHorizUri: String? = null,
    var customPosHorizName: String? = null,
    var customNegHorizUri: String? = null,
    var customNegHorizName: String? = null,
    var customPosVertUri: String? = null,
    var customPosVertName: String? = null,
    var customNegVertUri: String? = null,
    var customNegVertName: String? = null,
    var paletteIndex: Int = 0
) {
    // 2D rotation for NORMAL gear
    var angleDeg: Float = 0f
    var angularVelocity: Float = 0f
    var lastToothIndex: Int = 0

    // 3D rotation matrix & dual-axis angular velocities for SPHERICAL gear
    val rotMatrix: FloatArray = floatArrayOf(
        1f, 0f, 0f,
        0f, 1f, 0f,
        0f, 0f, 1f
    )
    var velYawDeg: Float = 0f
    var velPitchDeg: Float = 0f
    var horizAccumDeg: Float = 0f
    var vertAccumDeg: Float = 0f
    var lastHorizToothIdx: Int = 0
    var lastVertToothIdx: Int = 0

    // Direct finger drive state
    var activeDirectPointers: Int = 0
    var directDeltaDeg: Float = 0f
    var directDeltaYawDeg: Float = 0f
    var directDeltaPitchDeg: Float = 0f

    var pawlKick: Float = 0f
    var lastForce: Float = 0.5f

    // Runtime per-swipe random state for SWIPE_RANDOM & SWIPE_RANDOM_LR
    var currentSwipeSound: AsmrTriggerSound = posHorizSound
    var currentSwipePan: Float = 1f

    val isDirectDriven: Boolean
        get() = activeDirectPointers > 0

    fun rollSwipeSound() {
        val candidates = AsmrTriggerSound.entries.filter { it != currentSwipeSound }
        currentSwipeSound = if (candidates.isNotEmpty()) {
            candidates[kotlin.random.Random.nextInt(candidates.size)]
        } else {
            AsmrTriggerSound.entries.first()
        }
    }

    fun rollSwipePan() {
        currentSwipePan = if (kotlin.random.Random.nextBoolean()) 1f else -1f
    }

    val rpm: Int
        get() = if (gearType == GearType.SPHERICAL) {
            ((hypot(velYawDeg, velPitchDeg) / 360f) * 60f).toInt()
        } else {
            ((abs(angularVelocity) / 360f) * 60f).toInt()
        }

    fun soundFor(slot: GearSoundSlot): AsmrTriggerSound = when (slot) {
        GearSoundSlot.POS_H -> posHorizSound
        GearSoundSlot.NEG_H -> negHorizSound
        GearSoundSlot.POS_V -> posVertSound
        GearSoundSlot.NEG_V -> negVertSound
    }

    fun customUriFor(slot: GearSoundSlot): String? = when (slot) {
        GearSoundSlot.POS_H -> customPosHorizUri
        GearSoundSlot.NEG_H -> customNegHorizUri
        GearSoundSlot.POS_V -> customPosVertUri
        GearSoundSlot.NEG_V -> customNegVertUri
    }

    fun customNameFor(slot: GearSoundSlot): String? = when (slot) {
        GearSoundSlot.POS_H -> customPosHorizName
        GearSoundSlot.NEG_H -> customNegHorizName
        GearSoundSlot.POS_V -> customPosVertName
        GearSoundSlot.NEG_V -> customNegVertName
    }

    fun setBuiltInSound(slot: GearSoundSlot, sound: AsmrTriggerSound) {
        when (slot) {
            GearSoundSlot.POS_H -> {
                posHorizSound = sound
                customPosHorizUri = null
                customPosHorizName = null
            }
            GearSoundSlot.NEG_H -> {
                negHorizSound = sound
                customNegHorizUri = null
                customNegHorizName = null
            }
            GearSoundSlot.POS_V -> {
                posVertSound = sound
                customPosVertUri = null
                customPosVertName = null
            }
            GearSoundSlot.NEG_V -> {
                negVertSound = sound
                customNegVertUri = null
                customNegVertName = null
            }
        }
    }

    fun setCustomSound(slot: GearSoundSlot, uri: String, name: String) {
        when (slot) {
            GearSoundSlot.POS_H -> {
                customPosHorizUri = uri
                customPosHorizName = name
            }
            GearSoundSlot.NEG_H -> {
                customNegHorizUri = uri
                customNegHorizName = name
            }
            GearSoundSlot.POS_V -> {
                customPosVertUri = uri
                customPosVertName = name
            }
            GearSoundSlot.NEG_V -> {
                customNegVertUri = uri
                customNegVertName = name
            }
        }
    }

    fun allCustomUris(): List<String> = listOfNotNull(
        customPosHorizUri,
        customNegHorizUri,
        customPosVertUri,
        customNegVertUri
    )

    fun panForSlot(slot: GearSoundSlot): Float = when (channelMode) {
        GearChannelMode.POSITIONAL -> ((normX - 0.5f) * 2f).coerceIn(-0.92f, 0.92f)
        GearChannelMode.MONO_CENTER -> 0f
        GearChannelMode.DIRECTIONAL_LR -> when (slot) {
            GearSoundSlot.POS_H, GearSoundSlot.POS_V -> 1f
            GearSoundSlot.NEG_H, GearSoundSlot.NEG_V -> -1f
        }
        GearChannelMode.SWIPE_RANDOM_LR -> currentSwipePan
        GearChannelMode.ALWAYS_RANDOM_LR -> if (kotlin.random.Random.nextBoolean()) 1f else -1f
    }

    fun copyWithId(newId: Int): GearState = GearState(
        id = newId,
        normX = normX,
        normY = normY,
        gearType = gearType,
        radiusDp = radiusDp,
        teethCount = teethCount,
        inertia = inertia,
        volume = volume,
        sensitivityRange = sensitivityRange,
        soundMode = soundMode,
        channelMode = channelMode,
        posHorizSound = posHorizSound,
        negHorizSound = negHorizSound,
        posVertSound = posVertSound,
        negVertSound = negVertSound,
        customPosHorizUri = customPosHorizUri,
        customPosHorizName = customPosHorizName,
        customNegHorizUri = customNegHorizUri,
        customNegHorizName = customNegHorizName,
        customPosVertUri = customPosVertUri,
        customPosVertName = customPosVertName,
        customNegVertUri = customNegVertUri,
        customNegVertName = customNegVertName,
        paletteIndex = paletteIndex
    )
}

data class GearConfigSnapshot(
    val id: Int,
    val normX: Float,
    val gearType: GearType,
    val radiusDp: Float,
    val teethCount: Int,
    val inertia: Float,
    val volume: Float,
    val sensitivityRange: Float,
    val soundMode: GearSoundMode,
    val channelMode: GearChannelMode,
    val posHorizSound: AsmrTriggerSound,
    val negHorizSound: AsmrTriggerSound,
    val posVertSound: AsmrTriggerSound,
    val negVertSound: AsmrTriggerSound,
    val customPosHorizUri: String?,
    val customPosHorizName: String?,
    val customNegHorizUri: String?,
    val customNegHorizName: String?,
    val customPosVertUri: String?,
    val customPosVertName: String?,
    val customNegVertUri: String?,
    val customNegVertName: String?,
    val paletteIndex: Int,
    val rpm: Int
) {
    fun soundFor(slot: GearSoundSlot): AsmrTriggerSound = when (slot) {
        GearSoundSlot.POS_H -> posHorizSound
        GearSoundSlot.NEG_H -> negHorizSound
        GearSoundSlot.POS_V -> posVertSound
        GearSoundSlot.NEG_V -> negVertSound
    }

    fun customUriFor(slot: GearSoundSlot): String? = when (slot) {
        GearSoundSlot.POS_H -> customPosHorizUri
        GearSoundSlot.NEG_H -> customNegHorizUri
        GearSoundSlot.POS_V -> customPosVertUri
        GearSoundSlot.NEG_V -> customNegVertUri
    }

    fun customNameFor(slot: GearSoundSlot): String? = when (slot) {
        GearSoundSlot.POS_H -> customPosHorizName
        GearSoundSlot.NEG_H -> customNegHorizName
        GearSoundSlot.POS_V -> customPosVertName
        GearSoundSlot.NEG_V -> customNegVertName
    }

    fun soundDisplayNameFor(slot: GearSoundSlot): String =
        customNameFor(slot) ?: soundFor(slot).displayName

    fun panForSlot(slot: GearSoundSlot): Float = when (channelMode) {
        GearChannelMode.POSITIONAL -> ((normX - 0.5f) * 2f).coerceIn(-0.92f, 0.92f)
        GearChannelMode.MONO_CENTER -> 0f
        GearChannelMode.DIRECTIONAL_LR -> when (slot) {
            GearSoundSlot.POS_H, GearSoundSlot.POS_V -> 1f
            GearSoundSlot.NEG_H, GearSoundSlot.NEG_V -> -1f
        }
        GearChannelMode.SWIPE_RANDOM_LR,
        GearChannelMode.ALWAYS_RANDOM_LR -> if (kotlin.random.Random.nextBoolean()) 1f else -1f
    }

    fun conciseSummary(): String {
        val soundDesc = when (soundMode) {
            GearSoundMode.SINGLE -> soundDisplayNameFor(GearSoundSlot.POS_H)
            GearSoundMode.MULTI -> GearSoundSlot.slotsFor(gearType)
                .joinToString(" · ") { "${it.labelFor(gearType)}: ${soundDisplayNameFor(it)}" }
            GearSoundMode.SWIPE_RANDOM -> GearSoundMode.SWIPE_RANDOM.displayName
            GearSoundMode.ALWAYS_RANDOM -> GearSoundMode.ALWAYS_RANDOM.displayName
        }
        return if (channelMode == GearChannelMode.MONO_CENTER) {
            soundDesc
        } else {
            "${channelMode.displayName} · $soundDesc"
        }
    }
}

fun GearState.toSnapshot(): GearConfigSnapshot = GearConfigSnapshot(
    id = id,
    normX = normX,
    gearType = gearType,
    radiusDp = radiusDp,
    teethCount = teethCount,
    inertia = inertia,
    volume = volume,
    sensitivityRange = sensitivityRange,
    soundMode = soundMode,
    channelMode = channelMode,
    posHorizSound = posHorizSound,
    negHorizSound = negHorizSound,
    posVertSound = posVertSound,
    negVertSound = negVertSound,
    customPosHorizUri = customPosHorizUri,
    customPosHorizName = customPosHorizName,
    customNegHorizUri = customNegHorizUri,
    customNegHorizName = customNegHorizName,
    customPosVertUri = customPosVertUri,
    customPosVertName = customPosVertName,
    customNegVertUri = customNegVertUri,
    customNegVertName = customNegVertName,
    paletteIndex = paletteIndex,
    rpm = rpm
)

fun defaultInitialGears(): List<GearState> = listOf(
    GearState(
        id = 1,
        normX = 0.34f,
        normY = 0.34f,
        gearType = GearType.SPHERICAL,
        radiusDp = 76f,
        teethCount = 16,
        inertia = 0.50f,
        volume = 0.92f,
        sensitivityRange = 2.1f,
        posHorizSound = AsmrTriggerSound.WOODEN_FISH,
        negHorizSound = AsmrTriggerSound.BAMBOO_PICK,
        posVertSound = AsmrTriggerSound.MECH_SWITCH,
        negVertSound = AsmrTriggerSound.METAL_RATCHET,
        paletteIndex = 0
    ),
    GearState(
        id = 2,
        normX = 0.68f,
        normY = 0.52f,
        gearType = GearType.NORMAL,
        radiusDp = 64f,
        teethCount = 12,
        inertia = 0.50f,
        volume = 0.88f,
        sensitivityRange = 2.1f,
        posHorizSound = AsmrTriggerSound.GLASS_NAIL,
        negHorizSound = AsmrTriggerSound.CERAMIC_TAP,
        paletteIndex = 1
    ),
    GearState(
        id = 3,
        normX = 0.38f,
        normY = 0.72f,
        gearType = GearType.NORMAL,
        radiusDp = 68f,
        teethCount = 20,
        inertia = 0.50f,
        volume = 0.90f,
        sensitivityRange = 2.1f,
        posHorizSound = AsmrTriggerSound.QUARTZ_CLINK,
        negHorizSound = AsmrTriggerSound.TYPEWRITER_KEY,
        paletteIndex = 2
    )
)

object GearSerialization {
    fun toJson(gears: List<GearState>): String {
        val arr = JSONArray()
        for (g in gears) {
            val obj = JSONObject().apply {
                put("id", g.id)
                put("normX", g.normX.toDouble())
                put("normY", g.normY.toDouble())
                put("gearType", g.gearType.name)
                put("radiusDp", g.radiusDp.toDouble())
                put("teethCount", g.teethCount)
                put("inertia", g.inertia.toDouble())
                put("volume", g.volume.toDouble())
                put("sensitivityRange", g.sensitivityRange.toDouble())
                put("soundMode", g.soundMode.name)
                put("channelMode", g.channelMode.name)
                put("posHorizSound", g.posHorizSound.name)
                put("negHorizSound", g.negHorizSound.name)
                put("posVertSound", g.posVertSound.name)
                put("negVertSound", g.negVertSound.name)
                if (g.customPosHorizUri != null) put("customPosHorizUri", g.customPosHorizUri)
                if (g.customPosHorizName != null) put("customPosHorizName", g.customPosHorizName)
                if (g.customNegHorizUri != null) put("customNegHorizUri", g.customNegHorizUri)
                if (g.customNegHorizName != null) put("customNegHorizName", g.customNegHorizName)
                if (g.customPosVertUri != null) put("customPosVertUri", g.customPosVertUri)
                if (g.customPosVertName != null) put("customPosVertName", g.customPosVertName)
                if (g.customNegVertUri != null) put("customNegVertUri", g.customNegVertUri)
                if (g.customNegVertName != null) put("customNegVertName", g.customNegVertName)
                put("paletteIndex", g.paletteIndex)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    fun fromJson(json: String): List<GearState> {
        return try {
            val arr = JSONArray(json)
            fromJsonArray(arr)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun toJsonArray(gears: List<GearState>): JSONArray = JSONArray(toJson(gears))

    fun fromJsonArray(arr: JSONArray): List<GearState> {
        val result = mutableListOf<GearState>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val typeName = obj.optString("gearType", GearType.NORMAL.name)
            val type = GearType.entries.find { it.name == typeName } ?: GearType.NORMAL

            val legacyH = obj.optString("horizontalSound", AsmrTriggerSound.WOODEN_FISH.name)
            val legacyV = obj.optString("verticalSound", AsmrTriggerSound.MECH_SWITCH.name)

            val posH = findSound(obj.optString("posHorizSound").ifBlank { legacyH }, AsmrTriggerSound.WOODEN_FISH)
            val negH = findSound(obj.optString("negHorizSound").ifBlank { legacyH }, posH)
            val posV = findSound(obj.optString("posVertSound").ifBlank { legacyV }, AsmrTriggerSound.MECH_SWITCH)
            val negV = findSound(obj.optString("negVertSound").ifBlank { legacyV }, posV)

            val legacyCUriH = obj.optString("customHorizontalUri").ifBlank { null }
            val legacyCNameH = obj.optString("customHorizontalName").ifBlank { null }
            val legacyCUriV = obj.optString("customVerticalUri").ifBlank { null }
            val legacyCNameV = obj.optString("customVerticalName").ifBlank { null }

            val soundModeName = obj.optString("soundMode", "")
            val soundMode = if (soundModeName.isNotBlank()) {
                GearSoundMode.entries.find { it.name == soundModeName } ?: GearSoundMode.SINGLE
            } else if (obj.optBoolean("randomSoundEnabled", false)) {
                GearSoundMode.ALWAYS_RANDOM
            } else {
                GearSoundMode.SINGLE
            }

            val channelModeName = obj.optString("channelMode", "")
            val channelMode = if (channelModeName.isNotBlank()) {
                GearChannelMode.entries.find { it.name == channelModeName } ?: GearChannelMode.POSITIONAL
            } else if (obj.optBoolean("stereoChannelSplit", false)) {
                GearChannelMode.DIRECTIONAL_LR
            } else {
                GearChannelMode.POSITIONAL
            }

            result.add(
                GearState(
                    id = obj.optInt("id", i + 1),
                    normX = obj.optDouble("normX", 0.5).toFloat().coerceIn(0.10f, 0.90f),
                    normY = obj.optDouble("normY", 0.5).toFloat().coerceIn(0.14f, 0.88f),
                    gearType = type,
                    radiusDp = obj.optDouble("radiusDp", 68.0).toFloat().coerceIn(46f, 96f),
                    teethCount = obj.optInt("teethCount", 16).coerceIn(8, 28),
                    inertia = obj.optDouble("inertia", 0.50).toFloat().coerceIn(0f, 1.0f),
                    volume = obj.optDouble("volume", 0.9).toFloat().coerceIn(0f, 1f),
                    sensitivityRange = obj.optDouble("sensitivityRange", 2.1).toFloat().coerceIn(1.0f, 3.2f),
                    soundMode = soundMode,
                    channelMode = channelMode,
                    posHorizSound = posH,
                    negHorizSound = negH,
                    posVertSound = posV,
                    negVertSound = negV,
                    customPosHorizUri = obj.optString("customPosHorizUri").ifBlank { legacyCUriH },
                    customPosHorizName = obj.optString("customPosHorizName").ifBlank { legacyCNameH },
                    customNegHorizUri = obj.optString("customNegHorizUri").ifBlank { legacyCUriH },
                    customNegHorizName = obj.optString("customNegHorizName").ifBlank { legacyCNameH },
                    customPosVertUri = obj.optString("customPosVertUri").ifBlank { legacyCUriV },
                    customPosVertName = obj.optString("customPosVertName").ifBlank { legacyCNameV },
                    customNegVertUri = obj.optString("customNegVertUri").ifBlank { legacyCUriV },
                    customNegVertName = obj.optString("customNegVertName").ifBlank { legacyCNameV },
                    paletteIndex = obj.optInt("paletteIndex", i)
                )
            )
        }
        return result
    }

    private fun findSound(name: String, fallback: AsmrTriggerSound): AsmrTriggerSound {
        return AsmrTriggerSound.entries.find { it.name == name } ?: fallback
    }
}

data class GearPreset(
    val id: String,
    val name: String,
    val gears: List<GearState>
) {
    fun summaryText(): String {
        val sphereCount = gears.count { it.gearType == GearType.SPHERICAL }
        val normalCount = gears.size - sphereCount
        return buildString {
            append("${gears.size}个齿轮")
            if (sphereCount > 0 && normalCount > 0) append(" · ${sphereCount}球${normalCount}平")
            else if (sphereCount > 0) append(" · 球形")
            else if (normalCount > 0) append(" · 平面")
        }
    }
}

fun defaultGearPresets(): List<GearPreset> = listOf(
    GearPreset(
        id = "preset_zen_wood",
        name = "静心木鱼阵",
        gears = defaultInitialGears()
    ),
    GearPreset(
        id = "preset_precision_clock",
        name = "精密机械钟",
        gears = listOf(
            GearState(
                id = 1, normX = 0.30f, normY = 0.35f, gearType = GearType.NORMAL,
                radiusDp = 72f, teethCount = 24, inertia = 0.65f,
                posHorizSound = AsmrTriggerSound.METAL_RATCHET,
                negHorizSound = AsmrTriggerSound.MECH_SWITCH,
                paletteIndex = 5
            ),
            GearState(
                id = 2, normX = 0.68f, normY = 0.45f, gearType = GearType.NORMAL,
                radiusDp = 60f, teethCount = 16, inertia = 0.50f,
                posHorizSound = AsmrTriggerSound.TYPEWRITER_KEY,
                negHorizSound = AsmrTriggerSound.CAMERA_SHUTTER,
                paletteIndex = 0
            ),
            GearState(
                id = 3, normX = 0.44f, normY = 0.70f, gearType = GearType.NORMAL,
                radiusDp = 64f, teethCount = 12, inertia = 0.50f,
                posHorizSound = AsmrTriggerSound.COMB_FLICK,
                negHorizSound = AsmrTriggerSound.STEEL_RULER,
                paletteIndex = 1
            )
        )
    ),
    GearPreset(
        id = "preset_twin_spheres",
        name = "星辰双球",
        gears = listOf(
            GearState(
                id = 1, normX = 0.50f, normY = 0.34f, gearType = GearType.SPHERICAL,
                radiusDp = 82f, teethCount = 16, inertia = 0.60f,
                soundMode = GearSoundMode.MULTI,
                posHorizSound = AsmrTriggerSound.QUARTZ_CLINK,
                negHorizSound = AsmrTriggerSound.ICE_CLINK,
                posVertSound = AsmrTriggerSound.WATER_DROP,
                negVertSound = AsmrTriggerSound.BRASS_BELL,
                paletteIndex = 3
            ),
            GearState(
                id = 2, normX = 0.50f, normY = 0.67f, gearType = GearType.SPHERICAL,
                radiusDp = 76f, teethCount = 14, inertia = 0.55f,
                soundMode = GearSoundMode.MULTI,
                posHorizSound = AsmrTriggerSound.CERAMIC_TAP,
                negHorizSound = AsmrTriggerSound.GLASS_NAIL,
                posVertSound = AsmrTriggerSound.WOODEN_FISH,
                negVertSound = AsmrTriggerSound.XYLOPHONE_WOOD,
                paletteIndex = 2
            )
        )
    ),
    GearPreset(
        id = "preset_solo_meditation",
        name = "极简独轮",
        gears = listOf(
            GearState(
                id = 1, normX = 0.50f, normY = 0.50f, gearType = GearType.NORMAL,
                radiusDp = 86f, teethCount = 20, inertia = 0.65f,
                posHorizSound = AsmrTriggerSound.WOODEN_FISH,
                paletteIndex = 1
            )
        )
    )
)

object GearPresetSerialization {
    fun toJson(presets: List<GearPreset>): String {
        val arr = JSONArray()
        for (p in presets) {
            val obj = JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("gears", GearSerialization.toJsonArray(p.gears))
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    fun fromJson(json: String): List<GearPreset> {
        return try {
            val arr = JSONArray(json)
            val list = mutableListOf<GearPreset>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val id = obj.optString("id", "preset_$i")
                val name = obj.optString("name", "搭配 #${i + 1}")
                val gearsArr = obj.optJSONArray("gears") ?: JSONArray()
                val gears = GearSerialization.fromJsonArray(gearsArr)
                if (gears.isNotEmpty()) {
                    list.add(GearPreset(id = id, name = name, gears = gears))
                }
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }
}

data class DirectStepResult(
    val dYawDeg: Float = 0f,
    val dPitchDeg: Float = 0f,
    val dAngleDeg: Float = 0f
)

object GearPhysics {
    private val gridCols = floatArrayOf(0.22f, 0.36f, 0.50f, 0.64f, 0.78f)
    private val gridRows = floatArrayOf(0.24f, 0.39f, 0.54f, 0.69f, 0.82f)
    private const val MIN_GAP_DP = 8f
    private const val LN2 = 0.6931472f
    private const val MIN_HALF_LIFE_SEC = 0.045f
    private const val MAX_HALF_LIFE_SEC = 2.75f

    /**
     * Pure duration-linear damping:
     * Interpolates half-life linearly from ~0.045s (0%) to ~2.75s (100%, ~22%/s drop, ~20s coast),
     * so 50% gives ~10s coasting and 25% gives ~5s coasting.
     */
    fun computeDecayFactor(inertia: Float, dtSec: Float): Float {
        val u = inertia.coerceIn(0f, 1f)
        val halfLife = MIN_HALF_LIFE_SEC + (MAX_HALF_LIFE_SEC - MIN_HALF_LIFE_SEC) * u
        val decayRate = LN2 / halfLife
        return exp(-decayRate * dtSec)
    }

    /**
     * Enforces strict non-overlapping separation across all gears after adding or resizing.
     */
    fun resolveOverlapsFor(
        anchor: GearState,
        gears: List<GearState>,
        canvasWidthPx: Float,
        canvasHeightPx: Float,
        density: Float
    ) {
        if (canvasWidthPx <= 1f || canvasHeightPx <= 1f || gears.size <= 1) return
        val gapPx = MIN_GAP_DP * density
        repeat(5) {
            // First push neighbors away from anchor
            for (other in gears) {
                if (other.id == anchor.id) continue
                separatePair(
                    fixed = anchor,
                    movable = other,
                    canvasWidthPx = canvasWidthPx,
                    canvasHeightPx = canvasHeightPx,
                    density = density,
                    gapPx = gapPx
                )
            }
            // Then resolve any secondary collisions among all pairs
            for (i in 0 until gears.size) {
                for (j in i + 1 until gears.size) {
                    val a = gears[i]
                    val b = gears[j]
                    val fixed = if (b.id == anchor.id) b else a
                    val movable = if (b.id == anchor.id) a else b
                    separatePair(
                        fixed = fixed,
                        movable = movable,
                        canvasWidthPx = canvasWidthPx,
                        canvasHeightPx = canvasHeightPx,
                        density = density,
                        gapPx = gapPx
                    )
                }
            }
        }
    }

    private fun separatePair(
        fixed: GearState,
        movable: GearState,
        canvasWidthPx: Float,
        canvasHeightPx: Float,
        density: Float,
        gapPx: Float
    ) {
        val fx = fixed.normX * canvasWidthPx
        val fy = fixed.normY * canvasHeightPx
        val mx = movable.normX * canvasWidthPx
        val my = movable.normY * canvasHeightPx
        val targetDist = (fixed.radiusDp + movable.radiusDp) * density + gapPx
        val dx = mx - fx
        val dy = my - fy
        val dist = hypot(dx, dy)
        if (dist < targetDist - 0.5f) {
            val nx = if (dist > 1f) dx / dist else 1f
            val ny = if (dist > 1f) dy / dist else 0f
            val minMarginX = ((movable.radiusDp * density + 4f * density) / canvasWidthPx).coerceIn(0.08f, 0.42f)
            val minMarginY = ((movable.radiusDp * density + 4f * density) / canvasHeightPx).coerceIn(0.12f, 0.42f)
            movable.normX = ((fx + nx * targetDist) / canvasWidthPx).coerceIn(minMarginX, 1f - minMarginX)
            movable.normY = ((fy + ny * targetDist) / canvasHeightPx).coerceIn(minMarginY, 0.88f)
        }
    }

    /**
     * Finds a non-overlapping spot for a newly added gear by sampling candidate grid positions.
     */
    fun placeNewGearWithoutOverlap(
        newGear: GearState,
        existingGears: List<GearState>,
        canvasWidthPx: Float,
        canvasHeightPx: Float,
        density: Float
    ) {
        if (canvasWidthPx <= 1f || canvasHeightPx <= 1f) return
        val rNew = newGear.radiusDp * density
        val gapPx = MIN_GAP_DP * density
        var bestX = newGear.normX
        var bestY = newGear.normY
        var bestMinClearance = -Float.MAX_VALUE

        for (gy in listOf(0.26f, 0.42f, 0.58f, 0.72f)) {
            for (gx in listOf(0.24f, 0.50f, 0.76f, 0.36f, 0.64f)) {
                val px = gx * canvasWidthPx
                val py = gy * canvasHeightPx
                var minClear = Float.MAX_VALUE
                for (other in existingGears) {
                    if (other.id == newGear.id) continue
                    val dist = hypot(px - other.normX * canvasWidthPx, py - other.normY * canvasHeightPx)
                    val required = rNew + other.radiusDp * density + gapPx
                    val clear = dist - required
                    if (clear < minClear) minClear = clear
                }
                if (minClear >= 0f) {
                    newGear.normX = gx
                    newGear.normY = gy
                    return
                }
                if (minClear > bestMinClearance) {
                    bestMinClearance = minClear
                    bestX = gx
                    bestY = gy
                }
            }
        }
        newGear.normX = bestX
        newGear.normY = bestY
        resolveOverlapsFor(newGear, existingGears + newGear, canvasWidthPx, canvasHeightPx, density)
    }

    /**
     * Computes dragged gear position with soft grid alignment while strictly forbidding
     * stacking/overlapping with any other gear (no edge meshing).
     */
    fun computeNonOverlapPosition(
        dragged: GearState,
        allGears: List<GearState>,
        prevNormX: Float,
        prevNormY: Float,
        rawNormX: Float,
        rawNormY: Float,
        canvasWidthPx: Float,
        canvasHeightPx: Float,
        density: Float
    ): SnapResult {
        val rDragged = dragged.radiusDp * density
        val minMarginX = ((rDragged + 4f * density) / canvasWidthPx.coerceAtLeast(1f)).coerceIn(0.08f, 0.42f)
        val minMarginY = ((rDragged + 4f * density) / canvasHeightPx.coerceAtLeast(1f)).coerceIn(0.12f, 0.42f)

        var finalX = rawNormX.coerceIn(minMarginX, 1f - minMarginX)
        var finalY = rawNormY.coerceIn(minMarginY, 0.86f)

        // Soft center alignment guides (no gear-to-gear edge meshing)
        var snappedGridX: Float? = null
        var snappedGridY: Float? = null
        for (gx in gridCols) {
            if (abs(finalX - gx) <= 0.026f) {
                finalX = gx
                snappedGridX = gx
                break
            }
        }
        for (gy in gridRows) {
            if (abs(finalY - gy) <= 0.024f) {
                finalY = gy
                snappedGridY = gy
                break
            }
        }

        val gapPx = MIN_GAP_DP * density
        var px = finalX * canvasWidthPx
        var py = finalY * canvasHeightPx

        // Iterative push-out to prevent overlapping any other gear
        repeat(4) {
            for (other in allGears) {
                if (other.id == dragged.id) continue
                val ox = other.normX * canvasWidthPx
                val oy = other.normY * canvasHeightPx
                val minDist = rDragged + other.radiusDp * density + gapPx
                val dx = px - ox
                val dy = py - oy
                val dist = hypot(dx, dy)
                if (dist < minDist) {
                    val nx = if (dist > 1f) dx / dist else 1f
                    val ny = if (dist > 1f) dy / dist else 0f
                    px = ox + nx * minDist
                    py = oy + ny * minDist
                    px = (px / canvasWidthPx).coerceIn(minMarginX, 1f - minMarginX) * canvasWidthPx
                    py = (py / canvasHeightPx).coerceIn(minMarginY, 0.86f) * canvasHeightPx
                }
            }
        }

        // Verify no residual overlap in tight quarters; if trapped, keep previous valid coordinates
        for (other in allGears) {
            if (other.id == dragged.id) continue
            val ox = other.normX * canvasWidthPx
            val oy = other.normY * canvasHeightPx
            val hardMinDist = rDragged + other.radiusDp * density + gapPx * 0.4f
            if (hypot(px - ox, py - oy) < hardMinDist) {
                return SnapResult(
                    normX = prevNormX,
                    normY = prevNormY,
                    snappedGridX = null,
                    snappedGridY = null,
                    blockedByOverlap = true
                )
            }
        }

        finalX = (px / canvasWidthPx).coerceIn(minMarginX, 1f - minMarginX)
        finalY = (py / canvasHeightPx).coerceIn(minMarginY, 0.86f)
        if (snappedGridX != null && abs(finalX - snappedGridX) > 0.005f) snappedGridX = null
        if (snappedGridY != null && abs(finalY - snappedGridY) > 0.005f) snappedGridY = null

        return SnapResult(
            normX = finalX,
            normY = finalY,
            snappedGridX = snappedGridX,
            snappedGridY = snappedGridY,
            blockedByOverlap = false
        )
    }

    /**
     * Finger engages direct contact with touched gear: gently arrests residual free spin
     * to simulate resting a fingertip directly on the teeth.
     */
    fun engageFingerBrake(gear: GearState) {
        if (gear.gearType == GearType.SPHERICAL) {
            gear.velYawDeg *= 0.25f
            gear.velPitchDeg *= 0.25f
        } else {
            gear.angularVelocity *= 0.25f
        }
    }

    /**
     * Direct-drive step while finger moves over or near a gear:
     * - Touched gear rotates 1:1 with the finger's arc/sweep displacement immediately.
     * - Distant gears inside sensitivityRange receive soft proximity impulse.
     */
    fun applyDirectMotion(
        gear: GearState,
        isDirectContact: Boolean,
        pointerX: Float,
        pointerY: Float,
        dx: Float,
        dy: Float,
        canvasWidthPx: Float,
        canvasHeightPx: Float,
        density: Float,
        dtSec: Float
    ): DirectStepResult {
        val swipeDist = hypot(dx, dy)
        if (swipeDist < 0.25f) return DirectStepResult()

        val cx = gear.normX * canvasWidthPx
        val cy = gear.normY * canvasHeightPx
        val rPx = max(gear.radiusDp * density, 36f)
        val relX = pointerX - cx
        val relY = pointerY - cy
        val dist = hypot(relX, relY)
        val isHorizontalDominant = abs(dx) >= abs(dy)
        val safeDt = dtSec.coerceIn(0.005f, 0.04f)

        if (isDirectContact) {
            if (gear.gearType == GearType.SPHERICAL) {
                val degPerPx = (180f / PI.toFloat()) / rPx * 1.45f
                val dYaw = dx * degPerPx
                val dPitch = -dy * degPerPx
                rotateMatrix3D(gear.rotMatrix, dYaw, dPitch)
                gear.horizAccumDeg += dYaw
                gear.vertAccumDeg += dPitch
                gear.directDeltaYawDeg += dYaw
                gear.directDeltaPitchDeg += dPitch
                return DirectStepResult(dYawDeg = dYaw, dPitchDeg = dPitch)
            } else {
                val cross = (relX * dy - relY * dx) / max(rPx * 0.55f, 1f)
                val straightDrive = if (isHorizontalDominant) dx else -dy
                val drivePx = if (dist > rPx * 0.28f && abs(cross) > abs(straightDrive) * 0.35f) {
                    cross
                } else {
                    straightDrive * 0.85f + cross * 0.35f
                }
                val dAngle = (drivePx / rPx) * (180f / PI.toFloat()) * 1.35f
                gear.angleDeg += dAngle
                gear.directDeltaDeg += dAngle
                return DirectStepResult(dAngleDeg = dAngle)
            }
        } else {
            val influenceRadius = rPx * gear.sensitivityRange.coerceIn(1.0f, 3.5f)
            if (dist <= influenceRadius) {
                val proximity = 1f - ((dist - rPx * 1.15f) / (influenceRadius - rPx * 1.15f).coerceAtLeast(1f)).coerceIn(0f, 1f)
                val speedFactor = (swipeDist / safeDt).coerceAtMost(4200f)
                val massFactor = 1.0f
                if (gear.gearType == GearType.SPHERICAL) {
                    val scale = (180f / PI.toFloat()) / rPx * (1.25f + speedFactor / 1900f) * proximity * massFactor * 9f
                    gear.velYawDeg = (gear.velYawDeg + dx * scale).coerceIn(-2200f, 2200f)
                    gear.velPitchDeg = (gear.velPitchDeg - dy * scale).coerceIn(-2200f, 2200f)
                } else {
                    val cross = (relX * dy - relY * dx) / max(rPx * 0.5f, 1f)
                    val straightDrive = if (isHorizontalDominant) dx else -dy
                    val combinedDrive = if (abs(cross) > abs(straightDrive) * 0.4f) cross else straightDrive * 0.9f + cross * 0.35f
                    val deltaVel = (combinedDrive / rPx) * (180f / PI.toFloat()) * (1.25f + speedFactor / 1900f) * proximity * massFactor
                    gear.angularVelocity = (gear.angularVelocity + deltaVel * 10f).coerceIn(-2400f, 2400f)
                }
            }
            return DirectStepResult()
        }
    }

    /**
     * Imparts tracked release velocity directly to free-spinning coasting velocity when finger lifts,
     * decoupled from inertia so initial spin speed matches user swipe speed consistently.
     */
    fun releaseDirectVelocity(
        gear: GearState,
        releaseAngVelDeg: Float,
        releaseYawDeg: Float,
        releasePitchDeg: Float
    ) {
        val boost = 1.0f
        if (gear.gearType == GearType.SPHERICAL) {
            if (abs(releaseYawDeg) > 15f || abs(releasePitchDeg) > 15f) {
                gear.velYawDeg = (gear.velYawDeg + releaseYawDeg * boost).coerceIn(-2400f, 2400f)
                gear.velPitchDeg = (gear.velPitchDeg + releasePitchDeg * boost).coerceIn(-2400f, 2400f)
            }
        } else {
            if (abs(releaseAngVelDeg) > 15f) {
                gear.angularVelocity = (gear.angularVelocity + releaseAngVelDeg * boost).coerceIn(-2400f, 2400f)
            }
        }
    }

    /**
     * Steps every gear independently (no meshing between gears) and emits
     * directional tooth ticks (2 directions for NORMAL, 4 directions for SPHERICAL).
     */
    fun stepGears(
        gears: List<GearState>,
        ripples: MutableList<GearRipple>,
        canvasWidthPx: Float,
        canvasHeightPx: Float,
        density: Float,
        dtSec: Float,
        onToothTick: (gear: GearState, slot: GearSoundSlot, force: Float, delayMs: Float) -> Unit
    ) {
        val safeDt = dtSec.coerceIn(0.001f, 0.05f)

        for (gear in gears) {
            val toothStep = 360f / gear.teethCount.coerceAtLeast(6)
            val decayFactor = computeDecayFactor(gear.inertia, safeDt)

            if (gear.gearType == GearType.SPHERICAL) {
                if (!gear.isDirectDriven) {
                    val totalSpeed = hypot(gear.velYawDeg, gear.velPitchDeg)
                    if (totalSpeed > 1.5f) {
                        val dYaw = gear.velYawDeg * safeDt
                        val dPitch = gear.velPitchDeg * safeDt

                        rotateMatrix3D(gear.rotMatrix, dYaw, dPitch)
                        gear.horizAccumDeg += dYaw
                        gear.vertAccumDeg += dPitch

                        val detentTail = if (totalSpeed < 32f) {
                            exp(-1.5f * ((32f - totalSpeed) / 32f) * safeDt)
                        } else 1f
                        val totalDecay = decayFactor * detentTail
                        gear.velYawDeg *= totalDecay
                        gear.velPitchDeg *= totalDecay
                        if (hypot(gear.velYawDeg, gear.velPitchDeg) < 3.5f) {
                            gear.velYawDeg = 0f
                            gear.velPitchDeg = 0f
                        }
                    } else {
                        gear.velYawDeg = 0f
                        gear.velPitchDeg = 0f
                    }
                }

                val instantSpeed = if (gear.isDirectDriven) {
                    hypot(gear.directDeltaYawDeg, gear.directDeltaPitchDeg) / safeDt
                } else {
                    hypot(gear.velYawDeg, gear.velPitchDeg)
                }
                val force = (instantSpeed / 850f).coerceIn(0.22f, 1.0f)
                val frameMs = safeDt * 1000f

                val newH = floor(gear.horizAccumDeg / toothStep).toInt()
                val deltaH = newH - gear.lastHorizToothIdx
                if (deltaH != 0) {
                    gear.lastHorizToothIdx = newH
                    val slot = if (deltaH > 0) GearSoundSlot.POS_H else GearSoundSlot.NEG_H
                    gear.lastForce = force
                    gear.pawlKick = 1f
                    val emitCount = abs(deltaH).coerceAtMost(4)
                    for (k in 0 until emitCount) {
                        val delayMs = (k.toFloat() / emitCount) * frameMs
                        onToothTick(gear, slot, force, delayMs)
                    }
                    spawnRipple(gear, ripples, canvasWidthPx, canvasHeightPx, density)
                }

                val newV = floor(gear.vertAccumDeg / toothStep).toInt()
                val deltaV = newV - gear.lastVertToothIdx
                if (deltaV != 0) {
                    gear.lastVertToothIdx = newV
                    val slot = if (deltaV > 0) GearSoundSlot.POS_V else GearSoundSlot.NEG_V
                    gear.lastForce = force
                    gear.pawlKick = 1f
                    val emitCount = abs(deltaV).coerceAtMost(4)
                    for (k in 0 until emitCount) {
                        val delayMs = (k.toFloat() / emitCount) * frameMs
                        onToothTick(gear, slot, force, delayMs)
                    }
                    spawnRipple(gear, ripples, canvasWidthPx, canvasHeightPx, density)
                }
            } else {
                if (!gear.isDirectDriven) {
                    val speed = abs(gear.angularVelocity)
                    if (speed > 1.5f) {
                        gear.angleDeg += gear.angularVelocity * safeDt
                        val detentTail = if (speed < 32f) {
                            exp(-1.5f * ((32f - speed) / 32f) * safeDt)
                        } else 1f
                        gear.angularVelocity *= decayFactor * detentTail
                        if (abs(gear.angularVelocity) < 3.5f) {
                            gear.angularVelocity = 0f
                        }
                    } else {
                        gear.angularVelocity = 0f
                    }
                }

                val frameMs = safeDt * 1000f
                val newToothIndex = floor(gear.angleDeg / toothStep).toInt()
                val deltaTeeth = newToothIndex - gear.lastToothIndex
                if (deltaTeeth != 0) {
                    gear.lastToothIndex = newToothIndex
                    val slot = if (deltaTeeth > 0) GearSoundSlot.POS_H else GearSoundSlot.NEG_H
                    val instantSpeed = if (gear.isDirectDriven) {
                        abs(gear.directDeltaDeg) / safeDt
                    } else {
                        abs(gear.angularVelocity)
                    }
                    val force = (instantSpeed / 850f).coerceIn(0.22f, 1.0f)
                    gear.lastForce = force
                    gear.pawlKick = 1f
                    val emitCount = abs(deltaTeeth).coerceAtMost(4)
                    for (k in 0 until emitCount) {
                        val delayMs = (k.toFloat() / emitCount) * frameMs
                        onToothTick(gear, slot, force, delayMs)
                    }
                    spawnRipple(gear, ripples, canvasWidthPx, canvasHeightPx, density)
                }
            }

            gear.directDeltaDeg = 0f
            gear.directDeltaYawDeg = 0f
            gear.directDeltaPitchDeg = 0f

            if (gear.pawlKick > 0f) {
                gear.pawlKick = (gear.pawlKick - safeDt * 7.5f).coerceAtLeast(0f)
            }
        }

        val rippleIter = ripples.iterator()
        while (rippleIter.hasNext()) {
            val r = rippleIter.next()
            r.progress += safeDt * 2.2f
            if (r.progress >= 1f) rippleIter.remove()
        }
    }

    private fun spawnRipple(
        gear: GearState,
        ripples: MutableList<GearRipple>,
        canvasWidthPx: Float,
        canvasHeightPx: Float,
        density: Float
    ) {
        if (ripples.size >= 24) return
        val palette = RefinedGearPalettes[gear.paletteIndex % RefinedGearPalettes.size]
        ripples.add(
            GearRipple(
                xPx = gear.normX * canvasWidthPx,
                yPx = gear.normY * canvasHeightPx,
                baseRadiusPx = gear.radiusDp * density,
                color = palette.accentColor,
                progress = 0f
            )
        )
    }

    fun applySwipeImpulse(
        gears: List<GearState>,
        pointerX: Float,
        pointerY: Float,
        dx: Float,
        dy: Float,
        canvasWidthPx: Float,
        canvasHeightPx: Float,
        density: Float,
        dtSec: Float
    ) {
        val swipeDist = hypot(dx, dy)
        if (swipeDist < 0.5f) return

        val isHorizontalDominant = abs(dx) >= abs(dy)
        val safeDt = dtSec.coerceIn(0.008f, 0.04f)
        val speedFactor = (swipeDist / safeDt).coerceAtMost(4200f)

        for (gear in gears) {
            val cx = gear.normX * canvasWidthPx
            val cy = gear.normY * canvasHeightPx
            val rPx = gear.radiusDp * density
            val relX = pointerX - cx
            val relY = pointerY - cy
            val dist = hypot(relX, relY)
            val influenceRadius = rPx * gear.sensitivityRange.coerceIn(1.0f, 3.5f)

            if (dist <= influenceRadius) {
                val proximity = if (dist <= rPx * 1.05f) {
                    1.0f
                } else {
                    1f - ((dist - rPx * 1.05f) / (influenceRadius - rPx * 1.05f).coerceAtLeast(1f)).coerceIn(0f, 1f)
                }
                val massFactor = 1.0f

                if (gear.gearType == GearType.SPHERICAL) {
                    val scale = (180f / PI.toFloat()) / max(rPx, 40f) *
                        (1.5f + speedFactor / 1800f) * proximity * massFactor * 11f
                    gear.velYawDeg = (gear.velYawDeg + dx * scale).coerceIn(-2200f, 2200f)
                    gear.velPitchDeg = (gear.velPitchDeg - dy * scale).coerceIn(-2200f, 2200f)
                } else {
                    val cross = (relX * dy - relY * dx) / max(rPx * 0.5f, 1f)
                    val straightDrive = if (isHorizontalDominant) dx else -dy
                    val combinedDrive = if (abs(cross) > abs(straightDrive) * 0.4f) cross else straightDrive * 0.9f + cross * 0.35f
                    val deltaVel = (combinedDrive / max(rPx, 40f)) * (180f / PI.toFloat()) *
                        (1.5f + speedFactor / 1800f) * proximity * massFactor
                    gear.angularVelocity = (gear.angularVelocity + deltaVel * 12f).coerceIn(-2400f, 2400f)
                }
            }
        }
    }

    fun findGearAt(
        gears: List<GearState>,
        x: Float,
        y: Float,
        canvasWidthPx: Float,
        canvasHeightPx: Float,
        density: Float
    ): GearState? {
        return gears.asReversed().firstOrNull { gear ->
            val cx = gear.normX * canvasWidthPx
            val cy = gear.normY * canvasHeightPx
            val rPx = gear.radiusDp * density
            hypot(x - cx, y - cy) <= rPx * 1.15f
        }
    }

    /**
     * Multiplies 3x3 rotation matrix by Y-axis yaw and X-axis pitch rotations,
     * and re-orthonormalizes to prevent numerical drift.
     */
    private fun rotateMatrix3D(m: FloatArray, dYawDeg: Float, dPitchDeg: Float) {
        val ry = dYawDeg * (PI / 180.0)
        val rx = dPitchDeg * (PI / 180.0)
        val cy = cos(ry).toFloat(); val sy = sin(ry).toFloat()
        val cx = cos(rx).toFloat(); val sx = sin(rx).toFloat()

        val r00 = cy; val r01 = sy * sx; val r02 = sy * cx
        val r10 = 0f; val r11 = cx; val r12 = -sx
        val r20 = -sy; val r21 = cy * sx; val r22 = cy * cx

        val m00 = m[0]; val m01 = m[1]; val m02 = m[2]
        val m10 = m[3]; val m11 = m[4]; val m12 = m[5]
        val m20 = m[6]; val m21 = m[7]; val m22 = m[8]

        m[0] = r00 * m00 + r01 * m10 + r02 * m20
        m[1] = r00 * m01 + r01 * m11 + r02 * m21
        m[2] = r00 * m02 + r01 * m12 + r02 * m22

        m[3] = r10 * m00 + r11 * m10 + r12 * m20
        m[4] = r10 * m01 + r11 * m11 + r12 * m21
        m[5] = r10 * m02 + r11 * m12 + r12 * m22

        m[6] = r20 * m00 + r21 * m10 + r22 * m20
        m[7] = r20 * m01 + r21 * m11 + r22 * m21
        m[8] = r20 * m02 + r21 * m12 + r22 * m22

        val n0 = sqrt(m[0] * m[0] + m[3] * m[3] + m[6] * m[6]).coerceAtLeast(1e-5f)
        m[0] /= n0; m[3] /= n0; m[6] /= n0

        val dot01 = m[0] * m[1] + m[3] * m[4] + m[6] * m[7]
        m[1] -= dot01 * m[0]; m[4] -= dot01 * m[3]; m[7] -= dot01 * m[6]
        val n1 = sqrt(m[1] * m[1] + m[4] * m[4] + m[7] * m[7]).coerceAtLeast(1e-5f)
        m[1] /= n1; m[4] /= n1; m[7] /= n1

        m[2] = m[3] * m[7] - m[6] * m[4]
        m[5] = m[6] * m[1] - m[0] * m[7]
        m[8] = m[0] * m[4] - m[3] * m[1]
    }
}
