package com.example.ui.scenes.particles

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.HapticEngine
import com.example.audio.ParticleTimbre
import com.example.audio.SereneAudioEngine
import com.example.audio.ThemeMode
import com.example.ui.components.BottomLeftSettingsButton
import com.example.ui.components.GameOnboardingHintOverlay
import kotlinx.coroutines.channels.Channel
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private data class FlowParticle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var radius: Float,
    val color: Color,
    var age: Float = 0f,
    val maxLife: Float = 3.2f
)

private data class ParticlePalette(
    val name: String,
    val colors: List<Color>
)

private val ParticlePalettes = listOf(
    ParticlePalette("薰衣草梦", listOf(Color(0xFFB39DDB), Color(0xFF90CAF9), Color(0xFFF48FB1), Color(0xFFCE93D8))),
    ParticlePalette("薄荷极光", listOf(Color(0xFF80CBC4), Color(0xFFA5D6A7), Color(0xFF81D4FA), Color(0xFFE6EE9C))),
    ParticlePalette("落日珊瑚", listOf(Color(0xFFFFAB91), Color(0xFFFFCC80), Color(0xFFF48FB1), Color(0xFFFFE082))),
    ParticlePalette("虹彩流沙", listOf(Color(0xFF9FA8DA), Color(0xFF80DEEA), Color(0xFFFFCCBC), Color(0xFFF8BBD0), Color(0xFFC5E1A5))),
    ParticlePalette("星海幽蓝", listOf(Color(0xFF64B5F6), Color(0xFF4DD0E1), Color(0xFFBA68C8), Color(0xFFE1F5FE))),
    ParticlePalette("樱粉蜜桃", listOf(Color(0xFFF8BBD0), Color(0xFFFFD180), Color(0xFFFF8A80), Color(0xFFFCE4EC)))
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FluidParticleScene(
    themeMode: ThemeMode,
    audioEngine: SereneAudioEngine,
    hapticEngine: HapticEngine,
    persistedTimbreId: String = ParticleTimbre.HARP.id,
    persistedPaletteIdx: Int = 0,
    persistedSharpness: Float = 0.30f,
    persistedRandomTimbre: Boolean = true,
    persistedRandomPalette: Boolean = true,
    persistedRandomSharpness: Boolean = true,
    onTimbreChange: (String) -> Unit = {},
    onPaletteChange: (Int) -> Unit = {},
    onSharpnessChange: (Float) -> Unit = {},
    onRandomTimbreChange: (Boolean) -> Unit = {},
    onRandomPaletteChange: (Boolean) -> Unit = {},
    onRandomSharpnessChange: (Boolean) -> Unit = {},
    showOnboardingHint: Boolean = false,
    onDismissOnboardingHint: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current.density
    val touchSlopPx = 10f * density

    val particles = remember { mutableStateListOf<FlowParticle>() }
    var selectedPaletteIdx by remember(persistedPaletteIdx) {
        mutableIntStateOf(persistedPaletteIdx.coerceIn(ParticlePalettes.indices))
    }
    var selectedTimbre by remember(persistedTimbreId) {
        mutableStateOf(ParticleTimbre.fromId(persistedTimbreId))
    }
    var sharpness by remember(persistedSharpness) {
        mutableFloatStateOf(persistedSharpness.coerceIn(0f, 1f))
    }

    var randomTimbreOnStroke by remember(persistedRandomTimbre) { mutableStateOf(persistedRandomTimbre) }
    var randomPaletteOnStroke by remember(persistedRandomPalette) { mutableStateOf(persistedRandomPalette) }
    var randomSharpnessOnStroke by remember(persistedRandomSharpness) { mutableStateOf(persistedRandomSharpness) }

    val currentOnTimbreChange by rememberUpdatedState(onTimbreChange)
    val currentOnPaletteChange by rememberUpdatedState(onPaletteChange)
    val currentOnSharpnessChange by rememberUpdatedState(onSharpnessChange)
    val currentDismissHint by rememberUpdatedState(onDismissOnboardingHint)

    var isSettingsOpen by remember { mutableStateOf(false) }

    var frameCounter by remember { mutableLongStateOf(0L) }
    var activeDrawEnergy by remember { mutableFloatStateOf(0f) }
    val wakeLoop = remember { Channel<Unit>(Channel.CONFLATED) }

    DisposableEffect(Unit) {
        onDispose {
            audioEngine.particleMusicActivity = 0f
        }
    }

    LaunchedEffect(Unit) {
        var lastNanos = withFrameNanos { it }
        var globalTime = 0f
        while (true) {
            if (particles.isEmpty() && activeDrawEnergy <= 0f) {
                audioEngine.particleMusicActivity = 0f
                wakeLoop.receive()
                lastNanos = withFrameNanos { it }
                continue
            }
            withFrameNanos { now ->
                val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = now
                globalTime += dt

                activeDrawEnergy = (activeDrawEnergy - dt * 0.85f).coerceAtLeast(0f)
                audioEngine.particleMusicActivity = activeDrawEnergy

                val iter = particles.iterator()
                while (iter.hasNext()) {
                    val p = iter.next()
                    p.age += dt
                    if (p.age >= p.maxLife) {
                        iter.remove()
                        continue
                    }
                    val angle = sin(p.x * 0.004f + globalTime * 0.9f) * 2.2f +
                        cos(p.y * 0.004f - globalTime * 0.7f) * 2.2f
                    p.vx = p.vx * 0.96f + cos(angle) * 26f * dt * density
                    p.vy = p.vy * 0.96f + sin(angle) * 26f * dt * density - 14f * dt * density
                    p.x += p.vx * dt
                    p.y += p.vy * dt
                }
                frameCounter++
            }
        }
    }

    fun spawnBurst(
        x: Float,
        y: Float,
        dx: Float,
        dy: Float,
        count: Int,
        canvasWidth: Float,
        canvasHeight: Float,
        forceChime: Boolean = false
    ) {
        val palette = ParticlePalettes[selectedPaletteIdx].colors
        val rng = Random(System.nanoTime())
        for (i in 0 until count) {
            if (particles.size >= 450) {
                particles.removeAt(0)
            }
            val spread = rng.nextFloat() * 6.283f
            val speed = (24f + rng.nextFloat() * 90f) * density
            particles.add(
                FlowParticle(
                    x = x + (rng.nextFloat() - 0.5f) * 14f * density,
                    y = y + (rng.nextFloat() - 0.5f) * 14f * density,
                    vx = dx * 3.5f + cos(spread) * speed,
                    vy = dy * 3.5f + sin(spread) * speed,
                    radius = (6f + rng.nextFloat() * 13f) * density,
                    color = palette[rng.nextInt(palette.size)],
                    maxLife = 2.2f + rng.nextFloat() * 1.4f
                )
            )
        }
        activeDrawEnergy = (activeDrawEnergy + 0.35f).coerceAtMost(1f)
        val normY = (y / canvasHeight.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val pan = (((x / canvasWidth.coerceAtLeast(1f)) - 0.5f) * 2f).coerceIn(-0.92f, 0.92f)
        val moveSpeed = (hypot(dx, dy) / (25f * density)).coerceIn(0.2f, 1f)
        if (forceChime || Random.nextFloat() < 0.36f) {
            audioEngine.playParticleNote(selectedTimbre, normY, moveSpeed, pan = pan)
        }
        hapticEngine.triggerParticleBrush()
        wakeLoop.trySend(Unit)
    }

    val bgModifier = when (themeMode) {
        ThemeMode.NIGHT_BLACK -> Modifier.background(Color.Black)
        ThemeMode.TWILIGHT_SLATE -> Modifier.background(MaterialTheme.colorScheme.background)
        ThemeMode.MIST_SAGE -> Modifier.background(
            Brush.verticalGradient(listOf(Color(0xFF13221C), Color(0xFF1B2E26), Color(0xFF142420)))
        )
        ThemeMode.FROST_BLUE -> Modifier.background(
            Brush.verticalGradient(listOf(Color(0xFF141D2B), Color(0xFF1B283D), Color(0xFF162436)))
        )
        ThemeMode.WARM_CREAM -> Modifier.background(
            Brush.verticalGradient(listOf(Color(0xFF1F1B18), Color(0xFF2B2420), Color(0xFF211C19)))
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
                .testTag("particles_canvas")
                // Use Unit key so randomizing timbre/palette on finger-down does NOT cancel the active gesture
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        currentDismissHint()
                        wakeLoop.trySend(Unit)
                        if (randomTimbreOnStroke) {
                            val choices = ParticleTimbre.entries.filter { it != selectedTimbre }
                            if (choices.isNotEmpty()) {
                                val nextTimbre = choices[Random.nextInt(choices.size)]
                                selectedTimbre = nextTimbre
                                currentOnTimbreChange(nextTimbre.id)
                            }
                        }
                        if (randomPaletteOnStroke) {
                            val choices = ParticlePalettes.indices.filter { it != selectedPaletteIdx }
                            if (choices.isNotEmpty()) {
                                val nextIdx = choices[Random.nextInt(choices.size)]
                                selectedPaletteIdx = nextIdx
                                currentOnPaletteChange(nextIdx)
                            }
                        }
                        if (randomSharpnessOnStroke) {
                            val nextSharp = (0.10f + Random.nextFloat() * 0.85f).coerceIn(0f, 1f)
                            sharpness = nextSharp
                            currentOnSharpnessChange(nextSharp)
                        }

                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        var movedPastSlop = false

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            if (!change.pressed) {
                                if (!movedPastSlop) {
                                    spawnBurst(down.position.x, down.position.y, 0f, -14f, 18, w, h, forceChime = true)
                                }
                                break
                            }

                            val delta = change.position - change.previousPosition
                            change.consume()
                            if (hypot(change.position.x - down.position.x, change.position.y - down.position.y) > touchSlopPx) {
                                movedPastSlop = true
                            }
                            if (movedPastSlop) {
                                spawnBurst(change.position.x, change.position.y, delta.x, delta.y, 6, w, h)
                            }
                        }
                    }
                }
        ) {
            val tick = frameCounter
            if (tick >= 0) {
                val haloScale = 2.35f - sharpness * 1.45f
                for (p in particles) {
                    val lifeFrac = (p.age / p.maxLife).coerceIn(0f, 1f)
                    val alpha = (1f - lifeFrac) * (1f - lifeFrac)
                    val curRadius = p.radius * (0.65f + lifeFrac * (1.15f - sharpness * 0.65f))
                    val outerR = (curRadius * haloScale).coerceAtLeast(2f)

                    if (sharpness < 0.72f) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = alpha * (0.55f + sharpness * 0.4f)),
                                    p.color.copy(alpha = alpha * 0.55f),
                                    p.color.copy(alpha = 0f)
                                ),
                                center = Offset(p.x, p.y),
                                radius = outerR
                            ),
                            radius = outerR,
                            center = Offset(p.x, p.y)
                        )
                    } else {
                        val coreR = curRadius * (0.42f - (sharpness - 0.72f) * 0.35f)
                        drawCircle(
                            color = p.color.copy(alpha = alpha * 0.9f),
                            radius = coreR * 1.35f,
                            center = Offset(p.x, p.y)
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = alpha),
                            radius = coreR * 0.65f,
                            center = Offset(p.x, p.y)
                        )
                        val flare = coreR * (1.8f + sharpness * 1.2f)
                        drawLine(
                            color = Color.White.copy(alpha = alpha * 0.75f),
                            start = Offset(p.x - flare, p.y),
                            end = Offset(p.x + flare, p.y),
                            strokeWidth = 1.2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = Color.White.copy(alpha = alpha * 0.75f),
                            start = Offset(p.x, p.y - flare),
                            end = Offset(p.x, p.y + flare),
                            strokeWidth = 1.2.dp.toPx(),
                            cap = StrokeCap.Round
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
            forceDarkStyle = true,
            modifier = Modifier.align(Alignment.BottomStart)
        )

        GameOnboardingHintOverlay(
            visible = showOnboardingHint,
            onDismiss = currentDismissHint,
            forceDarkStyle = true
        )
    }

    if (isSettingsOpen) {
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
                // Timbre header + stroke-random toggle
                SectionHeaderWithRandomToggle(
                    title = stringResource(R.string.particles_timbre),
                    isRandom = randomTimbreOnStroke,
                    onToggleRandom = {
                        val next = !randomTimbreOnStroke
                        randomTimbreOnStroke = next
                        onRandomTimbreChange(next)
                        hapticEngine.triggerGearTick(0.45f)
                    },
                    testTag = "particle_random_timbre_toggle"
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ParticleTimbre.entries.forEach { timbre ->
                        val chosen = !randomTimbreOnStroke && selectedTimbre == timbre
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (chosen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .border(
                                    width = if (chosen) 1.5.dp else 0.5.dp,
                                    color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    randomTimbreOnStroke = false
                                    selectedTimbre = timbre
                                    onRandomTimbreChange(false)
                                    onTimbreChange(timbre.id)
                                    audioEngine.playParticleNote(timbre, 0.35f, 0.85f)
                                    hapticEngine.triggerGearTick(0.55f)
                                }
                        ) {
                            Text(
                                text = timbre.displayName,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp)
                            )
                        }
                    }
                }

                // Palette header + stroke-random toggle
                SectionHeaderWithRandomToggle(
                    title = stringResource(R.string.particles_palette),
                    isRandom = randomPaletteOnStroke,
                    onToggleRandom = {
                        val next = !randomPaletteOnStroke
                        randomPaletteOnStroke = next
                        onRandomPaletteChange(next)
                        hapticEngine.triggerGearTick(0.45f)
                    },
                    testTag = "particle_random_palette_toggle"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ParticlePalettes.forEachIndexed { idx, palette ->
                        val isSelected = !randomPaletteOnStroke && idx == selectedPaletteIdx
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(palette.colors))
                                .border(
                                    width = if (isSelected) 2.5.dp else 0.8.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                    shape = CircleShape
                                )
                                .clickable {
                                    randomPaletteOnStroke = false
                                    selectedPaletteIdx = idx
                                    onRandomPaletteChange(false)
                                    onPaletteChange(idx)
                                    audioEngine.playParticleNote(selectedTimbre, 0.3f + idx * 0.12f, 0.75f)
                                    hapticEngine.triggerGearTick(0.45f)
                                }
                        )
                    }
                }

                // Sharpness header + stroke-random toggle + Slider
                SectionHeaderWithRandomToggle(
                    title = if (randomSharpnessOnStroke) {
                        "${stringResource(R.string.particles_sharpness)} · 随机"
                    } else {
                        "${stringResource(R.string.particles_sharpness)} · ${
                            if (sharpness < 0.35f) "朦胧 ${(sharpness * 100).roundToInt()}%"
                            else if (sharpness > 0.70f) "闪耀 ${(sharpness * 100).roundToInt()}%"
                            else "微光 ${(sharpness * 100).roundToInt()}%"
                        }"
                    },
                    isRandom = randomSharpnessOnStroke,
                    onToggleRandom = {
                        val next = !randomSharpnessOnStroke
                        randomSharpnessOnStroke = next
                        onRandomSharpnessChange(next)
                        hapticEngine.triggerGearTick(0.45f)
                    },
                    testTag = "particle_random_sharpness_toggle"
                )
                Slider(
                    value = sharpness,
                    onValueChange = {
                        randomSharpnessOnStroke = false
                        sharpness = it
                    },
                    onValueChangeFinished = {
                        onRandomSharpnessChange(false)
                        onSharpnessChange(sharpness)
                    },
                    valueRange = 0f..1f,
                    colors = androidx.compose.material3.SliderDefaults.colors(
                        thumbColor = if (randomSharpnessOnStroke) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
                        activeTrackColor = if (randomSharpnessOnStroke) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.primary
                    )
                )
            }
        }
    }
}

@Composable
private fun SectionHeaderWithRandomToggle(
    title: String,
    isRandom: Boolean,
    onToggleRandom: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (isRandom) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .border(
                    width = if (isRandom) 1.3.dp else 0.5.dp,
                    color = if (isRandom) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(14.dp)
                )
                .testTag(testTag)
                .clickable(onClick = onToggleRandom)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = null,
                    tint = if (isRandom) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = stringResource(R.string.particles_random_on_stroke),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isRandom) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
