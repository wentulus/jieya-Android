package com.example.ui.scenes.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.HapticEngine
import com.example.audio.ThemeMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private enum class HomeSceneKind { GEARS, BUBBLES, PARTICLES, WATER }

private data class HomeGameCardData(
    val route: String,
    val titleRes: Int,
    val subtitle: String,
    val accentColor: Color,
    val tintBgLight: Color,
    val tintBgDark: Color,
    val kind: HomeSceneKind
)

private val HomeGameCards = listOf(
    HomeGameCardData(
        route = "gears",
        titleRes = R.string.nav_gears,
        subtitle = "拨动机械棘轮 · 随心搭配",
        accentColor = Color(0xFF6B7FD7),
        tintBgLight = Color(0xFFEEF1FB),
        tintBgDark = Color(0xFF191D2D),
        kind = HomeSceneKind.GEARS
    ),
    HomeGameCardData(
        route = "bubbles",
        titleRes = R.string.nav_bubbles,
        subtitle = "清透肥皂泡 · 轻触即破",
        accentColor = Color(0xFF3FAAD8),
        tintBgLight = Color(0xFFEAF6FC),
        tintBgDark = Color(0xFF14212B),
        kind = HomeSceneKind.BUBBLES
    ),
    HomeGameCardData(
        route = "particles",
        titleRes = R.string.nav_particles,
        subtitle = "指尖绘流光 · 五声音阶",
        accentColor = Color(0xFFD277A5),
        tintBgLight = Color(0xFFFBEEF5),
        tintBgDark = Color(0xFF251926),
        kind = HomeSceneKind.PARTICLES
    ),
    HomeGameCardData(
        route = "water",
        titleRes = R.string.nav_water,
        subtitle = "重力翻滚 · 清脆石音",
        accentColor = Color(0xFF4CA89A),
        tintBgLight = Color(0xFFEBF7F4),
        tintBgDark = Color(0xFF142322),
        kind = HomeSceneKind.WATER
    )
)

