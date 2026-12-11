package com.example.ui.scenes.water

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.AsmrTriggerSound
import com.example.audio.HapticEngine
import com.example.audio.SereneAudioEngine
import com.example.audio.ThemeMode
import com.example.ui.components.BottomLeftSettingsButton
import com.example.ui.components.GameOnboardingHintOverlay
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.random.Random

private data class ScreenPebble(
    var xPx: Float,
    var yPx: Float,
    var vx: Float,
    var vy: Float,
    val radiusPx: Float,
    var angleDeg: Float,
    var angularVel: Float,
    val bodyColor: Color,
    val rimColor: Color,
    val highlightColor: Color,
    val pitchScale: Float
)

private val PebblePalettes = listOf(
    Triple(Color(0xFFC5D0D8), Color(0xFF94A3B0), Color(0xFFF0F4F8)),
    Triple(Color(0xFFD7C8BF), Color(0xFFA79489), Color(0xFFF6EFEA)),
    Triple(Color(0xFFA9D8D3), Color(0xFF74A8A2), Color(0xFFE6F8F6)),
    Triple(Color(0xFFC8BCE4), Color(0xFF9687B8), Color(0xFFF2EEFC)),
    Triple(Color(0xFFF0C3B4), Color(0xFFC29080), Color(0xFFFDF0EC)),
    Triple(Color(0xFFB3D0EE), Color(0xFF7FA3CA), Color(0xFFEAF3FC))
)

