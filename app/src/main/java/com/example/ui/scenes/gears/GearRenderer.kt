package com.example.ui.scenes.gears

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.example.audio.ThemeMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private class SphereToothTemplate(
    val nx: Float,
    val ny: Float,
    val nz: Float,
    val tx: Float,
    val ty: Float,
    val tz: Float,
    val bx: Float,
    val by: Float,
    val bz: Float,
    val baseScale: Float
)

private object SphereMeshCache {
    private val cache = HashMap<Int, Array<SphereToothTemplate>>()

    fun get(teethCount: Int): Array<SphereToothTemplate> {
        val lonSteps = teethCount.coerceIn(8, 28)
        return cache.getOrPut(lonSteps) {
            val latSteps = (lonSteps / 2).coerceIn(5, 12)
            val dTheta = (2.0 * PI / lonSteps).toFloat()
            val dPhi = (PI / (latSteps + 1)).toFloat()
            val list = ArrayList<SphereToothTemplate>(lonSteps * latSteps)
            for (lat in 1..latSteps) {
                val phi = -PI.toFloat() * 0.5f + lat * dPhi
                val cosPhi = cos(phi)
                val sinPhi = sin(phi)
                val baseScale = (PI.toFloat() / lonSteps) * 0.68f * (0.4f + 0.6f * abs(cosPhi))
                for (lon in 0 until lonSteps) {
                    val theta = lon * dTheta
                    val cosTheta = cos(theta)
                    val sinTheta = sin(theta)
                    list.add(
                        SphereToothTemplate(
                            nx = cosPhi * cosTheta,
                            ny = sinPhi,
                            nz = cosPhi * sinTheta,
                            tx = -sinTheta,
                            ty = 0f,
                            tz = cosTheta,
                            bx = -sinPhi * cosTheta,
                            by = cosPhi,
                            bz = -sinPhi * sinTheta,
                            baseScale = baseScale
                        )
                    )
                }
            }
            list.toTypedArray()
        }
    }
}

internal class SphereRenderScratch {
    val sidePaths = Array(4) { Path() }
    val topPaths = Array(4) { Path() }
    val bxX = FloatArray(4)
    val bxY = FloatArray(4)
    val txX = FloatArray(4)
    val txY = FloatArray(4)
}

internal data class GearPosterSpec(
    val sphericalPaletteIdx: Int,
    val normalPaletteIdx: Int,
    val sphericalSizeFactor: Float,
    val normalSizeFactor: Float,
    val sphericalTeeth: Int,
    val normalTeeth: Int,
    val normalAngleDeg: Float,
    val sphericalFirst: Boolean,
    val diagonalFlip: Boolean,
    val jitterX1: Float,
    val jitterY1: Float,
    val jitterX2: Float,
    val jitterY2: Float,
    val rotMatrix: FloatArray
)

internal data class GearPosterPlacement(
    val sphereCx: Float,
    val sphereCy: Float,
    val sphereRadius: Float,
    val normalCx: Float,
    val normalCy: Float,
    val normalRadius: Float
)

internal fun createRandomGearPosterSpec(seed: Long): GearPosterSpec {
    val rng = Random(seed)
    val paletteOrder = RefinedGearPalettes.indices.shuffled(rng)
    val yawRad = rng.nextFloat() * 2f * PI.toFloat()
    val pitchRad = (rng.nextFloat() - 0.5f) * PI.toFloat()
    val cy = cos(yawRad)
    val sy = sin(yawRad)
    val cp = cos(pitchRad)
    val sp = sin(pitchRad)
    val rotMatrix = floatArrayOf(
        cy, sy * sp, sy * cp,
        0f, cp, -sp,
        -sy, cy * sp, cy * cp
    )
    return GearPosterSpec(
        sphericalPaletteIdx = paletteOrder[0],
        normalPaletteIdx = paletteOrder[1],
        sphericalSizeFactor = 0.21f + rng.nextFloat() * 0.07f,
        normalSizeFactor = 0.20f + rng.nextFloat() * 0.07f,
        sphericalTeeth = rng.nextInt(10, 23),
        normalTeeth = rng.nextInt(10, 25),
        normalAngleDeg = rng.nextFloat() * 360f,
        sphericalFirst = rng.nextBoolean(),
        diagonalFlip = rng.nextBoolean(),
        jitterX1 = (rng.nextFloat() - 0.5f) * 0.07f,
        jitterY1 = (rng.nextFloat() - 0.5f) * 0.07f,
        jitterX2 = (rng.nextFloat() - 0.5f) * 0.07f,
        jitterY2 = (rng.nextFloat() - 0.5f) * 0.07f,
        rotMatrix = rotMatrix
    )
}