@Composable
fun HomeScreen(
    themeMode: ThemeMode,
    hapticEngine: HapticEngine,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = themeMode.isDark

    val infiniteTransition = rememberInfiniteTransition(label = "home_sun_glow")
    val glowPulse by infiniteTransition.animateFloat(
        initialValue = 0.93f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sun_halo_pulse"
    )

    val bgModifier = when {
        themeMode == ThemeMode.NIGHT_BLACK -> Modifier.background(Color.Black)
        isDark -> Modifier.background(
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF1A1D26),
                    MaterialTheme.colorScheme.background,
                    Color(0xFF14161D)
                )
            )
        )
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .then(bgModifier)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 580.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // App-icon duck mascot with soft luminous breathing halo
            var duckSquished by remember { mutableStateOf(false) }
            LaunchedEffect(duckSquished) {
                if (duckSquished) {
                    kotlinx.coroutines.delay(140L)
                    duckSquished = false
                }
            }
            val duckScale by animateFloatAsState(
                targetValue = if (duckSquished) 0.92f else 1.0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "duck_bounce"
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.48f
                    val baseR = 52.dp.toPx()

                    val auraR = baseR * 1.85f * glowPulse
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFFF3B0).copy(alpha = if (isDark) 0.34f else 0.48f),
                                Color(0xFFFFDF78).copy(alpha = if (isDark) 0.14f else 0.22f),
                                Color.Transparent
                            ),
                            center = Offset(cx, cy),
                            radius = auraR
                        ),
                        radius = auraR,
                        center = Offset(cx, cy)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(108.dp)
                        .graphicsLayer {
                            scaleX = duckScale
                            scaleY = duckScale
                        }
                        .clip(CircleShape)
                        .border(
                            width = 2.dp,
                            color = Color(0xFFFFF3B0).copy(alpha = if (isDark) 0.55f else 0.85f),
                            shape = CircleShape
                        )
                        .testTag("home_duck_mascot")
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            duckSquished = true
                            hapticEngine.triggerBubblePop(0.75f)
                        }
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.duck_icon_contrast_1796646873741),
                        contentDescription = stringResource(R.string.app_name),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 1.24f
                                scaleY = 1.24f
                            }
                    )
                }
            }

            Text(
                text = "放慢呼吸 · 选一处角落静心",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.about_tagline),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(22.dp))

            // 2x2 Large Distinct Game Cards
            HomeGameCards.chunked(2).forEachIndexed { rowIndex, rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    rowItems.forEach { card ->
                        HomeGameCard(
                            card = card,
                            isDark = isDark,
                            onClick = {
                                hapticEngine.triggerOrbFeedback(heavy = false)
                                onNavigate(card.route)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (rowIndex == 0) {
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Bottom quick actions for Theme/Soundscape Settings & About
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .border(
                            width = 0.8.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(20.dp)
                        )
                        .testTag("home_nav_settings")
                        .clickable {
                            hapticEngine.triggerOrbFeedback(heavy = false)
                            onNavigate("settings")
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = stringResource(R.string.nav_settings),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "主题与环境声",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(start = 8.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .border(
                            width = 0.8.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(20.dp)
                        )
                        .testTag("home_nav_about")
                        .clickable {
                            hapticEngine.triggerOrbFeedback(heavy = false)
                            onNavigate("about")
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = stringResource(R.string.nav_about),
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.about_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(start = 8.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun HomeGameCard(
    card: HomeGameCardData,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardColor = if (isDark) card.tintBgDark else card.tintBgLight
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = cardColor,
        tonalElevation = if (isDark) 2.dp else 1.dp,
        modifier = modifier
            .height(156.dp)
            .clip(RoundedCornerShape(26.dp))
            .border(
                width = 1.dp,
                color = card.accentColor.copy(alpha = if (isDark) 0.38f else 0.30f),
                shape = RoundedCornerShape(26.dp)
            )
            .testTag("home_nav_${card.route}")
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Canvas(modifier = Modifier.size(52.dp)) {
                drawSceneEmblem(card.kind, card.accentColor, isDark)
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = stringResource(card.titleRes),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = card.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun DrawScope.drawSceneEmblem(
    kind: HomeSceneKind,
    accent: Color,
    isDark: Boolean
) {
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    when (kind) {
        HomeSceneKind.GEARS -> {
            val outer = size.minDimension * 0.44f
            val inner = size.minDimension * 0.33f
            val teeth = 10
            val path = Path()
            val step = (2.0 * PI) / teeth
            for (i in 0 until teeth) {
                val a0 = i * step
                val a1 = a0 + step * 0.22
                val a2 = a0 + step * 0.34
                val a3 = a0 + step * 0.60
                val a4 = a0 + step * 0.72
                val p0 = Offset(cx + (cos(a0) * inner).toFloat(), cy + (sin(a0) * inner).toFloat())
                val p1 = Offset(cx + (cos(a1) * inner).toFloat(), cy + (sin(a1) * inner).toFloat())
                val p2 = Offset(cx + (cos(a2) * outer).toFloat(), cy + (sin(a2) * outer).toFloat())
                val p3 = Offset(cx + (cos(a3) * outer).toFloat(), cy + (sin(a3) * outer).toFloat())
                val p4 = Offset(cx + (cos(a4) * inner).toFloat(), cy + (sin(a4) * inner).toFloat())
                if (i == 0) path.moveTo(p0.x, p0.y) else path.lineTo(p0.x, p0.y)
                path.lineTo(p1.x, p1.y); path.lineTo(p2.x, p2.y); path.lineTo(p3.x, p3.y); path.lineTo(p4.x, p4.y)
            }
            path.close()
            drawPath(path, color = accent.copy(alpha = 0.25f))
            drawPath(path, color = accent, style = Stroke(width = 2.dp.toPx()))
            drawCircle(color = accent, radius = inner * 0.42f, center = Offset(cx, cy), style = Stroke(width = 2.dp.toPx()))
        }

        HomeSceneKind.BUBBLES -> {
            val centers = listOf(
                Triple(Offset(cx - 8.dp.toPx(), cy + 6.dp.toPx()), 13.dp.toPx(), Color(0xFF5CE1E6)),
                Triple(Offset(cx + 10.dp.toPx(), cy - 5.dp.toPx()), 11.dp.toPx(), Color(0xFFFF8AD8)),
                Triple(Offset(cx + 7.dp.toPx(), cy + 12.dp.toPx()), 7.5.dp.toPx(), Color(0xFFFFDF7A))
            )
            centers.forEach { (center, r, tint) ->
                drawCircle(color = tint.copy(alpha = 0.20f), radius = r, center = center)
                drawCircle(color = accent, radius = r, center = center, style = Stroke(width = 1.6.dp.toPx()))
                drawArc(
                    color = if (isDark) Color.White.copy(alpha = 0.85f) else Color.White,
                    startAngle = 210f,
                    sweepAngle = 55f,
                    useCenter = false,
                    topLeft = Offset(center.x - r * 0.65f, center.y - r * 0.65f),
                    size = Size(r * 1.3f, r * 1.3f),
                    style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        HomeSceneKind.PARTICLES -> {
            val dots = listOf(
                Triple(Offset(cx - 12.dp.toPx(), cy + 7.dp.toPx()), 7.dp.toPx(), accent),
                Triple(Offset(cx + 2.dp.toPx(), cy - 8.dp.toPx()), 10.dp.toPx(), Color(0xFFBA68C8)),
                Triple(Offset(cx + 14.dp.toPx(), cy + 5.dp.toPx()), 6.dp.toPx(), Color(0xFFFFAB91)),
                Triple(Offset(cx - 4.dp.toPx(), cy + 14.dp.toPx()), 4.5.dp.toPx(), Color(0xFF81D4FA))
            )
            dots.forEach { (pos, r, c) ->
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.9f), c.copy(alpha = 0.65f), Color.Transparent),
                        center = pos,
                        radius = r * 1.8f
                    ),
                    radius = r * 1.8f,
                    center = pos
                )
            }
        }

        HomeSceneKind.WATER -> {
            val stones = listOf(
                Triple(Offset(cx - 8.dp.toPx(), cy + 6.dp.toPx()), Size(22.dp.toPx(), 16.dp.toPx()), -14f),
                Triple(Offset(cx + 10.dp.toPx(), cy + 8.dp.toPx()), Size(20.dp.toPx(), 15.dp.toPx()), 12f),
                Triple(Offset(cx + 1.dp.toPx(), cy - 6.dp.toPx()), Size(18.dp.toPx(), 14.dp.toPx()), -4f)
            )
            stones.forEachIndexed { idx, (center, sz, rot) ->
                val fill = if (idx == 1) Color(0xFFA9D8D3) else if (idx == 2) Color(0xFFC5D0D8) else accent.copy(alpha = 0.65f)
                rotate(rot, pivot = center) {
                    val tl = Offset(center.x - sz.width * 0.5f, center.y - sz.height * 0.5f)
                    drawOval(color = fill, topLeft = tl, size = sz)
                    drawOval(color = accent, topLeft = tl, size = sz, style = Stroke(width = 1.4.dp.toPx()))
                }
            }
        }
    }
}
