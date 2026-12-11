package com.example.ui.scenes.bubbles

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.AsmrTriggerSound
import com.example.audio.HapticEngine
import com.example.audio.SereneAudioEngine
import com.example.audio.ThemeMode
import com.example.ui.components.BottomLeftSettingsButton
import com.example.ui.components.GameOnboardingHintOverlay
import com.example.ui.components.GamePosterDialog
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import java.util.Locale

internal const val BUBBLE_FALLING_IDLE_TIMEOUT_MS = 60_000L

enum class BubbleWrapMode(
    val id: String,
    val displayName: String,
    val description: String
) {
    REGULAR("regular", "常规模式", "整齐排列的气泡纸，按破整张自动换新"),
    FALLING("falling", "飘落模式", "整齐排列的气泡持续向下，顶部不断刷新");

    companion object {
        fun fromId(id: String): BubbleWrapMode =
            if (id == FALLING.id) FALLING else REGULAR
    }
}

internal data class FallingGridMetrics(
    val cols: Int,
    val actualSpacingX: Float,
    val rowHeight: Float,
    val totalRows: Int,
    val startY: Float,
    val recycleThresholdY: Float
)

internal fun computeFallingGridMetrics(
    widthPx: Float,
    heightPx: Float,
    radiusPx: Float,
    density: Float
): FallingGridMetrics {
    val sideMargin = 14f * density
    val availW = (widthPx - sideMargin * 2f).coerceAtLeast(100f)
    val cellSpacingX = radiusPx * 2.24f
    val cols = (availW / cellSpacingX).toInt().coerceIn(3, 14)
    val actualSpacingX = availW / cols
    val rowHeight = radiusPx * 2.02f
    val minRowsNeeded = ceil((heightPx + rowHeight * 2.4f) / rowHeight).toInt().coerceAtLeast(4)
    // Force an even row count so wrapping a row upward by totalRows * rowHeight preserves odd/even stagger parity.
    val totalRows = if (minRowsNeeded % 2 == 0) minRowsNeeded else minRowsNeeded + 1
    val startY = -rowHeight * 1.15f
    val recycleThresholdY = heightPx + radiusPx + 14f * density
    return FallingGridMetrics(
        cols = cols,
        actualSpacingX = actualSpacingX,
        rowHeight = rowHeight,
        totalRows = totalRows,
        startY = startY,
        recycleThresholdY = recycleThresholdY
    )
}

private data class SoapBubbleCell(
    val id: Int,
    var cx: Float,
    var cy: Float,
    var radius: Float,
    var phaseDeg: Float,
    var paletteIdx: Int,
    var pitchScale: Float,
    var isPopped: Boolean = false,
    var popAnim: Float = 0f,
    var pressIndent: Float = 0f
)

private class FallingBubbleRow(
    var cy: Float,
    val cells: Array<SoapBubbleCell>
)

private class BubbleRenderCache(
    val sprites: List<ImageBitmap>,
    val sweepBrushes: List<Brush>,
    val rimStroke: Stroke,
    val halfSpritePx: Float
)

private val SoapFilmColorsDark = listOf(
    Color(0xFF66F0FF) to Color(0xFFFF79E0),
    Color(0xFF8CFFB3) to Color(0xFF70BFFF),
    Color(0xFFFFDF7A) to Color(0xFFFF8AB8),
    Color(0xFF91A7FF) to Color(0xFF5CF2E0),
    Color(0xFFFF9DE6) to Color(0xFF8CE8FF)
)

private val SoapFilmColorsLight = listOf(
    Color(0xFF289CB8) to Color(0xFFC4559A),
    Color(0xFF2E9C6E) to Color(0xFF3E7EC2),
    Color(0xFFD08C34) to Color(0xFFCC5884),
    Color(0xFF5567B8) to Color(0xFF2BA89C),
    Color(0xFFB55D9E) to Color(0xFF3890B8)
)