internal fun computeGearPosterLayout(
    widthPx: Float,
    heightPx: Float,
    density: Float,
    spec: GearPosterSpec
): GearPosterPlacement {
    val minDim = min(widthPx, heightPx).coerceAtLeast(1f)
    val pad = 10f * density
    var rSphere = minDim * spec.sphericalSizeFactor
    var rNormal = minDim * spec.normalSizeFactor

    // Visual extent ratios: normal gear has top pawl striker up to ~1.16R & shadow ~1.08R; sphere has shadow ~1.10R
    val extSphere = 1.14f
    val extNormal = 1.18f

    val m1 = (if (spec.sphericalFirst) rSphere * extSphere else rNormal * extNormal) + 4f * density
    val m2 = (if (spec.sphericalFirst) rNormal * extNormal else rSphere * extSphere) + 4f * density

    val rawX1 = widthPx * (0.29f + spec.jitterX1)
    val rawY1 = heightPx * ((if (!spec.diagonalFlip) 0.34f else 0.66f) + spec.jitterY1)
    val rawX2 = widthPx * (0.71f + spec.jitterX2)
    val rawY2 = heightPx * ((if (!spec.diagonalFlip) 0.66f else 0.34f) + spec.jitterY2)

    val cx1 = rawX1.coerceIn(pad + m1, (widthPx - pad - m1).coerceAtLeast(pad + m1))
    val cy1 = rawY1.coerceIn(pad + m1, (heightPx - pad - m1).coerceAtLeast(pad + m1))
    val cx2 = rawX2.coerceIn(pad + m2, (widthPx - pad - m2).coerceAtLeast(pad + m2))
    val cy2 = rawY2.coerceIn(pad + m2, (heightPx - pad - m2).coerceAtLeast(pad + m2))

    val dist = hypot(cx2 - cx1, cy2 - cy1)
    val reqDist = (rSphere + rNormal) * 1.14f
    if (dist < reqDist && dist > 1f) {
        val scale = (dist / reqDist) * 0.96f
        rSphere *= scale
        rNormal *= scale
    }

    // Final safety clamp on radii so gears never exceed canvas bounds even on narrow viewports
    fun maxRadiusFor(cx: Float, cy: Float, ext: Float): Float {
        val availX = min(cx - pad, widthPx - pad - cx).coerceAtLeast(0f)
        val availY = min(cy - pad, heightPx - pad - cy).coerceAtLeast(0f)
        return (min(availX, availY) - 4f * density).coerceAtLeast(4f) / ext
    }

    return if (spec.sphericalFirst) {
        val safeRSphere = min(rSphere, maxRadiusFor(cx1, cy1, extSphere))
        val safeRNormal = min(rNormal, maxRadiusFor(cx2, cy2, extNormal))
        GearPosterPlacement(
            sphereCx = cx1,
            sphereCy = cy1,
            sphereRadius = safeRSphere,
            normalCx = cx2,
            normalCy = cy2,
            normalRadius = safeRNormal
        )
    } else {
        val safeRNormal = min(rNormal, maxRadiusFor(cx1, cy1, extNormal))
        val safeRSphere = min(rSphere, maxRadiusFor(cx2, cy2, extSphere))
        GearPosterPlacement(
            sphereCx = cx2,
            sphereCy = cy2,
            sphereRadius = safeRSphere,
            normalCx = cx1,
            normalCy = cy1,
            normalRadius = safeRNormal
        )
    }
}

