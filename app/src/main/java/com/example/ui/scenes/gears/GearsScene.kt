package com.example.ui.scenes.gears

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesomeMosaic
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.AsmrTriggerSound
import com.example.audio.HapticEngine
import com.example.audio.SereneAudioEngine
import com.example.audio.ThemeMode
import com.example.ui.components.BottomLeftSettingsButton
import com.example.ui.components.GameOnboardingHintOverlay
import com.example.ui.components.GamePosterDialog
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private data class PointerSession(
    val downPos: Offset,
    var lastMoveNanos: Long,
    var movedPastSlop: Boolean = false,
    val downGear: GearState? = null,
    val heldGears: MutableSet<GearState> = mutableSetOf(),
    val swipedGears: MutableSet<Int> = mutableSetOf(),
    val emaAngVel: MutableMap<Int, Float> = mutableMapOf(),
    val emaYawVel: MutableMap<Int, Float> = mutableMapOf(),
    val emaPitchVel: MutableMap<Int, Float> = mutableMapOf(),
    var isDraggingPosition: Boolean = false,
    var dragStartNormX: Float = 0f,
    var dragStartNormY: Float = 0f,
    var longPressJob: Job? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GearsScene(
    themeMode: ThemeMode,
    gears: SnapshotStateList<GearState>,
    selectedGearId: Int,
    onSelectGear: (Int) -> Unit,
    allocateGearId: () -> Int,
    onPersistGears: () -> Unit,
    presets: List<GearPreset>,
    onApplyPreset: (GearPreset) -> Unit,
    onSavePreset: (String) -> Unit,
    onDeletePreset: (String) -> Unit,
    onClearCanvas: () -> Unit,
    onClearCounts: () -> Unit,
    audioEngine: SereneAudioEngine,
    hapticEngine: HapticEngine,
    shakeEnabled: Boolean = false,
    onToggleShake: (Boolean) -> Unit = {},
    sessionTicks: Long,
    todayTicks: Long,
    totalTicks: Long,
    onGearTickTriggered: () -> Unit,
    shouldReopenSettings: Boolean = false,
    onSettingsReopened: () -> Unit = {},
    onOpenSoundPicker: (gear: GearState) -> Unit,
    showOnboardingHint: Boolean = false,
    onDismissOnboardingHint: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val touchSlopPx = 10f * density
    val scope = rememberCoroutineScope()
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val isDark = themeMode.isDark

    val ripples = remember { mutableStateListOf<GearRipple>() }
    val sphereScratch = remember { SphereRenderScratch() }
    var frameCounter by remember { mutableLongStateOf(0L) }
    val wakePhysicsLoop = remember { Channel<Unit>(Channel.CONFLATED) }
    val currentDismissHint by rememberUpdatedState(onDismissOnboardingHint)

    DisposableEffect(Unit) {
        onDispose {
            for (g in gears) g.activeDirectPointers = 0
            onPersistGears()
        }
    }

    var draggingGear by remember { mutableStateOf<GearState?>(null) }
    var isOverDeleteZone by remember { mutableStateOf(false) }
    var snappedGridX by remember { mutableStateOf<Float?>(null) }
    var snappedGridY by remember { mutableStateOf<Float?>(null) }

    var isSettingsSheetOpen by remember { mutableStateOf(false) }
    var sheetSnapshot by remember { mutableStateOf<GearConfigSnapshot?>(null) }
    var isWorkspaceSheetOpen by remember { mutableStateOf(false) }
    var isPosterDialogOpen by remember { mutableStateOf(false) }

    val blockShakeByOverlay by rememberUpdatedState(
        isSettingsSheetOpen || isWorkspaceSheetOpen || isPosterDialogOpen || draggingGear != null
    )
    val currentShakeEnabled by rememberUpdatedState(shakeEnabled)
    var lastShakeActivityMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var isHighRateShakeSensor by remember { mutableStateOf(true) }

    LaunchedEffect(shakeEnabled, lastShakeActivityMs) {
        if (shakeEnabled) {
            isHighRateShakeSensor = true
            delay(60_000L)
            isHighRateShakeSensor = false
        } else {
            isHighRateShakeSensor = true
        }
    }

    // Accelerometer shake-to-spin (only active when shakeEnabled == true; defaults to OFF)
    DisposableEffect(context, shakeEnabled, isHighRateShakeSensor) {
        if (!shakeEnabled) {
            return@DisposableEffect onDispose {}
        }
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accelSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var hasGravInit = false
        var gravX = 0f
        var gravY = 9.81f
        var gravZ = 0f
        var lastImpulseMs = 0L
        var lastBurstMs = 0L

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]

                if (!hasGravInit) {
                    gravX = x
                    gravY = y
                    gravZ = z
                    hasGravInit = true
                    return
                }

                val alpha = 0.14f
                gravX = gravX * (1f - alpha) + x * alpha
                gravY = gravY * (1f - alpha) + y * alpha
                gravZ = gravZ * (1f - alpha) + z * alpha

                if (!currentShakeEnabled || blockShakeByOverlay || gears.isEmpty()) return

                val linX = x - gravX
                val linY = y - gravY
                val linZ = z - gravZ
                val linearMag = hypot(hypot(linX, linY), linZ)

                if (linearMag > 2.2f) {
                    val nowMs = System.currentTimeMillis()
                    if (nowMs - lastImpulseMs < 85L) return
                    val isNewBurst = (nowMs - lastBurstMs) >= 450L
                    lastImpulseMs = nowMs
                    lastBurstMs = nowMs

                    val shakeStrength = ((linearMag - 2.0f) / 10.0f).coerceIn(0.18f, 2.0f)
                    val rng = Random(System.nanoTime())
                    for (g in gears) {
                        if (g.isDirectDriven) continue
                        if (isNewBurst) {
                            if (g.soundMode == GearSoundMode.SWIPE_RANDOM) g.rollSwipeSound()
                            if (g.channelMode == GearChannelMode.SWIPE_RANDOM_LR) g.rollSwipePan()
                        }
                        if (g.gearType == GearType.SPHERICAL) {
                            val yawKick = (-linX * 42f + (rng.nextFloat() - 0.5f) * 160f) * shakeStrength
                            val pitchKick = (linY * 42f + (rng.nextFloat() - 0.5f) * 160f) * shakeStrength
                            g.velYawDeg = (g.velYawDeg + yawKick).coerceIn(-2200f, 2200f)
                            g.velPitchDeg = (g.velPitchDeg + pitchKick).coerceIn(-2200f, 2200f)
                        } else {
                            val dir = when {
                                abs(linX) > 1.0f -> if (linX > 0f) 1f else -1f
                                abs(linY) > 1.0f -> if (linY > 0f) -1f else 1f
                                else -> if (g.id % 2 == 0) 1f else -1f
                            }
                            val speedKick = dir * (200f + 580f * shakeStrength)
                            g.angularVelocity = (g.angularVelocity + speedKick).coerceIn(-2400f, 2400f)
                        }
                    }
                    lastShakeActivityMs = System.currentTimeMillis()
                    isHighRateShakeSensor = true
                    hapticEngine.triggerGearTick((0.35f + shakeStrength * 0.35f).coerceIn(0.35f, 0.88f))
                    wakePhysicsLoop.trySend(Unit)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        if (accelSensor != null) {
            val samplingRate = if (isHighRateShakeSensor) SensorManager.SENSOR_DELAY_GAME else SensorManager.SENSOR_DELAY_NORMAL
            sensorManager.registerListener(listener, accelSensor, samplingRate)
        }
        onDispose {
            sensorManager?.unregisterListener(listener)
        }
    }

    LaunchedEffect(shouldReopenSettings) {
        if (shouldReopenSettings) {
            val target = gears.find { it.id == selectedGearId } ?: gears.firstOrNull()
            if (target != null) {
                onSelectGear(target.id)
                sheetSnapshot = target.toSnapshot()
                isSettingsSheetOpen = true
            }
            onSettingsReopened()
        }
    }

    LaunchedEffect(gears.size, gears.firstOrNull()?.id) {
        frameCounter++
        wakePhysicsLoop.trySend(Unit)
    }

    fun isGearPhysicsActive(): Boolean =
        draggingGear != null ||
            ripples.isNotEmpty() ||
            gears.any { g ->
                g.activeDirectPointers > 0 ||
                    g.pawlKick > 0f ||
                    abs(g.angularVelocity) > 0f ||
                    abs(g.velYawDeg) > 0f ||
                    abs(g.velPitchDeg) > 0f ||
                    g.directDeltaDeg != 0f ||
                    g.directDeltaYawDeg != 0f ||
                    g.directDeltaPitchDeg != 0f
            }

    // 60fps physics loop that suspends completely when all gears & ripples are stationary
    LaunchedEffect(canvasSize) {
        if (canvasSize.width == 0 || canvasSize.height == 0) return@LaunchedEffect
        var lastTimeNanos = withFrameNanos { it }
        while (true) {
            if (!isGearPhysicsActive()) {
                wakePhysicsLoop.receive()
                lastTimeNanos = withFrameNanos { it }
                continue
            }
            withFrameNanos { now ->
                val dt = ((now - lastTimeNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastTimeNanos = now

                GearPhysics.stepGears(
                    gears = gears,
                    ripples = ripples,
                    canvasWidthPx = canvasSize.width.toFloat(),
                    canvasHeightPx = canvasSize.height.toFloat(),
                    density = density,
                    dtSec = dt
                ) { gear, slot, force, delayMs ->
                    val sound = when (gear.soundMode) {
                        GearSoundMode.SINGLE -> gear.posHorizSound
                        GearSoundMode.MULTI -> gear.soundFor(slot)
                        GearSoundMode.SWIPE_RANDOM -> gear.currentSwipeSound
                        GearSoundMode.ALWAYS_RANDOM ->
                            AsmrTriggerSound.entries[Random.nextInt(AsmrTriggerSound.entries.size)]
                    }
                    val customUri = when (gear.soundMode) {
                        GearSoundMode.SINGLE -> gear.customPosHorizUri
                        GearSoundMode.MULTI -> gear.customUriFor(slot)
                        GearSoundMode.SWIPE_RANDOM,
                        GearSoundMode.ALWAYS_RANDOM -> null
                    }

                    audioEngine.playGearTrigger(
                        sound = sound,
                        customUri = customUri,
                        velocityFactor = force,
                        gearVolume = gear.volume,
                        delayMs = delayMs,
                        pan = gear.panForSlot(slot)
                    )
                    if (delayMs < 1f) {
                        hapticEngine.triggerGearTick(force)
                    }
                    onGearTickTriggered()
                }
                frameCounter++
            }
        }
    }

    val addNewGear: () -> Unit = {
        if (gears.size < 10) {
            val id = allocateGearId()
            val rng = Random(System.nanoTime())
            val randomType = if (rng.nextBoolean()) GearType.SPHERICAL else GearType.NORMAL
            val usedSounds = gears.flatMap {
                listOf(it.posHorizSound, it.negHorizSound, it.posVertSound, it.negVertSound)
            }.toSet()
            val unusedPool = AsmrTriggerSound.entries.filterNot { it in usedSounds }.shuffled(rng)
            val usedPool = AsmrTriggerSound.entries.filter { it in usedSounds }.shuffled(rng)
            val pool = unusedPool + usedPool
            val posH = pool[0]
            val negH = pool[1 % pool.size]
            val posV = pool[2 % pool.size]
            val negV = pool[3 % pool.size]
            val newGear = GearState(
                id = id,
                normX = 0.50f,
                normY = 0.48f,
                gearType = randomType,
                radiusDp = (54f + rng.nextFloat() * 24f),
                teethCount = listOf(12, 16, 20, 24)[rng.nextInt(4)],
                inertia = 0.50f,
                volume = 0.90f,
                sensitivityRange = 2.1f,
                soundMode = GearSoundMode.SINGLE,
                channelMode = GearChannelMode.POSITIONAL,
                posHorizSound = posH,
                negHorizSound = negH,
                posVertSound = posV,
                negVertSound = negV,
                paletteIndex = id % RefinedGearPalettes.size
            )
            if (canvasSize.width > 0 && canvasSize.height > 0) {
                GearPhysics.placeNewGearWithoutOverlap(
                    newGear = newGear,
                    existingGears = gears,
                    canvasWidthPx = canvasSize.width.toFloat(),
                    canvasHeightPx = canvasSize.height.toFloat(),
                    density = density
                )
            }
            gears.add(newGear)
            onSelectGear(newGear.id)
            frameCounter++
            wakePhysicsLoop.trySend(Unit)
            onPersistGears()
            audioEngine.playAsmrPreview(posH, pan = newGear.panForSlot(GearSoundSlot.POS_H))
            hapticEngine.triggerGearTick(0.75f)
            // Automatically enter the newly added gear's configuration sheet
            isWorkspaceSheetOpen = false
            sheetSnapshot = newGear.toSnapshot()
            isSettingsSheetOpen = true
        }
    }

    val bgModifier = when {
        themeMode == ThemeMode.NIGHT_BLACK -> Modifier.background(Color.Black)
        isDark -> Modifier.background(MaterialTheme.colorScheme.background)
        else -> Modifier.background(
            Brush.verticalGradient(
                colors = listOf(
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.36f),
                    MaterialTheme.colorScheme.background,
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.30f)
                )
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(bgModifier)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("gears_canvas")
                .onSizeChanged { canvasSize = it }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        val sessions = HashMap<PointerId, PointerSession>()
                        var lastCenterTapGearId: Int? = null
                        var lastCenterTapNanos = 0L
                        while (true) {
                            val event = awaitPointerEvent()
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val nowNanos = System.nanoTime()

                            for (change in event.changes) {
                                if (change.changedToDown()) {
                                    currentDismissHint()
                                    lastShakeActivityMs = System.currentTimeMillis()
                                    isHighRateShakeSensor = true
                                    wakePhysicsLoop.trySend(Unit)
                                    val downGear = GearPhysics.findGearAt(
                                        gears = gears,
                                        x = change.position.x,
                                        y = change.position.y,
                                        canvasWidthPx = w,
                                        canvasHeightPx = h,
                                        density = density
                                    )
                                    val held = mutableSetOf<GearState>()
                                    val swiped = mutableSetOf<Int>()
                                    for (g in gears) {
                                        if (draggingGear?.id == g.id) continue
                                        val cx = g.normX * w
                                        val cy = g.normY * h
                                        val rPx = g.radiusDp * density
                                        val dist = hypot(change.position.x - cx, change.position.y - cy)
                                        if (dist <= rPx * 1.18f) {
                                            GearPhysics.engageFingerBrake(g)
                                            g.activeDirectPointers++
                                            held.add(g)
                                        }
                                        if (dist <= rPx * g.sensitivityRange.coerceIn(1.0f, 3.5f)) {
                                            swiped.add(g.id)
                                            if (g.soundMode == GearSoundMode.SWIPE_RANDOM) {
                                                g.rollSwipeSound()
                                            }
                                            if (g.channelMode == GearChannelMode.SWIPE_RANDOM_LR) {
                                                g.rollSwipePan()
                                            }
                                        }
                                    }

                                    val session = PointerSession(
                                        downPos = change.position,
                                        lastMoveNanos = nowNanos,
                                        downGear = downGear,
                                        heldGears = held,
                                        swipedGears = swiped
                                    )

                                    val hitCenterDist = if (downGear != null) {
                                        hypot(change.position.x - downGear.normX * w, change.position.y - downGear.normY * h)
                                    } else Float.MAX_VALUE
                                    val nearCenter = downGear != null && hitCenterDist <= downGear.radiusDp * density * 0.72f

                                    if (nearCenter && draggingGear == null) {
                                        session.longPressJob = scope.launch {
                                            delay(280L)
                                            if (!session.movedPastSlop && draggingGear == null && sessions.containsKey(change.id)) {
                                                lastCenterTapGearId = null
                                                session.isDraggingPosition = true
                                                session.dragStartNormX = downGear.normX
                                                session.dragStartNormY = downGear.normY
                                                for (g in session.heldGears) {
                                                    g.activeDirectPointers = (g.activeDirectPointers - 1).coerceAtLeast(0)
                                                }
                                                session.heldGears.clear()
                                                draggingGear = downGear
                                                onSelectGear(downGear.id)
                                                hapticEngine.triggerOrbFeedback(heavy = true)
                                            }
                                        }
                                    }
                                    sessions[change.id] = session
                                } else if (!change.pressed) {
                                    val session = sessions.remove(change.id) ?: continue
                                    session.longPressJob?.cancel()

                                    if (session.isDraggingPosition && draggingGear != null) {
                                        val dragged = draggingGear!!
                                        if (isOverDeleteZone) {
                                            gears.remove(dragged)
                                            if (selectedGearId == dragged.id) {
                                                onSelectGear(gears.firstOrNull()?.id ?: -1)
                                            }
                                            hapticEngine.triggerGearTick(0.8f)
                                        } else {
                                            val verified = GearPhysics.computeNonOverlapPosition(
                                                dragged = dragged,
                                                allGears = gears,
                                                prevNormX = session.dragStartNormX,
                                                prevNormY = session.dragStartNormY,
                                                rawNormX = dragged.normX,
                                                rawNormY = dragged.normY,
                                                canvasWidthPx = w,
                                                canvasHeightPx = h,
                                                density = density
                                            )
                                            dragged.normX = verified.normX
                                            dragged.normY = verified.normY
                                        }
                                        draggingGear = null
                                        isOverDeleteZone = false
                                        snappedGridX = null
                                        snappedGridY = null
                                        frameCounter++
                                        onPersistGears()
                                    } else {
                                        val idleMs = (nowNanos - session.lastMoveNanos) / 1_000_000f
                                        val releaseFade = when {
                                            idleMs < 35f -> 1.0f
                                            idleMs < 100f -> 1f - (idleMs - 35f) / 65f
                                            else -> 0f
                                        }
                                        for (g in session.heldGears) {
                                            g.activeDirectPointers = (g.activeDirectPointers - 1).coerceAtLeast(0)
                                            if (session.movedPastSlop && releaseFade > 0.05f) {
                                                GearPhysics.releaseDirectVelocity(
                                                    gear = g,
                                                    releaseAngVelDeg = (session.emaAngVel[g.id] ?: 0f) * releaseFade,
                                                    releaseYawDeg = (session.emaYawVel[g.id] ?: 0f) * releaseFade,
                                                    releasePitchDeg = (session.emaPitchVel[g.id] ?: 0f) * releaseFade
                                                )
                                            }
                                        }
                                        session.heldGears.clear()
                                        wakePhysicsLoop.trySend(Unit)

                                        if (!session.movedPastSlop && session.downGear != null) {
                                            val tapped = session.downGear
                                            val hitCenterDist = hypot(
                                                change.position.x - tapped.normX * w,
                                                change.position.y - tapped.normY * h
                                            )
                                            val isCenterTap = hitCenterDist <= tapped.radiusDp * density * 0.78f
                                            if (isCenterTap && tapped.id == lastCenterTapGearId && (nowNanos - lastCenterTapNanos) <= 360_000_000L) {
                                                lastCenterTapGearId = null
                                                lastCenterTapNanos = 0L
                                                onSelectGear(tapped.id)
                                                sheetSnapshot = tapped.toSnapshot()
                                                isSettingsSheetOpen = true
                                                hapticEngine.triggerGearTick(0.65f)
                                            } else {
                                                if (isCenterTap) {
                                                    lastCenterTapGearId = tapped.id
                                                    lastCenterTapNanos = nowNanos
                                                } else {
                                                    lastCenterTapGearId = null
                                                }
                                                onSelectGear(tapped.id)
                                                hapticEngine.triggerGearTick(0.42f)
                                            }
                                        }
                                    }
                                    if (sessions.isEmpty()) {
                                        for (g in gears) g.activeDirectPointers = 0
                                    }
                                } else {
                                    val session = sessions[change.id] ?: continue
                                    val delta = change.position - change.previousPosition
                                    if (delta == Offset.Zero) continue
                                    change.consume()

                                    val totalDisp = hypot(
                                        change.position.x - session.downPos.x,
                                        change.position.y - session.downPos.y
                                    )
                                    if (totalDisp > touchSlopPx) {
                                        session.movedPastSlop = true
                                        lastCenterTapGearId = null
                                    }

                                    val dtSec = ((nowNanos - session.lastMoveNanos) / 1_000_000_000f).coerceIn(0.004f, 0.045f)
                                    session.lastMoveNanos = nowNanos

                                    if (session.isDraggingPosition && draggingGear != null) {
                                        val g = draggingGear!!
                                        val rawX = change.position.x / w
                                        val rawY = change.position.y / h
                                        isOverDeleteZone = rawY >= 0.85f
                                        if (isOverDeleteZone) {
                                            g.normX = rawX.coerceIn(0.12f, 0.88f)
                                            g.normY = rawY.coerceIn(0.16f, 0.92f)
                                            snappedGridX = null
                                            snappedGridY = null
                                        } else {
                                            val snap = GearPhysics.computeNonOverlapPosition(
                                                dragged = g,
                                                allGears = gears,
                                                prevNormX = g.normX,
                                                prevNormY = g.normY,
                                                rawNormX = rawX,
                                                rawNormY = rawY,
                                                canvasWidthPx = w,
                                                canvasHeightPx = h,
                                                density = density
                                            )
                                            g.normX = snap.normX
                                            g.normY = snap.normY
                                            snappedGridX = snap.snappedGridX
                                            snappedGridY = snap.snappedGridY
                                        }
                                        frameCounter++
                                    } else if (session.movedPastSlop) {
                                        for (g in gears) {
                                            if (draggingGear?.id == g.id) continue
                                            val cx = g.normX * w
                                            val cy = g.normY * h
                                            val rPx = g.radiusDp * density
                                            val dist = hypot(change.position.x - cx, change.position.y - cy)
                                            val inContact = g in session.heldGears || dist <= rPx * 1.18f
                                            val inInfluence = inContact || dist <= rPx * g.sensitivityRange.coerceIn(1.0f, 3.5f)

                                            if (inInfluence && g.id !in session.swipedGears) {
                                                session.swipedGears.add(g.id)
                                                if (g.soundMode == GearSoundMode.SWIPE_RANDOM) {
                                                    g.rollSwipeSound()
                                                }
                                                if (g.channelMode == GearChannelMode.SWIPE_RANDOM_LR) {
                                                    g.rollSwipePan()
                                                }
                                            }

                                            if (inContact && g !in session.heldGears) {
                                                session.heldGears.add(g)
                                                g.activeDirectPointers++
                                            }

                                            val stepRes = GearPhysics.applyDirectMotion(
                                                gear = g,
                                                isDirectContact = inContact,
                                                pointerX = change.position.x,
                                                pointerY = change.position.y,
                                                dx = delta.x,
                                                dy = delta.y,
                                                canvasWidthPx = w,
                                                canvasHeightPx = h,
                                                density = density,
                                                dtSec = dtSec
                                            )
                                            if (inContact) {
                                                val instAng = stepRes.dAngleDeg / dtSec
                                                val instYaw = stepRes.dYawDeg / dtSec
                                                val instPitch = stepRes.dPitchDeg / dtSec
                                                session.emaAngVel[g.id] = (session.emaAngVel[g.id] ?: instAng) * 0.45f + instAng * 0.55f
                                                session.emaYawVel[g.id] = (session.emaYawVel[g.id] ?: instYaw) * 0.45f + instYaw * 0.55f
                                                session.emaPitchVel[g.id] = (session.emaPitchVel[g.id] ?: instPitch) * 0.45f + instPitch * 0.55f
                                            }
                                        }
                                        frameCounter++
                                        wakePhysicsLoop.trySend(Unit)
                                    }
                                }
                            }
                        }
                    }
                }
        ) {
            val tick = frameCounter
            if (tick >= 0) {
                if (!isDark) drawSoftCanvasGrid()

                snappedGridX?.let { gx ->
                    drawLine(
                        color = Color(0xFF7986CB).copy(alpha = 0.35f),
                        start = Offset(gx * size.width, 0f),
                        end = Offset(gx * size.width, size.height),
                        strokeWidth = 1.4.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
                    )
                }
                snappedGridY?.let { gy ->
                    drawLine(
                        color = Color(0xFF7986CB).copy(alpha = 0.35f),
                        start = Offset(0f, gy * size.height),
                        end = Offset(size.width, gy * size.height),
                        strokeWidth = 1.4.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
                    )
                }

                for (ripple in ripples) {
                    val radius = ripple.baseRadiusPx * (1f + ripple.progress * 0.55f)
                    val alpha = (1f - ripple.progress) * 0.32f
                    drawCircle(
                        color = ripple.color.copy(alpha = alpha),
                        radius = radius,
                        center = Offset(ripple.xPx, ripple.yPx),
                        style = Stroke(width = (2.6f - ripple.progress * 1.8f).coerceAtLeast(1f) * density)
                    )
                }

                for (gear in gears) {
                    val cx = gear.normX * size.width
                    val cy = gear.normY * size.height
                    val isBeingDragged = draggingGear?.id == gear.id
                    val drawRadius = gear.radiusDp * density * (if (isBeingDragged) 1.07f else 1.0f)
                    val palette = RefinedGearPalettes[gear.paletteIndex % RefinedGearPalettes.size]
                    val isSelected = gear.id == selectedGearId

                    // Outer dashed ring marking sensitivity range boundary
                    drawCircle(
                        color = palette.accentColor.copy(alpha = if (isSelected || isBeingDragged) 0.36f else 0.18f),
                        radius = drawRadius * gear.sensitivityRange,
                        center = Offset(cx, cy),
                        style = Stroke(
                            width = 1.1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f * density, 6f * density))
                        )
                    )

                    if (gear.gearType == GearType.SPHERICAL) {
                        draw3DSphericalGear(
                            center = Offset(cx, cy),
                            radius = drawRadius,
                            teethCount = gear.teethCount,
                            rotMatrix = gear.rotMatrix,
                            rpm = gear.rpm,
                            velYaw = gear.velYawDeg,
                            velPitch = gear.velPitchDeg,
                            palette = palette,
                            isSelected = isSelected || isBeingDragged,
                            isLifted = isBeingDragged,
                            density = density,
                            scratch = sphereScratch
                        )
                    } else {
                        drawMachinedNormalGear(
                            center = Offset(cx, cy),
                            radius = drawRadius,
                            teethCount = gear.teethCount,
                            angleDeg = gear.angleDeg,
                            palette = palette,
                            isSelected = isSelected || isBeingDragged,
                            isLifted = isBeingDragged,
                            pawlKick = gear.pawlKick,
                            density = density
                        )
                    }
                }
            }
        }

        if (gears.isEmpty()) {
            Text(
                text = "画布已清空 · 点击左上角 + 添加齿轮或左下角选择预设搭配",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp)
            )
        }

        // Top-left '+' button aligned on exact same X coordinate (start = 18.dp, size = 48.dp) as BottomLeftSettingsButton
        val canAddGear = gears.size < 10
        val addButtonAccent = MaterialTheme.colorScheme.primary
        val addButtonBg = if (isDark) {
            Color(0xFF141724).copy(alpha = 0.85f)
        } else {
            MaterialTheme.colorScheme.surface.copy(alpha = 0.82f)
        }
        val addButtonTint = if (isDark) {
            Color.White.copy(alpha = if (canAddGear) 0.90f else 0.36f)
        } else {
            MaterialTheme.colorScheme.onSurface.copy(alpha = if (canAddGear) 1f else 0.38f)
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = 18.dp, top = 5.dp)
                .size(48.dp)
                .testTag("gears_top_add_button")
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            addButtonBg,
                            addButtonAccent.copy(alpha = if (canAddGear) 0.14f else 0.05f)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    color = if (isDark) {
                        Color.White.copy(alpha = if (canAddGear) 0.22f else 0.10f)
                    } else {
                        MaterialTheme.colorScheme.outline.copy(alpha = if (canAddGear) 0.50f else 0.22f)
                    },
                    shape = CircleShape
                )
                .clickable(enabled = canAddGear) {
                    currentDismissHint()
                    addNewGear()
                }
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = if (canAddGear) stringResource(R.string.gears_add) else "已达上限 (10个)",
                tint = addButtonTint,
                modifier = Modifier.size(22.dp)
            )
        }

        // Pure numeric counter at top: session / today / total (tap to open 3-option stats & poster dialog)
        Surface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 10.dp)
                .clip(RoundedCornerShape(20.dp))
                .clickable {
                    currentDismissHint()
                    hapticEngine.triggerGearTick(0.45f)
                    isPosterDialogOpen = true
                }
                .testTag("gears_counter_pill"),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f),
            tonalElevation = 2.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "$sessionTicks / $todayTicks / $totalTicks",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Icon(
                    imageVector = Icons.Rounded.Image,
                    contentDescription = "生成海报",
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        // Bottom-left Settings icon opening workspace settings & presets sheet
        BottomLeftSettingsButton(
            onClick = {
                currentDismissHint()
                hapticEngine.triggerGearTick(0.5f)
                isWorkspaceSheetOpen = true
            },
            forceDarkStyle = isDark,
            modifier = Modifier.align(Alignment.BottomStart)
        )

        GameOnboardingHintOverlay(
            visible = showOnboardingHint,
            onDismiss = currentDismissHint,
            forceDarkStyle = isDark
        )

        // Bottom Trash Delete Zone (visible ONLY while dragging a gear)
        AnimatedVisibility(
            visible = draggingGear != null,
            enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
            exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 22.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = if (isOverDeleteZone) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.92f)
                },
                tonalElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = if (isOverDeleteZone) Color.White else MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = stringResource(R.string.gears_delete_zone),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isOverDeleteZone) Color.White else MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
    }

    if (isWorkspaceSheetOpen) {
        GearWorkspaceBottomSheet(
            gearCount = gears.size,
            presets = presets,
            shakeEnabled = shakeEnabled,
            onToggleShake = onToggleShake,
            onClearCanvas = {
                onClearCanvas()
                ripples.clear()
                draggingGear = null
                sheetSnapshot = null
                isSettingsSheetOpen = false
                isWorkspaceSheetOpen = false
                frameCounter++
                hapticEngine.triggerGearTick(0.55f)
            },
            onApplyPreset = { preset ->
                onApplyPreset(preset)
                ripples.clear()
                frameCounter++
                isWorkspaceSheetOpen = false
                hapticEngine.triggerGearTick(0.70f)
            },
            onSavePreset = { name ->
                onSavePreset(name)
                hapticEngine.triggerGearTick(0.65f)
            },
            onDeletePreset = { presetId ->
                onDeletePreset(presetId)
                hapticEngine.triggerGearTick(0.45f)
            },
            onDismiss = { isWorkspaceSheetOpen = false }
        )
    }

    val editingGear = gears.find { it.id == selectedGearId } ?: gears.firstOrNull()
    val editingPageNumber = if (editingGear != null) {
        gears.indexOfFirst { it.id == editingGear.id }.let { if (it >= 0) it + 1 else 1 }
    } else 1
    val snapshot = sheetSnapshot
    if (isSettingsSheetOpen && editingGear != null && snapshot != null) {
        GearSettingsBottomSheet(
            gearIndexOnPage = editingPageNumber,
            snapshot = snapshot,
            onOpenSoundPickerPage = {
                isSettingsSheetOpen = false
                onPersistGears()
                onOpenSoundPicker(editingGear)
            },
            onVolumeChange = { vol ->
                editingGear.volume = vol
                sheetSnapshot = editingGear.toSnapshot()
            },
            onSizeChange = { sizeDp ->
                editingGear.radiusDp = sizeDp
                if (canvasSize.width > 0 && canvasSize.height > 0) {
                    GearPhysics.resolveOverlapsFor(
                        anchor = editingGear,
                        gears = gears,
                        canvasWidthPx = canvasSize.width.toFloat(),
                        canvasHeightPx = canvasSize.height.toFloat(),
                        density = density
                    )
                }
                sheetSnapshot = editingGear.toSnapshot()
                frameCounter++
            },
            onTeethChange = { teeth ->
                editingGear.teethCount = teeth
                sheetSnapshot = editingGear.toSnapshot()
                frameCounter++
                hapticEngine.triggerGearTick(0.45f)
            },
            onInertiaChange = { inertia ->
                editingGear.inertia = inertia
                sheetSnapshot = editingGear.toSnapshot()
            },
            onSensitivityRangeChange = { range ->
                editingGear.sensitivityRange = range
                sheetSnapshot = editingGear.toSnapshot()
                frameCounter++
            },
            onDismiss = {
                onPersistGears()
                isSettingsSheetOpen = false
            }
        )
    }

    if (isPosterDialogOpen) {
        GamePosterDialog(
            gameName = stringResource(R.string.nav_gears),
            actionVerb = "拨响",
            todayCount = todayTicks,
            totalCount = totalTicks,
            thumbnailContent = { seed ->
                GearPosterThumbnailCanvas(
                    seed = seed,
                    themeMode = themeMode
                )
            },
            themeMode = themeMode,
            hapticEngine = hapticEngine,
            onClearCounts = {
                onClearCounts()
                hapticEngine.triggerGearTick(0.55f)
            },
            onDismiss = { isPosterDialogOpen = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GearWorkspaceBottomSheet(
    gearCount: Int,
    presets: List<GearPreset>,
    shakeEnabled: Boolean,
    onToggleShake: (Boolean) -> Unit,
    onClearCanvas: () -> Unit,
    onApplyPreset: (GearPreset) -> Unit,
    onSavePreset: (String) -> Unit,
    onDeletePreset: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var presetNameInput by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        scrimColor = BottomSheetDefaults.ScrimColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "齿轮工作台",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                ) {
                    Text(
                        text = "双击齿轮进入设置",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            // Clear Canvas (Add Gear is now top-left '+' button; Clear Counts is in top counter dialog)
            OutlinedButton(
                onClick = onClearCanvas,
                enabled = gearCount > 0,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("workspace_clear_canvas_button")
            ) {
                Icon(Icons.Rounded.LayersClear, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(text = stringResource(R.string.gears_clear_canvas))
            }

            // Shake-to-spin toggle (default OFF)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 0.7.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(16.dp)
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Vibration,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.gears_shake_trigger),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.gears_shake_trigger_desc),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = shakeEnabled,
                        onCheckedChange = onToggleShake,
                        modifier = Modifier.testTag("gears_shake_switch")
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 2.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )

            // Save Current Layout to Presets
            Text(
                text = stringResource(R.string.gears_presets_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = presetNameInput,
                    onValueChange = { if (it.length <= 16) presetNameInput = it },
                    placeholder = {
                        Text(
                            text = "搭配名称（可选）",
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = {
                        onSavePreset(presetNameInput)
                        presetNameInput = ""
                    },
                    enabled = gearCount > 0,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("workspace_save_preset_button")
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(text = stringResource(R.string.gears_save_preset))
                }
            }

            if (presets.isEmpty()) {
                Text(
                    text = "暂无保存的搭配，可将当前画面保存到此处",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { preset ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .border(
                                    width = 0.7.dp,
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clickable { onApplyPreset(preset) }
                                .testTag("gear_preset_${preset.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesomeMosaic,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = preset.summaryText(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { onDeletePreset(preset.id) },
                                    modifier = Modifier.testTag("delete_preset_${preset.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "删除搭配",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GearSettingsBottomSheet(
    gearIndexOnPage: Int,
    snapshot: GearConfigSnapshot,
    onOpenSoundPickerPage: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onSizeChange: (Float) -> Unit,
    onTeethChange: (Int) -> Unit,
    onInertiaChange: (Float) -> Unit,
    onSensitivityRangeChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        scrimColor = BottomSheetDefaults.ScrimColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val palette = RefinedGearPalettes[snapshot.paletteIndex % RefinedGearPalettes.size]

            // Header for current gear only (page-relative numbering)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(palette.bodyLight, palette.bodyDark)))
                        .border(1.5.dp, palette.accentColor, CircleShape)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "齿轮 #$gearIndexOnPage",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = snapshot.gearType.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Single unified Sound Entry button
            UnifiedSoundEntryButton(
                title = stringResource(R.string.gears_sound_entry),
                summary = snapshot.conciseSummary(),
                onClick = onOpenSoundPickerPage
            )

            LabeledSliderRow(
                label = stringResource(R.string.gears_volume),
                valueText = "${(snapshot.volume * 100).roundToInt()}%",
                value = snapshot.volume,
                range = 0f..1f,
                onValueChange = onVolumeChange
            )
            LabeledSliderRow(
                label = stringResource(R.string.gears_size),
                valueText = "${snapshot.radiusDp.roundToInt()}dp",
                value = snapshot.radiusDp,
                range = 46f..96f,
                onValueChange = onSizeChange
            )
            LabeledSliderRow(
                label = stringResource(R.string.gears_teeth),
                valueText = "${snapshot.teethCount}齿",
                value = snapshot.teethCount.toFloat(),
                range = 8f..28f,
                onValueChange = { onTeethChange(it.roundToInt()) }
            )
            LabeledSliderRow(
                label = stringResource(R.string.gears_inertia),
                valueText = "${(snapshot.inertia * 100).roundToInt()}%",
                value = snapshot.inertia,
                range = 0f..1.0f,
                onValueChange = onInertiaChange
            )
            LabeledSliderRow(
                label = stringResource(R.string.gears_sensitivity_range),
                valueText = "${String.format("%.1f", snapshot.sensitivityRange)}x",
                value = snapshot.sensitivityRange,
                range = 1.0f..3.2f,
                onValueChange = onSensitivityRangeChange
            )
        }
    }
}

@Composable
private fun UnifiedSoundEntryButton(
    title: String,
    summary: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .testTag("gear_sound_entry_button")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun LabeledSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = range)
    }
}