private fun bubbleSoundDisplayName(soundId: String): String =
    if (soundId == "DEFAULT_BUBBLE") "默认泡泡"
    else AsmrTriggerSound.entries.find { it.name == soundId }?.displayName ?: "默认泡泡"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BubbleWrapScene(
    themeMode: ThemeMode,
    audioEngine: SereneAudioEngine,
    hapticEngine: HapticEngine,
    sessionPops: Long,
    todayPops: Long,
    totalPops: Long,
    bubbleSoundId: String,
    initialBubbleRadiusDp: Float = 25f,
    initialBubbleVolume: Float = 0.90f,
    bubbleModeId: String = BubbleWrapMode.REGULAR.id,
    initialFallingSpeed: Float = 1.0f,
    onSelectBubbleSound: (String) -> Unit,
    onBubbleRadiusChange: (Float) -> Unit = {},
    onBubbleVolumeChange: (Float) -> Unit = {},
    onSelectBubbleMode: (String) -> Unit = {},
    onFallingSpeedChange: (Float) -> Unit = {},
    onBubblePopped: () -> Unit,
    onClearCounts: () -> Unit,
    showOnboardingHint: Boolean = false,
    onDismissOnboardingHint: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isDark = themeMode.isDark
    val densityObj = LocalDensity.current
    val density = densityObj.density
    val statusTopPx = WindowInsets.statusBars.getTop(densityObj).toFloat()
    val navBottomPx = WindowInsets.navigationBars.getBottom(densityObj).toFloat()
    val touchSlopPx = 10f * density
    val paletteSet = if (isDark) SoapFilmColorsDark else SoapFilmColorsLight

    val currentBubbleSound by rememberUpdatedState(bubbleSoundId)
    val currentDismissHint by rememberUpdatedState(onDismissOnboardingHint)
    val bubbleMode = BubbleWrapMode.fromId(bubbleModeId)
    val currentBubbleMode by rememberUpdatedState(bubbleMode)

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    // Plain ArrayList avoids Compose SnapshotStateList tracking overhead during 60fps pooled updates;
    // Canvas observes frameCounter directly.
    val bubbles = remember { ArrayList<SoapBubbleCell>(160) }
    val fallingRows = remember { ArrayList<FallingBubbleRow>(32) }
    var fallingMetrics by remember { mutableStateOf<FallingGridMetrics?>(null) }
    var rowWrapCounter by remember { mutableIntStateOf(0) }
    var regularBubbleCount by remember { mutableIntStateOf(0) }
    var poppedInSheet by remember { mutableIntStateOf(0) }
    var sheetGeneration by remember { mutableIntStateOf(0) }
    var bubbleRadiusDp by remember(initialBubbleRadiusDp) { mutableFloatStateOf(initialBubbleRadiusDp) }
    var bubbleVolume by remember(initialBubbleVolume) { mutableFloatStateOf(initialBubbleVolume) }
    var fallingSpeed by remember(initialFallingSpeed) { mutableFloatStateOf(initialFallingSpeed) }
    val currentFallingSpeed by rememberUpdatedState(fallingSpeed)
    var isSettingsOpen by remember { mutableStateOf(false) }
    var isPosterDialogOpen by remember { mutableStateOf(false) }
    var captureThumbnailRequested by remember { mutableStateOf(false) }
    var capturedThumbnail by remember { mutableStateOf<ImageBitmap?>(null) }
    val sceneGraphicsLayer = rememberGraphicsLayer()
    var frameCounter by remember { mutableLongStateOf(0L) }
    val wakeLoop = remember { Channel<Unit>(Channel.CONFLATED) }
    var lastInteractionMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var isFallingIdlePaused by remember { mutableStateOf(false) }

    fun markBubbleInteraction() {
        lastInteractionMs = System.currentTimeMillis()
        if (isFallingIdlePaused) {
            isFallingIdlePaused = false
            wakeLoop.trySend(Unit)
        }
    }

    LaunchedEffect(bubbleMode, lastInteractionMs, isSettingsOpen, isPosterDialogOpen) {
        if (bubbleMode == BubbleWrapMode.FALLING && !isSettingsOpen && !isPosterDialogOpen) {
            isFallingIdlePaused = false
            delay(BUBBLE_FALLING_IDLE_TIMEOUT_MS)
            isFallingIdlePaused = true
        } else {
            isFallingIdlePaused = false
            wakeLoop.trySend(Unit)
        }
    }

    val radiusPx = bubbleRadiusDp * density

    // Pre-bake 5 static iridescent sprites & sweep brushes whenever radius/theme changes
    // so 60fps falling rendering triggers zero per-frame Brush/Shader allocations.
    val renderCache = remember(radiusPx, isDark, density) {
        val paddingPx = 3f * density
        val spriteSidePx = ceil((radiusPx + paddingPx) * 2f).toInt().coerceAtLeast(8)
        val halfSide = spriteSidePx * 0.5f
        val center = Offset(halfSide, halfSide)
        val drawScope = CanvasDrawScope()

        val sprites = paletteSet.map { pair ->
            val bitmap = ImageBitmap(spriteSidePx, spriteSidePx, ImageBitmapConfig.Argb8888)
            val canvas = ComposeCanvas(bitmap)
            drawScope.draw(
                density = densityObj,
                layoutDirection = LayoutDirection.Ltr,
                canvas = canvas,
                size = Size(spriteSidePx.toFloat(), spriteSidePx.toFloat())
            ) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to (if (isDark) Color.Transparent else Color.White.copy(alpha = 0.25f)),
                            0.62f to Color.Transparent,
                            0.86f to pair.first.copy(alpha = if (isDark) 0.14f else 0.18f),
                            0.97f to pair.second.copy(alpha = if (isDark) 0.34f else 0.36f),
                            1.0f to Color.Transparent
                        ),
                        center = center,
                        radius = radiusPx
                    ),
                    radius = radiusPx,
                    center = center
                )
                drawArc(
                    color = pair.second.copy(alpha = 0.42f),
                    startAngle = 22f,
                    sweepAngle = 72f,
                    useCenter = false,
                    topLeft = Offset(center.x - radiusPx * 0.78f, center.y - radiusPx * 0.78f),
                    size = Size(radiusPx * 1.56f, radiusPx * 1.56f),
                    style = Stroke(width = 1.8f * density, cap = StrokeCap.Round)
                )
                drawArc(
                    color = Color.White.copy(alpha = if (isDark) 0.92f else 0.95f),
                    startAngle = 205f,
                    sweepAngle = 54f,
                    useCenter = false,
                    topLeft = Offset(center.x - radiusPx * 0.72f, center.y - radiusPx * 0.72f),
                    size = Size(radiusPx * 1.44f, radiusPx * 1.44f),
                    style = Stroke(width = 2.2f * density, cap = StrokeCap.Round)
                )
                drawCircle(
                    color = Color.White.copy(alpha = if (isDark) 0.85f else 0.92f),
                    radius = radiusPx * 0.11f,
                    center = Offset(center.x - radiusPx * 0.36f, center.y - radiusPx * 0.42f)
                )
            }
            bitmap
        }

        val sweepBrushes = paletteSet.map { pair ->
            Brush.sweepGradient(
                colors = listOf(
                    pair.first.copy(alpha = if (isDark) 0.85f else 0.78f),
                    pair.second.copy(alpha = if (isDark) 0.85f else 0.78f),
                    Color(0xFFFFD86B).copy(alpha = if (isDark) 0.72f else 0.78f),
                    Color(0xFF4CD3A2).copy(alpha = if (isDark) 0.82f else 0.76f),
                    pair.first.copy(alpha = if (isDark) 0.85f else 0.78f)
                ),
                center = Offset.Zero
            )
        }

        BubbleRenderCache(
            sprites = sprites,
            sweepBrushes = sweepBrushes,
            rimStroke = Stroke(width = 1.65f * density),
            halfSpritePx = halfSide
        )
    }

    LaunchedEffect(captureThumbnailRequested) {
        if (captureThumbnailRequested) {
            frameCounter++
            withFrameNanos { }
            withFrameNanos { }
            capturedThumbnail = try {
                sceneGraphicsLayer.toImageBitmap()
            } catch (_: Throwable) {
                null
            }
            captureThumbnailRequested = false
            isPosterDialogOpen = true
        }
    }

    fun rebuildRegularSheet(size: IntSize) {
        if (size.width <= 0 || size.height <= 0) return
        bubbles.clear()
        fallingRows.clear()
        fallingMetrics = null

        val topMargin = statusTopPx + 50f * density
        val bottomMargin = navBottomPx + 22f * density
        val sideMargin = 14f * density
        val availW = (size.width - sideMargin * 2f).coerceAtLeast(100f)
        val availH = (size.height - topMargin - bottomMargin).coerceAtLeast(100f)

        val cellSpacingX = radiusPx * 2.24f
        val cols = (availW / cellSpacingX).toInt().coerceIn(3, 14)
        val actualSpacingX = availW / cols
        val rowHeight = radiusPx * 2.02f
        val rows = (availH / rowHeight).toInt().coerceIn(4, 24)

        val startY = topMargin + radiusPx + 4f * density
        val paletteCount = paletteSet.size

        var id = 0
        val rng = Random(sheetGeneration + 109)
        for (r in 0 until rows) {
            val colsInRow = if (r % 2 == 1 && cols > 3) cols - 1 else cols
            val rowWidth = (colsInRow - 1) * actualSpacingX
            val startX = (size.width - rowWidth) * 0.5f
            for (c in 0 until colsInRow) {
                val cx = startX + c * actualSpacingX
                val cy = startY + r * rowHeight
                bubbles.add(
                    SoapBubbleCell(
                        id = id++,
                        cx = cx,
                        cy = cy,
                        radius = radiusPx,
                        phaseDeg = rng.nextFloat() * 360f,
                        paletteIdx = (r * 2 + c + sheetGeneration) % paletteCount,
                        pitchScale = 0.85f + rng.nextFloat() * 0.35f
                    )
                )
            }
        }
        regularBubbleCount = bubbles.size
        poppedInSheet = 0
        frameCounter++
    }

    fun rebuildFallingGrid(size: IntSize) {
        if (size.width <= 0 || size.height <= 0) return
        bubbles.clear()
        fallingRows.clear()

        val metrics = computeFallingGridMetrics(
            widthPx = size.width.toFloat(),
            heightPx = size.height.toFloat(),
            radiusPx = radiusPx,
            density = density
        )
        fallingMetrics = metrics
        rowWrapCounter = 0

        val paletteCount = paletteSet.size
        val rng = Random(409 + size.width + radiusPx.roundToInt())
        var id = 0
        for (r in 0 until metrics.totalRows) {
            val colsInRow = if (r % 2 == 1 && metrics.cols > 3) metrics.cols - 1 else metrics.cols
            val rowWidth = (colsInRow - 1) * metrics.actualSpacingX
            val startX = (size.width - rowWidth) * 0.5f
            val rowCy = metrics.startY + r * metrics.rowHeight
            val rowCells = Array(colsInRow) { c ->
                val cell = SoapBubbleCell(
                    id = id++,
                    cx = startX + c * metrics.actualSpacingX,
                    cy = rowCy,
                    radius = radiusPx,
                    phaseDeg = rng.nextFloat() * 360f,
                    paletteIdx = (r * 2 + c) % paletteCount,
                    pitchScale = 0.85f + rng.nextFloat() * 0.35f
                )
                bubbles.add(cell)
                cell
            }
            fallingRows.add(FallingBubbleRow(cy = rowCy, cells = rowCells))
        }
        regularBubbleCount = bubbles.size
        poppedInSheet = 0
        frameCounter++
        wakeLoop.trySend(Unit)
    }

    LaunchedEffect(canvasSize, sheetGeneration, bubbleRadiusDp, isDark, bubbleMode) {
        if (bubbleMode == BubbleWrapMode.REGULAR) {
            rebuildRegularSheet(canvasSize)
        } else {
            rebuildFallingGrid(canvasSize)
        }
    }

    LaunchedEffect(poppedInSheet, regularBubbleCount, bubbleMode) {
        if (bubbleMode == BubbleWrapMode.REGULAR && regularBubbleCount > 0 && poppedInSheet >= regularBubbleCount) {
            delay(400L)
            sheetGeneration++
            hapticEngine.triggerOrbFeedback(heavy = false)
        }
    }

    LaunchedEffect(bubbleMode, isPosterDialogOpen, isFallingIdlePaused) {
        var lastNanos = withFrameNanos { it }
        val fallSpeedPxPerSec = 52f * density
        val paletteCount = SoapFilmColorsDark.size
        while (true) {
            val mode = currentBubbleMode
            val shouldRun = when (mode) {
                BubbleWrapMode.FALLING -> {
                    if (canvasSize.width <= 0 || canvasSize.height <= 0 || isPosterDialogOpen || fallingRows.isEmpty()) {
                        false
                    } else if (!isFallingIdlePaused) {
                        true
                    } else {
                        var hasTransientAnim = false
                        for (i in 0 until bubbles.size) {
                            val cell = bubbles[i]
                            if ((cell.isPopped && cell.popAnim < 1f) || (!cell.isPopped && cell.pressIndent > 0f)) {
                                hasTransientAnim = true
                                break
                            }
                        }
                        hasTransientAnim
                    }
                }
                BubbleWrapMode.REGULAR -> {
                    var active = false
                    for (i in 0 until bubbles.size) {
                        val it = bubbles[i]
                        if ((it.isPopped && it.popAnim < 1f) || (!it.isPopped && it.pressIndent > 0f)) {
                            active = true
                            break
                        }
                    }
                    active
                }
            }
            if (!shouldRun) {
                wakeLoop.receive()
                lastNanos = withFrameNanos { it }
                continue
            }
            withFrameNanos { now ->
                val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = now
                var anyDirty = false
                if (mode == BubbleWrapMode.FALLING) {
                    val metrics = fallingMetrics
                    if (metrics != null) {
                        val dy = if (isFallingIdlePaused) 0f else fallSpeedPxPerSec * currentFallingSpeed * dt
                        val wrapSpan = metrics.totalRows * metrics.rowHeight
                        val dPhase = if (isFallingIdlePaused) 0f else dt * 14f
                        val dPop = dt * 5.2f
                        val dPress = dt * 5.5f

                        for (r in 0 until fallingRows.size) {
                            val row = fallingRows[r]
                            row.cy += dy
                            var wrapped = false
                            while (row.cy > metrics.recycleThresholdY) {
                                row.cy -= wrapSpan
                                wrapped = true
                            }
                            val cells = row.cells
                            if (wrapped) {
                                val wrapSeed = ++rowWrapCounter
                                for (c in cells.indices) {
                                    val cell = cells[c]
                                    cell.cy = row.cy
                                    cell.isPopped = false
                                    cell.popAnim = 0f
                                    cell.pressIndent = 0f
                                    cell.phaseDeg = ((cell.id * 47 + wrapSeed * 73) % 360).toFloat()
                                    cell.paletteIdx = (cell.paletteIdx + 1) % paletteCount
                                }
                            } else {
                                for (c in cells.indices) {
                                    val cell = cells[c]
                                    cell.cy = row.cy
                                    if (cell.isPopped) {
                                        if (cell.popAnim < 1f) {
                                            cell.popAnim = (cell.popAnim + dPop).coerceAtMost(1f)
                                        }
                                    } else {
                                        cell.phaseDeg = (cell.phaseDeg + dPhase) % 360f
                                        if (cell.pressIndent > 0f) {
                                            cell.pressIndent = (cell.pressIndent - dPress).coerceAtLeast(0f)
                                        }
                                    }
                                }
                            }
                        }
                        anyDirty = true
                    }
                } else {
                    val dPop = dt * 5.2f
                    val dPress = dt * 5.5f
                    for (i in 0 until bubbles.size) {
                        val b = bubbles[i]
                        if (b.isPopped && b.popAnim < 1f) {
                            b.popAnim = (b.popAnim + dPop).coerceAtMost(1f)
                            anyDirty = true
                        }
                        if (!b.isPopped && b.pressIndent > 0f) {
                            b.pressIndent = (b.pressIndent - dPress).coerceAtLeast(0f)
                            anyDirty = true
                        }
                    }
                }
                if (anyDirty) frameCounter++
            }
        }
    }

    fun popBubble(bubble: SoapBubbleCell) {
        if (bubble.isPopped) return
        bubble.isPopped = true
        bubble.popAnim = 0.04f
        bubble.pressIndent = 0f
        poppedInSheet++
        onBubblePopped()
        val pan = if (canvasSize.width > 0) {
            (((bubble.cx / canvasSize.width.toFloat()) - 0.5f) * 2f).coerceIn(-0.92f, 0.92f)
        } else 0f
        audioEngine.playBubbleCollisionSound(currentBubbleSound, bubble.pitchScale, bubbleVolume, pan = pan)
        hapticEngine.triggerBubblePop(0.88f)
        frameCounter++
        wakeLoop.trySend(Unit)
    }

    val bgModifier = when {
        themeMode == ThemeMode.NIGHT_BLACK -> Modifier.background(Color.Black)
        isDark -> Modifier.background(MaterialTheme.colorScheme.background)
        else -> Modifier.background(
            Brush.verticalGradient(
                colors = listOf(
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f),
                    MaterialTheme.colorScheme.background,
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.22f)
                )
            )
        )
    }

    Box(
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    if (captureThumbnailRequested) {
                        sceneGraphicsLayer.record {
                            this@drawWithContent.drawContent()
                        }
                        drawLayer(sceneGraphicsLayer)
                    } else {
                        drawContent()
                    }
                }
                .then(bgModifier)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("bubbles_canvas")
                    .onSizeChanged { canvasSize = it }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            currentDismissHint()
                            markBubbleInteraction()
                            var downBubble: SoapBubbleCell? = null
                            for (i in 0 until bubbles.size) {
                                val candidate = bubbles[i]
                                if (!candidate.isPopped &&
                                    hypot(down.position.x - candidate.cx, down.position.y - candidate.cy) <= candidate.radius * 1.15f
                                ) {
                                    downBubble = candidate
                                    break
                                }
                            }
                            if (downBubble != null) {
                                downBubble.pressIndent = 0.65f
                                hapticEngine.triggerParticleBrush()
                                frameCounter++
                                wakeLoop.trySend(Unit)
                            }

                            var movedPastSlop = false
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull() ?: break
                                if (!change.pressed) {
                                    if (!movedPastSlop && downBubble != null && !downBubble.isPopped) {
                                        popBubble(downBubble)
                                    }
                                    break
                                }

                                val pos = change.position
                                if (hypot(pos.x - down.position.x, pos.y - down.position.y) > touchSlopPx) {
                                    movedPastSlop = true
                                }
                                if (movedPastSlop) {
                                    markBubbleInteraction()
                                    for (i in 0 until bubbles.size) {
                                        val b = bubbles[i]
                                        if (!b.isPopped && hypot(pos.x - b.cx, pos.y - b.cy) <= b.radius * 1.1f) {
                                            popBubble(b)
                                        }
                                    }
                                }
                            }
                        }
                    }
            ) {
                val tick = frameCounter
                if (tick >= 0) {
                    val canvasH = size.height
                    val halfSprite = renderCache.halfSpritePx
                    val sprites = renderCache.sprites
                    val sweepBrushes = renderCache.sweepBrushes
                    val rimStroke = renderCache.rimStroke

                    for (i in 0 until bubbles.size) {
                        val b = bubbles[i]
                        // Cull off-screen rows/bubbles so GPU/CPU never draw outside viewport
                        if (b.cy + b.radius * 2f < -4f || b.cy - b.radius * 2f > canvasH + 4f) {
                            continue
                        }
                        if (!b.isPopped) {
                            val sprite = sprites[b.paletteIdx % sprites.size]
                            val sweepBrush = sweepBrushes[b.paletteIdx % sweepBrushes.size]
                            if (b.pressIndent <= 0.001f) {
                                drawImage(
                                    image = sprite,
                                    topLeft = Offset(b.cx - halfSprite, b.cy - halfSprite)
                                )
                                withTransform({
                                    translate(b.cx, b.cy)
                                    rotate(degrees = b.phaseDeg, pivot = Offset.Zero)
                                }) {
                                    drawCircle(
                                        brush = sweepBrush,
                                        radius = b.radius,
                                        center = Offset.Zero,
                                        style = rimStroke
                                    )
                                }
                            } else {
                                val scale = 1f - b.pressIndent * 0.12f
                                withTransform({
                                    translate(b.cx, b.cy)
                                    scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
                                }) {
                                    drawImage(
                                        image = sprite,
                                        topLeft = Offset(-halfSprite, -halfSprite)
                                    )
                                    rotate(degrees = b.phaseDeg, pivot = Offset.Zero) {
                                        drawCircle(
                                            brush = sweepBrush,
                                            radius = b.radius,
                                            center = Offset.Zero,
                                            style = rimStroke
                                        )
                                    }
                                }
                            }
                        } else if (b.popAnim < 1f) {
                            val pair = paletteSet[b.paletteIdx % paletteSet.size]
                            val burstAlpha = (1f - b.popAnim) * (1f - b.popAnim)
                            val expandR = b.radius * (1.0f + b.popAnim * 0.95f)
                            drawCircle(
                                color = pair.first.copy(alpha = burstAlpha * 0.65f),
                                radius = expandR,
                                center = Offset(b.cx, b.cy),
                                style = Stroke(width = 1.6f * density * (1f - b.popAnim * 0.5f))
                            )
                            val dropletRadius = (2.4f * (1f - b.popAnim * 0.6f)) * density
                            val dist = b.radius * (0.85f + b.popAnim * 1.15f)
                            for (d in 0 until 7) {
                                val angle = (b.phaseDeg + d * 51.4f) * (PI / 180.0)
                                val dx = b.cx + (cos(angle) * dist).toFloat()
                                val dy = b.cy + (sin(angle) * dist).toFloat()
                                drawCircle(
                                    color = (if (d % 2 == 0) pair.first else pair.second).copy(alpha = burstAlpha * 0.9f),
                                    radius = dropletRadius,
                                    center = Offset(dx, dy)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Pure numeric counter at top: session / today / total (tap to generate shareable poster)
        Surface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 10.dp)
                .clip(RoundedCornerShape(20.dp))
                .clickable {
                    currentDismissHint()
                    markBubbleInteraction()
                    hapticEngine.triggerGearTick(0.45f)
                    if (!captureThumbnailRequested) {
                        captureThumbnailRequested = true
                    }
                }
                .testTag("bubbles_counter_pill"),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.84f),
            tonalElevation = 2.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "$sessionPops / $todayPops / $totalPops",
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

        // Bottom-left settings button
        BottomLeftSettingsButton(
            onClick = {
                currentDismissHint()
                markBubbleInteraction()
                hapticEngine.triggerGearTick(0.5f)
                isSettingsOpen = true
            },
            forceDarkStyle = isDark,
            modifier = Modifier.align(Alignment.BottomStart)
        )

        // Subtle power-saving idle pill when Falling mode pauses after 1 min of inactivity
        AnimatedVisibility(
            visible = bubbleMode == BubbleWrapMode.FALLING && isFallingIdlePaused,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 22.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                tonalElevation = 3.dp,
                modifier = Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .border(
                        width = 0.7.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(22.dp)
                    )
                    .clickable {
                        hapticEngine.triggerGearTick(0.45f)
                        markBubbleInteraction()
                    }
                    .testTag("bubbles_idle_paused_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "无操作已休眠 · 轻触继续飘落",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        GameOnboardingHintOverlay(
            visible = showOnboardingHint,
            onDismiss = currentDismissHint,
            forceDarkStyle = isDark
        )
    }

    if (isSettingsOpen) {
        ModalBottomSheet(
            onDismissRequest = {
                markBubbleInteraction()
                isSettingsOpen = false
            },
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
                // Mode Selector: Regular vs Falling
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.bubbles_mode),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BubbleModeChoiceCard(
                            label = stringResource(R.string.bubbles_mode_regular),
                            icon = Icons.Rounded.GridView,
                            selected = bubbleMode == BubbleWrapMode.REGULAR,
                            onClick = {
                                hapticEngine.triggerGearTick(0.45f)
                                onSelectBubbleMode(BubbleWrapMode.REGULAR.id)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bubbles_mode_regular")
                        )
                        BubbleModeChoiceCard(
                            label = stringResource(R.string.bubbles_mode_falling),
                            icon = Icons.Rounded.AutoAwesome,
                            selected = bubbleMode == BubbleWrapMode.FALLING,
                            onClick = {
                                hapticEngine.triggerGearTick(0.45f)
                                onSelectBubbleMode(BubbleWrapMode.FALLING.id)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bubbles_mode_falling")
                        )
                    }

                    Text(
                        text = bubbleMode.description,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                // Reset sheet button placed right after Regular Mode
                AnimatedVisibility(visible = bubbleMode == BubbleWrapMode.REGULAR) {
                    Button(
                        onClick = {
                            sheetGeneration++
                            hapticEngine.triggerBubblePop(0.55f)
                            isSettingsOpen = false
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sheet_reset_bubbles_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(text = stringResource(R.string.bubbles_reset))
                    }
                }

                // Falling speed slider (wide 0.2x..5.0x range) shown under Falling Mode
                AnimatedVisibility(visible = bubbleMode == BubbleWrapMode.FALLING) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.bubbles_falling_speed),
                                style = MaterialTheme.typography.labelMedium
                            )
                            Text(
                                text = "${String.format(Locale.US, "%.1f", fallingSpeed)}x",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = fallingSpeed,
                            onValueChange = { fallingSpeed = it },
                            onValueChangeFinished = { onFallingSpeedChange(fallingSpeed) },
                            valueRange = 0.2f..5.0f,
                            modifier = Modifier.testTag("bubbles_falling_speed_slider")
                        )
                    }
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.bubbles_size),
                            style = MaterialTheme.typography.labelMedium
                        )
                        Text(
                            text = if (bubbleMode == BubbleWrapMode.REGULAR) {
                                "${bubbleRadiusDp.roundToInt()}dp · ${regularBubbleCount}颗"
                            } else {
                                "${bubbleRadiusDp.roundToInt()}dp · ${String.format(Locale.US, "%.1f", fallingSpeed)}x"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = bubbleRadiusDp,
                        onValueChange = { bubbleRadiusDp = it },
                        onValueChangeFinished = { onBubbleRadiusChange(bubbleRadiusDp) },
                        valueRange = 16f..42f
                    )
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.bubbles_volume),
                            style = MaterialTheme.typography.labelMedium
                        )
                        Text(
                            text = "${(bubbleVolume * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = bubbleVolume,
                        onValueChange = { bubbleVolume = it },
                        onValueChangeFinished = { onBubbleVolumeChange(bubbleVolume) },
                        valueRange = 0f..1f
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.bubbles_sound),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = bubbleSoundDisplayName(bubbleSoundId),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val isDefaultChosen = bubbleSoundId == "DEFAULT_BUBBLE"
                    BubbleSoundChip(
                        label = "默认泡泡",
                        selected = isDefaultChosen,
                        onClick = {
                            onSelectBubbleSound("DEFAULT_BUBBLE")
                            audioEngine.playBubbleCollisionSound("DEFAULT_BUBBLE", 1.0f, bubbleVolume)
                            hapticEngine.triggerBubblePop(0.75f)
                        }
                    )

                    AsmrTriggerSound.entries.forEach { sound ->
                        val chosen = bubbleSoundId == sound.name
                        BubbleSoundChip(
                            label = sound.displayName,
                            selected = chosen,
                            onClick = {
                                onSelectBubbleSound(sound.name)
                                audioEngine.playBubbleCollisionSound(sound.name, 1.0f, bubbleVolume)
                                hapticEngine.triggerBubblePop(0.75f)
                            }
                        )
                    }
                }
            }
        }
    }

    if (isPosterDialogOpen) {
        GamePosterDialog(
            gameName = stringResource(R.string.nav_bubbles),
            actionVerb = "按破",
            todayCount = todayPops,
            totalCount = totalPops,
            thumbnail = capturedThumbnail,
            themeMode = themeMode,
            hapticEngine = hapticEngine,
            onClearCounts = {
                onClearCounts()
                hapticEngine.triggerGearTick(0.55f)
            },
            onDismiss = {
                markBubbleInteraction()
                isPosterDialogOpen = false
                capturedThumbnail = null
            }
        )
    }
}

@Composable
private fun BubbleModeChoiceCard(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        },
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .border(
                width = if (selected) 1.5.dp else 0.6.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun BubbleSoundChip(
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