private fun waterSoundDisplayName(soundId: String): String = when (soundId) {
    "DEFAULT_STONE" -> "天然石子"
    "DEFAULT_WALL" -> "玻璃壁轻响"
    else -> AsmrTriggerSound.entries.find { it.name == soundId }?.displayName ?: "天然石子"
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WaterBottleScene(
    themeMode: ThemeMode,
    audioEngine: SereneAudioEngine,
    hapticEngine: HapticEngine,
    stoneSoundId: String,
    wallSoundId: String,
    initialPebbleCount: Int = 36,
    initialSensitivity: Float = 2.2f,
    onSelectStoneSound: (String) -> Unit,
    onSelectWallSound: (String) -> Unit,
    onPebbleCountChange: (Int) -> Unit = {},
    onSensitivityChange: (Float) -> Unit = {},
    showOnboardingHint: Boolean = false,
    onDismissOnboardingHint: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val touchSlopPx = 10f * density
    val isDark = themeMode.isDark

    val currentStoneSound by rememberUpdatedState(stoneSoundId)
    val currentWallSound by rememberUpdatedState(wallSoundId)
    val currentDismissHint by rememberUpdatedState(onDismissOnboardingHint)

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var pebbleCount by remember(initialPebbleCount) { mutableIntStateOf(initialPebbleCount.coerceIn(16, 52)) }
    var sensitivity by remember(initialSensitivity) { mutableFloatStateOf(initialSensitivity.coerceIn(0.4f, 2.2f)) }
    var isSettingsOpen by remember { mutableStateOf(false) }

    // Low-pass gravity vector separated from linear shake acceleration
    var gravX by remember { mutableFloatStateOf(0f) }
    var gravY by remember { mutableFloatStateOf(9.81f) }
    var gravZ by remember { mutableFloatStateOf(0f) }
    var frameCounter by remember { mutableLongStateOf(0L) }
    val wakeLoop = remember { Channel<Unit>(Channel.CONFLATED) }
    var lastSensorActivityMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var isHighRateSensor by remember { mutableStateOf(true) }

    LaunchedEffect(lastSensorActivityMs) {
        isHighRateSensor = true
        delay(60_000L)
        isHighRateSensor = false
    }

    var pebbles by remember { mutableStateOf<List<ScreenPebble>>(emptyList()) }

    LaunchedEffect(canvasSize, pebbleCount) {
        if (canvasSize.width > 0 && canvasSize.height > 0) {
            val w = canvasSize.width.toFloat()
            val h = canvasSize.height.toFloat()
            val rng = Random(777)
            val current = pebbles.toMutableList()
            if (current.size > pebbleCount) {
                pebbles = current.take(pebbleCount)
            } else if (current.size < pebbleCount) {
                for (i in current.size until pebbleCount) {
                    val r = (17f + rng.nextFloat() * 13f) * density
                    val palette = PebblePalettes[i % PebblePalettes.size]
                    current.add(
                        ScreenPebble(
                            xPx = r + rng.nextFloat() * (w - 2f * r).coerceAtLeast(10f),
                            yPx = h * 0.56f + rng.nextFloat() * (h * 0.38f),
                            vx = 0f,
                            vy = 0f,
                            radiusPx = r,
                            angleDeg = rng.nextFloat() * 360f,
                            angularVel = 0f,
                            bodyColor = palette.first,
                            rimColor = palette.second,
                            highlightColor = palette.third,
                            pitchScale = (25f * density / r).coerceIn(0.72f, 1.45f)
                        )
                    )
                }
                pebbles = current
            }
            frameCounter++
            wakeLoop.trySend(Unit)
        }
    }

    fun applyLinearImpulse(impulseX: Float, impulseY: Float) {
        for (p in pebbles) {
            p.vx += impulseX + (Random.nextFloat() - 0.5f) * 65f * density
            p.vy += impulseY + (Random.nextFloat() - 0.5f) * 45f * density
            p.angularVel += (impulseX * 0.08f)
        }
        wakeLoop.trySend(Unit)
    }

    DisposableEffect(Unit) {
        audioEngine.clearContinuousAudio()
        onDispose {
            audioEngine.clearContinuousAudio()
        }
    }

    // Accelerometer Sensor listener with Low-Pass / High-Pass separation and 60s idle rate throttling
    DisposableEffect(context, sensitivity, isHighRateSensor) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accelSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var lastWakeGravX = gravX
        var lastWakeGravY = gravY
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]

                val alpha = 0.14f
                gravX = gravX * (1f - alpha) + x * alpha
                gravY = gravY * (1f - alpha) + y * alpha
                gravZ = gravZ * (1f - alpha) + z * alpha

                val linX = x - gravX
                val linY = y - gravY
                val linZ = z - gravZ
                val linearMag = hypot(hypot(linX, linY), linZ)

                if (linearMag * sensitivity > 2.7f) {
                    val scale = (linearMag * sensitivity * 28f * density).coerceAtMost(950f * density)
                    val norm = linearMag.coerceAtLeast(0.01f)
                    val impX = (-linX / norm) * scale
                    val impY = (linY / norm) * scale
                    applyLinearImpulse(impX, impY)
                    lastWakeGravX = gravX
                    lastWakeGravY = gravY
                    lastSensorActivityMs = System.currentTimeMillis()
                    isHighRateSensor = true
                } else if (hypot(gravX - lastWakeGravX, gravY - lastWakeGravY) > 0.14f) {
                    lastWakeGravX = gravX
                    lastWakeGravY = gravY
                    lastSensorActivityMs = System.currentTimeMillis()
                    isHighRateSensor = true
                    wakeLoop.trySend(Unit)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (accelSensor != null) {
            val samplingRate = if (isHighRateSensor) SensorManager.SENSOR_DELAY_GAME else SensorManager.SENSOR_DELAY_NORMAL
            sensorManager.registerListener(listener, accelSensor, samplingRate)
        }
        onDispose {
            sensorManager?.unregisterListener(listener)
        }
    }

    // 60fps multi-substep Earth-gravity pebble rigid-body solver; suspends when pebbles have settled
    LaunchedEffect(canvasSize, sensitivity) {
        if (canvasSize.width == 0 || canvasSize.height == 0) return@LaunchedEffect
        var lastNanos = withFrameNanos { it }
        var settledFrames = 0
        var settledGravX = gravX
        var settledGravY = gravY
        val speedIdleSq = (12f * density) * (12f * density)
        while (true) {
            if (settledFrames >= 18) {
                wakeLoop.receive()
                settledFrames = 0
                settledGravX = gravX
                settledGravY = gravY
                lastNanos = withFrameNanos { it }
                continue
            }
            withFrameNanos { now ->
                val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.036f)
                lastNanos = now

                val w = canvasSize.width.toFloat()
                val h = canvasSize.height.toFloat()
                if (w > 0 && h > 0 && pebbles.isNotEmpty()) {
                    val gravityAccel = 5400f * density
                    val gx = (-gravX / 9.81f) * gravityAccel * (0.7f + 0.4f * sensitivity)
                    val gy = (gravY / 9.81f) * gravityAccel

                    val subSteps = 4
                    val subDt = dt / subSteps
                    var loudestStoneImpact = 0f
                    var loudestStonePitch = 1f
                    var loudestStonePan = 0f
                    var loudestWallImpact = 0f
                    var loudestWallPitch = 1f
                    var loudestWallPan = 0f

                    repeat(subSteps) {
                        for (p in pebbles) {
                            p.vx += gx * subDt
                            p.vy += gy * subDt
                            p.vx *= 0.996f
                            p.vy *= 0.996f
                            p.xPx += p.vx * subDt
                            p.yPx += p.vy * subDt
                            p.angleDeg += p.angularVel * subDt
                            p.angularVel *= 0.96f

                            // Screen boundary collisions
                            if (p.xPx - p.radiusPx < 0f) {
                                p.xPx = p.radiusPx
                                val imp = abs(p.vx)
                                p.vx = abs(p.vx) * 0.28f
                                if (imp > 300f * density) {
                                    val norm = (imp / (1400f * density)).coerceIn(0.2f, 1f)
                                    if (norm > loudestWallImpact) {
                                        loudestWallImpact = norm
                                        loudestWallPitch = p.pitchScale
                                        loudestWallPan = -0.92f
                                    }
                                }
                            } else if (p.xPx + p.radiusPx > w) {
                                p.xPx = w - p.radiusPx
                                val imp = abs(p.vx)
                                p.vx = -abs(p.vx) * 0.28f
                                if (imp > 300f * density) {
                                    val norm = (imp / (1400f * density)).coerceIn(0.2f, 1f)
                                    if (norm > loudestWallImpact) {
                                        loudestWallImpact = norm
                                        loudestWallPitch = p.pitchScale
                                        loudestWallPan = 0.92f
                                    }
                                }
                            }

                            if (p.yPx - p.radiusPx < 0f) {
                                p.yPx = p.radiusPx
                                val imp = abs(p.vy)
                                p.vy = abs(p.vy) * 0.25f
                                if (imp > 320f * density) {
                                    val norm = (imp / (1400f * density)).coerceIn(0.2f, 1f)
                                    if (norm > loudestWallImpact) {
                                        loudestWallImpact = norm
                                        loudestWallPitch = p.pitchScale
                                        loudestWallPan = (((p.xPx / w) - 0.5f) * 2f).coerceIn(-0.9f, 0.9f)
                                    }
                                }
                            } else if (p.yPx + p.radiusPx > h) {
                                p.yPx = h - p.radiusPx
                                val imp = abs(p.vy)
                                p.vy = -abs(p.vy) * 0.24f
                                p.vx *= 0.89f
                                p.angularVel = p.vx * 0.14f
                                if (imp > 320f * density) {
                                    val norm = (imp / (1400f * density)).coerceIn(0.2f, 1f)
                                    if (norm > loudestWallImpact) {
                                        loudestWallImpact = norm
                                        loudestWallPitch = p.pitchScale
                                        loudestWallPan = (((p.xPx / w) - 0.5f) * 2f).coerceIn(-0.9f, 0.9f)
                                    }
                                }
                            }
                        }

                        // Rigid-body pebble-to-pebble collisions
                        for (i in 0 until pebbles.size) {
                            for (j in i + 1 until pebbles.size) {
                                val a = pebbles[i]
                                val b = pebbles[j]
                                val dx = b.xPx - a.xPx
                                val dy = b.yPx - a.yPx
                                val minDist = a.radiusPx + b.radiusPx
                                val distSq = dx * dx + dy * dy
                                if (distSq < minDist * minDist && distSq > 0.001f) {
                                    val dist = hypot(dx, dy)
                                    val nx = dx / dist
                                    val ny = dy / dist
                                    val overlap = (minDist - dist) * 0.5f
                                    a.xPx -= nx * overlap
                                    a.yPx -= ny * overlap
                                    b.xPx += nx * overlap
                                    b.yPx += ny * overlap

                                    val rvx = b.vx - a.vx
                                    val rvy = b.vy - a.vy
                                    val velAlongNormal = rvx * nx + rvy * ny
                                    if (velAlongNormal < 0f) {
                                        val restitution = 0.26f
                                        val jImp = -(1f + restitution) * velAlongNormal * 0.5f
                                        a.vx -= jImp * nx
                                        a.vy -= jImp * ny
                                        b.vx += jImp * nx
                                        b.vy += jImp * ny
                                        a.angularVel += (a.vx - b.vx) * 0.04f
                                        b.angularVel -= (a.vx - b.vx) * 0.04f

                                        val impactMag = abs(velAlongNormal)
                                        if (impactMag > 230f * density) {
                                            val norm = (impactMag / (1250f * density)).coerceIn(0.2f, 1f)
                                            if (norm > loudestStoneImpact) {
                                                loudestStoneImpact = norm
                                                loudestStonePitch = (a.pitchScale + b.pitchScale) * 0.5f
                                                val midX = (a.xPx + b.xPx) * 0.5f
                                                loudestStonePan = (((midX / w) - 0.5f) * 2f).coerceIn(-0.9f, 0.9f)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (loudestStoneImpact > 0.22f) {
                        audioEngine.playWaterCollisionSound(currentStoneSound, loudestStoneImpact, loudestStonePitch, pan = loudestStonePan)
                        hapticEngine.triggerPebbleClack(loudestStoneImpact)
                    }
                    if (loudestWallImpact > 0.22f) {
                        audioEngine.playWaterCollisionSound(currentWallSound, loudestWallImpact, loudestWallPitch, pan = loudestWallPan)
                        if (loudestWallImpact > loudestStoneImpact) {
                            hapticEngine.triggerPebbleClack(loudestWallImpact * 0.85f)
                        }
                    }

                    var maxSpeedSq = 0f
                    for (p in pebbles) {
                        val sSq = p.vx * p.vx + p.vy * p.vy + p.angularVel * p.angularVel * 0.15f
                        if (sSq > maxSpeedSq) maxSpeedSq = sSq
                    }
                    val gravDelta = hypot(gravX - settledGravX, gravY - settledGravY)
                    if (maxSpeedSq < speedIdleSq && gravDelta < 0.08f) {
                        settledFrames++
                    } else {
                        settledFrames = 0
                        settledGravX = gravX
                        settledGravY = gravY
                    }
                } else {
                    settledFrames = 18
                }
                frameCounter++
            }
        }
    }

    val bgColor = if (themeMode == ThemeMode.NIGHT_BLACK) {
        Color.Black
    } else {
        MaterialTheme.colorScheme.background
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("water_bottle_canvas")
                .onSizeChanged { canvasSize = it }
                .pointerInput(sensitivity) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        currentDismissHint()
                        lastSensorActivityMs = System.currentTimeMillis()
                        isHighRateSensor = true
                        wakeLoop.trySend(Unit)
                        var movedPastSlop = false

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            if (!change.pressed) break

                            val delta = change.position - change.previousPosition
                            change.consume()
                            if (hypot(change.position.x - down.position.x, change.position.y - down.position.y) > touchSlopPx) {
                                movedPastSlop = true
                            }
                            if (movedPastSlop) {
                                applyLinearImpulse(
                                    impulseX = (delta.x * 16f * sensitivity).coerceIn(-680f * density, 680f * density),
                                    impulseY = (delta.y * 16f * sensitivity).coerceIn(-680f * density, 680f * density)
                                )
                            }
                        }
                    }
                }
        ) {
            val tick = frameCounter
            if (tick >= 0) {
                for (p in pebbles) {
                    rotate(degrees = p.angleDeg, pivot = Offset(p.xPx, p.yPx)) {
                        val ovalTopLeft = Offset(p.xPx - p.radiusPx * 1.02f, p.yPx - p.radiusPx * 0.86f)
                        val ovalSize = Size(p.radiusPx * 2.04f, p.radiusPx * 1.72f)
                        drawOval(
                            color = if (isDark) Color.Black.copy(alpha = 0.6f) else Color(0x261B253A),
                            topLeft = Offset(ovalTopLeft.x, ovalTopLeft.y + 3.dp.toPx()),
                            size = ovalSize
                        )
                        drawOval(
                            brush = Brush.radialGradient(
                                colors = listOf(p.highlightColor, p.bodyColor, p.rimColor),
                                center = Offset(p.xPx - p.radiusPx * 0.30f, p.yPx - p.radiusPx * 0.30f),
                                radius = p.radiusPx * 1.45f
                            ),
                            topLeft = ovalTopLeft,
                            size = ovalSize
                        )
                        drawOval(
                            color = p.rimColor.copy(alpha = 0.65f),
                            topLeft = ovalTopLeft,
                            size = ovalSize,
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
                }
            }
        }

        // Bottom-left settings button
        BottomLeftSettingsButton(
            onClick = {
                currentDismissHint()
                hapticEngine.triggerGearTick(0.5f)
                isSettingsOpen = true
            },
            forceDarkStyle = isDark,
            modifier = Modifier.align(Alignment.BottomStart)
        )

        GameOnboardingHintOverlay(
            visible = showOnboardingHint,
            onDismiss = currentDismissHint,
            forceDarkStyle = isDark
        )
    }

    if (isSettingsOpen) {
        var editingStoneTab by remember { mutableStateOf(true) }
        val activeSelectedId = if (editingStoneTab) stoneSoundId else wallSoundId

        ModalBottomSheet(
            onDismissRequest = { isSettingsOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.water_pebble_count),
                            style = MaterialTheme.typography.labelMedium
                        )
                        Text(
                            text = "${pebbleCount}颗",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = pebbleCount.toFloat(),
                        onValueChange = { pebbleCount = it.roundToInt().coerceIn(16, 52) },
                        onValueChangeFinished = { onPebbleCountChange(pebbleCount) },
                        valueRange = 16f..52f
                    )
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.water_sensitivity),
                            style = MaterialTheme.typography.labelMedium
                        )
                        Text(
                            text = "${String.format("%.1f", sensitivity)}x",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = sensitivity,
                        onValueChange = { sensitivity = it },
                        onValueChangeFinished = { onSensitivityChange(sensitivity) },
                        valueRange = 0.4f..2.2f
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Separate selectors for Stone-Stone and Stone-Wall collision sounds
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (editingStoneTab) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .border(
                                width = if (editingStoneTab) 1.5.dp else 0.5.dp,
                                color = if (editingStoneTab) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(14.dp)
                            )
                            .testTag("water_tab_stone_sound")
                            .clickable { editingStoneTab = true }
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Text(
                                text = stringResource(R.string.water_stone_sound),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (editingStoneTab) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = waterSoundDisplayName(stoneSoundId),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (!editingStoneTab) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .border(
                                width = if (!editingStoneTab) 1.5.dp else 0.5.dp,
                                color = if (!editingStoneTab) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(14.dp)
                            )
                            .testTag("water_tab_wall_sound")
                            .clickable { editingStoneTab = false }
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Text(
                                text = stringResource(R.string.water_wall_sound),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (!editingStoneTab) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = waterSoundDisplayName(wallSoundId),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Sound choices reusing Gears scene's ASMR triggers + natural stone/wall defaults
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val defaultId = if (editingStoneTab) "DEFAULT_STONE" else "DEFAULT_WALL"
                    val defaultName = waterSoundDisplayName(defaultId)
                    val isDefaultChosen = activeSelectedId == defaultId

                    WaterSoundChip(
                        label = defaultName,
                        selected = isDefaultChosen,
                        onClick = {
                            if (editingStoneTab) onSelectStoneSound(defaultId) else onSelectWallSound(defaultId)
                            audioEngine.playWaterCollisionSound(defaultId, 0.85f, 1.0f)
                            hapticEngine.triggerPebbleClack(0.75f)
                        }
                    )

                    AsmrTriggerSound.entries.forEach { sound ->
                        val chosen = activeSelectedId == sound.name
                        WaterSoundChip(
                            label = sound.displayName,
                            selected = chosen,
                            onClick = {
                                if (editingStoneTab) onSelectStoneSound(sound.name) else onSelectWallSound(sound.name)
                                audioEngine.playWaterCollisionSound(sound.name, 0.85f, 1.0f)
                                hapticEngine.triggerPebbleClack(0.75f)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WaterSoundChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .border(
                width = if (selected) 1.5.dp else 0.5.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}