@Composable
internal fun GearPosterThumbnailCanvas(
    seed: Long,
    themeMode: ThemeMode,
    modifier: Modifier = Modifier
) {
    val isDark = themeMode.isDark
    val density = LocalDensity.current.density
    val spec = remember(seed) { createRandomGearPosterSpec(seed) }
    val scratch = remember { SphereRenderScratch() }

    val bgModifier = when {
        themeMode == ThemeMode.NIGHT_BLACK -> Modifier.background(Color(0xFF0A0B10))
        isDark -> Modifier.background(MaterialTheme.colorScheme.background)
        else -> Modifier.background(
            Brush.verticalGradient(
                colors = listOf(
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                    MaterialTheme.colorScheme.surface,
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.36f)
                )
            )
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .then(bgModifier)
    ) {
        if (size.width <= 1f || size.height <= 1f) return@Canvas
        if (!isDark) drawSoftCanvasGrid()

        val layout = computeGearPosterLayout(
            widthPx = size.width,
            heightPx = size.height,
            density = density,
            spec = spec
        )
        val spherePalette = RefinedGearPalettes[spec.sphericalPaletteIdx % RefinedGearPalettes.size]
        val normalPalette = RefinedGearPalettes[spec.normalPaletteIdx % RefinedGearPalettes.size]

        drawMachinedNormalGear(
            center = Offset(layout.normalCx, layout.normalCy),
            radius = layout.normalRadius,
            teethCount = spec.normalTeeth,
            angleDeg = spec.normalAngleDeg,
            palette = normalPalette,
            isSelected = false,
            isLifted = false,
            pawlKick = 0f,
            density = density
        )

        draw3DSphericalGear(
            center = Offset(layout.sphereCx, layout.sphereCy),
            radius = layout.sphereRadius,
            teethCount = spec.sphericalTeeth,
            rotMatrix = spec.rotMatrix,
            rpm = 0,
            velYaw = 0f,
            velPitch = 0f,
            palette = spherePalette,
            isSelected = false,
            isLifted = false,
            density = density,
            scratch = scratch
        )
    }
}

internal fun DrawScope.drawSoftCanvasGrid() {
    val step = 44.dp.toPx()
    val dotColor = Color(0xFF8C94AC).copy(alpha = 0.16f)
    var x = step * 0.5f
    while (x < size.width) {
        var y = step * 0.5f
        while (y < size.height) {
            drawCircle(color = dotColor, radius = 1.4.dp.toPx(), center = Offset(x, y))
            y += step
        }
        x += step
    }
}

/**
 * Zero-GC 3D omnidirectional spherical gear renderer:
 * 1. Precomputed unit sphere normal/tangent templates (zero per-frame trig).
 * 2. Quantized 4-shade-bucket batched Paths (cuts ~1,500 drawPath calls down to 8 calls).
 * 3. Adaptive high-RPM LOD + crisp brushed-metal speed streaks instead of expensive RenderEffect blur.
 */
internal fun DrawScope.draw3DSphericalGear(
    center: Offset,
    radius: Float,
    teethCount: Int,
    rotMatrix: FloatArray,
    rpm: Int,
    velYaw: Float,
    velPitch: Float,
    palette: GearPalette,
    isSelected: Boolean,
    isLifted: Boolean,
    density: Float,
    scratch: SphereRenderScratch
) {
    if (isSelected) {
        drawCircle(
            color = palette.accentColor.copy(alpha = if (isLifted) 0.82f else 0.55f),
            radius = radius * 1.16f,
            center = center,
            style = Stroke(
                width = (if (isLifted) 2.4 else 1.8).dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f * density, 7f * density))
            )
        )
    }

    // Contact / Lifted drop shadow
    drawCircle(
        color = Color(if (isLifted) 0x420D101B else 0x280D101B),
        radius = radius * (if (isLifted) 1.0f else 0.96f),
        center = Offset(center.x, center.y + (if (isLifted) 13 else 7).dp.toPx())
    )

    val coreRadius = radius * 0.84f
    // Metallic 3D core sphere
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(palette.bodyLight, palette.bodyMid, palette.bodyDark),
            center = Offset(center.x - coreRadius * 0.32f, center.y - coreRadius * 0.34f),
            radius = coreRadius * 1.55f
        ),
        radius = coreRadius,
        center = center
    )

    val mesh = SphereMeshCache.get(teethCount)
    for (b in 0 until 4) {
        scratch.sidePaths[b].reset()
        scratch.topPaths[b].reset()
    }

    val lightX = -0.48f
    val lightY = -0.58f
    val lightZ = 0.66f
    val toothHeight = radius * 0.16f
    // Adaptive LOD: thin out alternating teeth only at very high spin speeds
    val stride = if (rpm > 210) 2 else 1

    val m0 = rotMatrix[0]; val m1 = rotMatrix[1]; val m2 = rotMatrix[2]
    val m3 = rotMatrix[3]; val m4 = rotMatrix[4]; val m5 = rotMatrix[5]
    val m6 = rotMatrix[6]; val m7 = rotMatrix[7]; val m8 = rotMatrix[8]

    val bxX = scratch.bxX; val bxY = scratch.bxY
    val txX = scratch.txX; val txY = scratch.txY

    var idx = 0
    while (idx < mesh.size) {
        val t = mesh[idx]
        idx += stride

        val rx = m0 * t.nx + m1 * t.ny + m2 * t.nz
        val ry = m3 * t.nx + m4 * t.ny + m5 * t.nz
        val rz = m6 * t.nx + m7 * t.ny + m8 * t.nz

        if (rz < -0.15f) continue // Back-face culling

        val rtx = m0 * t.tx + m1 * t.ty + m2 * t.tz
        val rty = m3 * t.tx + m4 * t.ty + m5 * t.tz
        val rbx = m0 * t.bx + m1 * t.by + m2 * t.bz
        val rby = m3 * t.bx + m4 * t.by + m5 * t.bz

        val baseHalf = coreRadius * t.baseScale
        val tipHalf = baseHalf * 0.45f

        val baseCx = center.x + rx * coreRadius
        val baseCy = center.y + ry * coreRadius
        val tipCx = center.x + rx * (coreRadius + toothHeight)
        val tipCy = center.y + ry * (coreRadius + toothHeight)

        val dtxB = rtx * baseHalf; val dtyB = rty * baseHalf
        val dbxB = rbx * baseHalf; val dbyB = rby * baseHalf
        bxX[0] = baseCx - dtxB - dbxB; bxY[0] = baseCy - dtyB - dbyB
        bxX[1] = baseCx + dtxB - dbxB; bxY[1] = baseCy + dtyB - dbyB
        bxX[2] = baseCx + dtxB + dbxB; bxY[2] = baseCy + dtyB + dbyB
        bxX[3] = baseCx - dtxB + dbxB; bxY[3] = baseCy - dtyB + dbyB

        val dtxT = rtx * tipHalf; val dtyT = rty * tipHalf
        val dbxT = rbx * tipHalf; val dbyT = rby * tipHalf
        txX[0] = tipCx - dtxT - dbxT; txY[0] = tipCy - dtyT - dbyT
        txX[1] = tipCx + dtxT - dbxT; txY[1] = tipCy + dtyT - dbyT
        txX[2] = tipCx + dtxT + dbxT; txY[2] = tipCy + dtyT + dbyT
        txX[3] = tipCx - dtxT + dbxT; txY[3] = tipCy - dtyT + dbyT

        val lambert = (rx * lightX + ry * lightY + rz * lightZ).coerceIn(0f, 1f)
        val bucket = (lambert * 3.99f).toInt().coerceIn(0, 3)
        val darkBucket = (bucket - 1).coerceAtLeast(0)

        for (edge in 0 until 4) {
            val next = (edge + 1) and 3
            val targetPath = if (edge == 0 || edge == 3) scratch.sidePaths[bucket] else scratch.sidePaths[darkBucket]
            targetPath.moveTo(bxX[edge], bxY[edge])
            targetPath.lineTo(bxX[next], bxY[next])
            targetPath.lineTo(txX[next], txY[next])
            targetPath.lineTo(txX[edge], txY[edge])
            targetPath.close()
        }

        val topPath = scratch.topPaths[bucket]
        topPath.moveTo(txX[0], txY[0])
        topPath.lineTo(txX[1], txY[1])
        topPath.lineTo(txX[2], txY[2])
        topPath.lineTo(txX[3], txY[3])
        topPath.close()
    }

    // Issue only 8 batched Path draw calls total (bucket 0 -> 3 preserves silhouette-to-front depth)
    for (b in 0 until 4) {
        val frac = b / 3f
        val sideColor = lerp(palette.bodyDark, palette.bodyMid, frac)
        val topColor = lerp(palette.bodyMid, palette.bodyLight, (frac * 1.15f).coerceIn(0f, 1f))
        drawPath(path = scratch.sidePaths[b], color = sideColor)
        drawPath(path = scratch.topPaths[b], color = topColor)
    }

    // Subtle crisp bevel glint on top crowns at low/medium spin speeds
    if (rpm <= 120) {
        drawPath(
            path = scratch.topPaths[3],
            color = Color.White.copy(alpha = 0.24f),
            style = Stroke(width = 0.7.dp.toPx())
        )
    }

    // Lightweight metallic rotational speed streaks at high spin speeds
    if (rpm > 85) {
        val streakAlpha = ((rpm - 85f) / 170f).coerceIn(0f, 0.34f)
        val motionAngle = Math.toDegrees(kotlin.math.atan2((-velPitch).toDouble(), velYaw.toDouble())).toFloat()
        for (ring in 0 until 2) {
            val arcR = coreRadius * (0.72f + ring * 0.22f)
            drawArc(
                color = palette.bodyLight.copy(alpha = streakAlpha * (1f - ring * 0.25f)),
                startAngle = motionAngle - 38f + ring * 170f,
                sweepAngle = 76f,
                useCenter = false,
                topLeft = Offset(center.x - arcR, center.y - arcR),
                size = Size(arcR * 2f, arcR * 2f),
                style = Stroke(width = (1.6f - ring * 0.3f).dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }

    // Subtle metallic rim specular arc
    drawCircle(
        color = Color.White.copy(alpha = 0.16f),
        radius = coreRadius,
        center = center,
        style = Stroke(width = 1.2.dp.toPx())
    )
}

/**
 * Machined brushed-metal / ceramic normal gear with chamfered rims and ball bearing hub.
 */
internal fun DrawScope.drawMachinedNormalGear(
    center: Offset,
    radius: Float,
    teethCount: Int,
    angleDeg: Float,
    palette: GearPalette,
    isSelected: Boolean,
    isLifted: Boolean,
    pawlKick: Float,
    density: Float
) {
    if (isSelected) {
        drawCircle(
            color = palette.accentColor.copy(alpha = if (isLifted) 0.82f else 0.55f),
            radius = radius * 1.16f,
            center = center,
            style = Stroke(
                width = (if (isLifted) 2.4 else 1.8).dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f * density, 7f * density))
            )
        )
    }

    drawCircle(
        color = Color(if (isLifted) 0x420D101B else 0x280D101B),
        radius = radius * (if (isLifted) 0.98f else 0.94f),
        center = Offset(center.x, center.y + (if (isLifted) 12 else 6).dp.toPx())
    )

    rotate(degrees = angleDeg, pivot = center) {
        val gearPath = buildRoundedGearPath(
            center = center,
            outerRadius = radius,
            innerRadius = radius * 0.80f,
            teeth = teethCount
        )
        drawPath(
            path = gearPath,
            brush = Brush.linearGradient(
                colors = listOf(palette.bodyLight, palette.bodyMid, palette.bodyDark),
                start = Offset(center.x - radius, center.y - radius),
                end = Offset(center.x + radius, center.y + radius)
            )
        )
        drawPath(
            path = gearPath,
            color = Color.White.copy(alpha = 0.38f),
            style = Stroke(width = 1.2.dp.toPx())
        )

        // Machined chamfered recess
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.bodyDark.copy(alpha = 0.65f), palette.bodyMid.copy(alpha = 0.35f)),
                center = center,
                radius = radius * 0.62f
            ),
            radius = radius * 0.60f,
            center = center
        )
        drawCircle(
            color = palette.hubColor.copy(alpha = 0.92f),
            radius = radius * 0.54f,
            center = center
        )

        // 5 precision weight-reduction holes
        val holeOrbit = radius * 0.38f
        for (k in 0 until 5) {
            val a = k * (2.0 * PI / 5.0)
            val hx = center.x + (cos(a) * holeOrbit).toFloat()
            val hy = center.y + (sin(a) * holeOrbit).toFloat()
            drawCircle(
                color = palette.bodyDark.copy(alpha = 0.45f),
                radius = radius * 0.095f,
                center = Offset(hx, hy)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.45f),
                radius = radius * 0.095f,
                center = Offset(hx, hy),
                style = Stroke(width = 0.9.dp.toPx())
            )
        }

        // Precision center bearing cap
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White, palette.bodyLight, palette.bodyMid),
                center = Offset(center.x - radius * 0.06f, center.y - radius * 0.06f),
                radius = radius * 0.25f
            ),
            radius = radius * 0.20f,
            center = center
        )
        drawCircle(
            color = palette.accentColor.copy(alpha = 0.55f),
            radius = radius * 0.20f,
            center = center,
            style = Stroke(width = 1.4.dp.toPx())
        )
    }

    // Escapement pawl striker
    val pawlPivot = Offset(center.x, center.y - radius * 1.07f)
    rotate(degrees = pawlKick * 18f, pivot = pawlPivot) {
        drawLine(
            color = palette.accentColor,
            start = pawlPivot,
            end = Offset(center.x, center.y - radius * 0.87f),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawCircle(color = palette.hubColor, radius = 3.8.dp.toPx(), center = pawlPivot)
        drawCircle(
            color = palette.accentColor,
            radius = 3.8.dp.toPx(),
            center = pawlPivot,
            style = Stroke(width = 1.6.dp.toPx())
        )
    }
}

private fun buildRoundedGearPath(
    center: Offset,
    outerRadius: Float,
    innerRadius: Float,
    teeth: Int
): Path {
    val path = Path()
    val step = (2.0 * PI) / teeth
    for (i in 0 until teeth) {
        val baseAngle = i * step
        val a0 = baseAngle
        val a1 = baseAngle + step * 0.18
        val a2 = baseAngle + step * 0.30
        val a3 = baseAngle + step * 0.56
        val a4 = baseAngle + step * 0.68

        val p0 = Offset(center.x + (cos(a0) * innerRadius).toFloat(), center.y + (sin(a0) * innerRadius).toFloat())
        val p1 = Offset(center.x + (cos(a1) * innerRadius).toFloat(), center.y + (sin(a1) * innerRadius).toFloat())
        val p2 = Offset(center.x + (cos(a2) * outerRadius).toFloat(), center.y + (sin(a2) * outerRadius).toFloat())
        val p3 = Offset(center.x + (cos(a3) * outerRadius).toFloat(), center.y + (sin(a3) * outerRadius).toFloat())
        val p4 = Offset(center.x + (cos(a4) * innerRadius).toFloat(), center.y + (sin(a4) * innerRadius).toFloat())

        if (i == 0) path.moveTo(p0.x, p0.y) else path.lineTo(p0.x, p0.y)
        path.lineTo(p1.x, p1.y)
        path.lineTo(p2.x, p2.y)
        path.lineTo(p3.x, p3.y)
        path.lineTo(p4.x, p4.y)
    }
    path.close()
    return path
}
