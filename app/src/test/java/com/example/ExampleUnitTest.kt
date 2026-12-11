package com.example

import com.example.audio.AsmrTriggerSound
import com.example.audio.StereoMode
import com.example.audio.ThemeMode
import com.example.ui.scenes.gears.GearChannelMode
import com.example.ui.scenes.gears.GearPhysics
import com.example.ui.scenes.gears.GearRipple
import com.example.ui.scenes.gears.GearSoundMode
import com.example.ui.scenes.gears.GearSoundSlot
import com.example.ui.scenes.gears.GearState
import com.example.ui.scenes.gears.GearType
import com.example.ui.scenes.gears.defaultGearPresets
import com.example.ui.scenes.gears.defaultInitialGears
import com.example.ui.scenes.gears.toSnapshot
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class ExampleUnitTest {
    @Test
    fun spherical_gear_triggers_four_directional_sound_slots() {
        val sphere = GearState(
            id = 1,
            normX = 0.5f,
            normY = 0.5f,
            gearType = GearType.SPHERICAL,
            radiusDp = 70f,
            teethCount = 12,
            inertia = 1.0f,
            posHorizSound = AsmrTriggerSound.WOODEN_FISH,
            negHorizSound = AsmrTriggerSound.BAMBOO_PICK,
            posVertSound = AsmrTriggerSound.MECH_SWITCH,
            negVertSound = AsmrTriggerSound.METAL_RATCHET
        )
        val ripples = mutableListOf<GearRipple>()
        val triggeredSlots = mutableSetOf<GearSoundSlot>()

        GearPhysics.applySwipeImpulse(
            gears = listOf(sphere),
            pointerX = 500f,
            pointerY = 500f,
            dx = 85f,
            dy = -65f,
            canvasWidthPx = 1000f,
            canvasHeightPx = 1000f,
            density = 2f,
            dtSec = 0.016f
        )
        repeat(20) {
            GearPhysics.stepGears(listOf(sphere), ripples, 1000f, 1000f, 2f, 0.016f) { _, slot, _, _ ->
                triggeredSlots.add(slot)
            }
        }
        assertTrue("Expected POS_H tick on +X swipe", GearSoundSlot.POS_H in triggeredSlots)
        assertTrue("Expected POS_V tick on -Y swipe", GearSoundSlot.POS_V in triggeredSlots)

        sphere.velYawDeg = 0f
        sphere.velPitchDeg = 0f
        triggeredSlots.clear()
        GearPhysics.applySwipeImpulse(
            gears = listOf(sphere),
            pointerX = 500f,
            pointerY = 500f,
            dx = -85f,
            dy = 65f,
            canvasWidthPx = 1000f,
            canvasHeightPx = 1000f,
            density = 2f,
            dtSec = 0.016f
        )
        repeat(20) {
            GearPhysics.stepGears(listOf(sphere), ripples, 1000f, 1000f, 2f, 0.016f) { _, slot, _, _ ->
                triggeredSlots.add(slot)
            }
        }
        assertTrue("Expected NEG_H tick on -X swipe", GearSoundSlot.NEG_H in triggeredSlots)
        assertTrue("Expected NEG_V tick on +Y swipe", GearSoundSlot.NEG_V in triggeredSlots)
    }

    @Test
    fun normal_gear_triggers_forward_and_reverse_sound_slots() {
        val gear = GearState(
            id = 2,
            normX = 0.5f,
            normY = 0.5f,
            gearType = GearType.NORMAL,
            radiusDp = 64f,
            teethCount = 12,
            inertia = 1.0f
        )
        val ripples = mutableListOf<GearRipple>()
        val forwardSlots = mutableSetOf<GearSoundSlot>()
        gear.angularVelocity = 650f
        repeat(10) {
            GearPhysics.stepGears(listOf(gear), ripples, 1000f, 1000f, 2f, 0.016f) { _, slot, _, _ ->
                forwardSlots.add(slot)
            }
        }
        assertEquals(setOf(GearSoundSlot.POS_H), forwardSlots)

        val reverseSlots = mutableSetOf<GearSoundSlot>()
        gear.angularVelocity = -650f
        repeat(10) {
            GearPhysics.stepGears(listOf(gear), ripples, 1000f, 1000f, 2f, 0.016f) { _, slot, _, _ ->
                reverseSlots.add(slot)
            }
        }
        assertEquals(setOf(GearSoundSlot.NEG_H), reverseSlots)
    }

    @Test
    fun gears_do_not_mesh_and_cannot_stack_or_overlap() {
        val gearA = GearState(id = 1, normX = 0.40f, normY = 0.50f, radiusDp = 60f, teethCount = 12, inertia = 1.0f)
        val gearB = GearState(id = 2, normX = 0.72f, normY = 0.50f, radiusDp = 60f, teethCount = 24, inertia = 1.0f)

        val snap = GearPhysics.computeNonOverlapPosition(
            dragged = gearB,
            allGears = listOf(gearA, gearB),
            prevNormX = gearB.normX,
            prevNormY = gearB.normY,
            rawNormX = gearA.normX,
            rawNormY = gearA.normY,
            canvasWidthPx = 1000f,
            canvasHeightPx = 1000f,
            density = 2f
        )
        gearB.normX = snap.normX
        gearB.normY = snap.normY

        val distPx = hypot((gearB.normX - gearA.normX) * 1000f, (gearB.normY - gearA.normY) * 1000f)
        val minAllowedPx = (gearA.radiusDp + gearB.radiusDp) * 2f
        assertTrue("Dragged gear must never overlap another gear (dist=$distPx, min=$minAllowedPx)", distPx >= minAllowedPx)

        gearA.angularVelocity = 800f
        gearB.angularVelocity = 0f
        val ripples = mutableListOf<GearRipple>()
        GearPhysics.stepGears(listOf(gearA, gearB), ripples, 1000f, 1000f, 2f, 0.016f) { _, _, _, _ -> }
        assertEquals("Meshing disabled: gearB should remain stationary", 0f, gearB.angularVelocity, 0.001f)
    }

    @Test
    fun direct_drive_rotates_immediately_and_imparts_release_velocity() {
        val gear = GearState(
            id = 10,
            normX = 0.5f,
            normY = 0.5f,
            gearType = GearType.NORMAL,
            radiusDp = 70f,
            teethCount = 12,
            inertia = 1.0f
        )
        gear.angularVelocity = 500f
        GearPhysics.engageFingerBrake(gear)
        assertTrue("Finger contact should damp residual spin", abs(gear.angularVelocity) < 200f)

        gear.activeDirectPointers = 1
        val step = GearPhysics.applyDirectMotion(
            gear = gear,
            isDirectContact = true,
            pointerX = 500f,
            pointerY = 380f,
            dx = 45f,
            dy = 0f,
            canvasWidthPx = 1000f,
            canvasHeightPx = 1000f,
            density = 2f,
            dtSec = 0.016f
        )
        assertTrue("Direct motion should rotate normal gear immediately", abs(step.dAngleDeg) > 10f)
        assertEquals(step.dAngleDeg, gear.angleDeg, 0.01f)

        gear.activeDirectPointers = 0
        GearPhysics.releaseDirectVelocity(gear, releaseAngVelDeg = 850f, releaseYawDeg = 0f, releasePitchDeg = 0f)
        assertTrue("Release velocity should impart free-spin inertia", abs(gear.angularVelocity) > 600f)
    }

    @Test
    fun resize_overlap_resolution_pushes_neighbor_clear_of_gear() {
        val a = GearState(id = 1, normX = 0.40f, normY = 0.50f, radiusDp = 80f)
        val b = GearState(id = 2, normX = 0.52f, normY = 0.50f, radiusDp = 60f)
        GearPhysics.resolveOverlapsFor(
            anchor = a,
            gears = listOf(a, b),
            canvasWidthPx = 1000f,
            canvasHeightPx = 1000f,
            density = 2f
        )
        val distPx = hypot((b.normX - a.normX) * 1000f, (b.normY - a.normY) * 1000f)
        val minClearance = (a.radiusDp + b.radiusDp) * 2f
        assertTrue("Resized gear should push neighbor outside collision radius", distPx >= minClearance)
    }

    @Test
    fun substep_emits_multiple_ticks_with_staggered_delays_at_high_speed() {
        val fastGear = GearState(
            id = 20,
            normX = 0.5f,
            normY = 0.5f,
            gearType = GearType.NORMAL,
            radiusDp = 64f,
            teethCount = 24,
            inertia = 1.0f
        )
        fastGear.angularVelocity = 2200f
        val ripples = mutableListOf<GearRipple>()
        val delays = mutableListOf<Float>()

        GearPhysics.stepGears(
            gears = listOf(fastGear),
            ripples = ripples,
            canvasWidthPx = 1000f,
            canvasHeightPx = 1000f,
            density = 2f,
            dtSec = 0.016f
        ) { _, _, _, delayMs ->
            delays.add(delayMs)
        }

        assertTrue("High-speed 24-tooth gear should emit >= 2 sub-ticks in 16ms frame", delays.size >= 2)
        assertEquals(0f, delays.first(), 0.01f)
        assertTrue("Second sub-tick should be staggered after 0ms", delays[1] > 1f)
    }

    @Test
    fun inertia_defaults_to_50_percent_and_scales_duration_linearly() {
        val defaults = defaultInitialGears()
        assertTrue("All initial gears should default to 50% inertia", defaults.all { abs(it.inertia - 0.50f) < 0.001f })

        val g100 = GearState(id = 31, normX = 0.5f, normY = 0.5f, inertia = 1.0f).apply { angularVelocity = 1000f }
        val g50 = GearState(id = 32, normX = 0.5f, normY = 0.5f, inertia = 0.50f).apply { angularVelocity = 1000f }
        val g0 = GearState(id = 33, normX = 0.5f, normY = 0.5f, inertia = 0.0f).apply { angularVelocity = 1000f }

        val ripples = mutableListOf<GearRipple>()
        val dt = 1f / 60f
        repeat(60) {
            GearPhysics.stepGears(listOf(g100, g50, g0), ripples, 1000f, 1000f, 2f, dt) { _, _, _, _ -> }
        }
        assertEquals(777f, g100.angularVelocity, 15f)
        assertEquals(609f, g50.angularVelocity, 15f)
        assertEquals(0f, g0.angularVelocity, 0.01f)
    }

    @Test
    fun four_tier_sound_and_channel_modes_default_and_pan_correctly() {
        val defaults = defaultInitialGears()
        assertTrue(
            "All initial gears should default to midpoint sensitivityRange 2.1f",
            defaults.all { abs(it.sensitivityRange - 2.1f) < 0.001f }
        )
        assertTrue(
            "All initial gears should default to SINGLE sound mode",
            defaults.all { it.soundMode == GearSoundMode.SINGLE }
        )
        assertTrue(
            "All initial gears should default to POSITIONAL channel mode",
            defaults.all { it.channelMode == GearChannelMode.POSITIONAL }
        )

        val gear = GearState(id = 40, normX = 0.5f, normY = 0.5f)
        assertEquals(GearSoundMode.SINGLE, gear.soundMode)
        assertEquals(GearChannelMode.POSITIONAL, gear.channelMode)
        assertEquals(0f, gear.panForSlot(GearSoundSlot.POS_H), 0.001f)
        gear.normX = 0.25f
        assertTrue(gear.panForSlot(GearSoundSlot.POS_H) < -0.45f)
        gear.normX = 0.85f
        assertTrue(gear.panForSlot(GearSoundSlot.POS_H) > 0.65f)

        gear.channelMode = GearChannelMode.MONO_CENTER
        assertEquals(0f, gear.panForSlot(GearSoundSlot.POS_H), 0.001f)
        assertEquals(0f, gear.panForSlot(GearSoundSlot.NEG_H), 0.001f)

        gear.channelMode = GearChannelMode.DIRECTIONAL_LR
        assertEquals(1f, gear.panForSlot(GearSoundSlot.POS_H), 0.001f)
        assertEquals(1f, gear.panForSlot(GearSoundSlot.POS_V), 0.001f)
        assertEquals(-1f, gear.panForSlot(GearSoundSlot.NEG_H), 0.001f)
        assertEquals(-1f, gear.panForSlot(GearSoundSlot.NEG_V), 0.001f)

        gear.channelMode = GearChannelMode.SWIPE_RANDOM_LR
        gear.rollSwipePan()
        assertEquals(gear.currentSwipePan, gear.panForSlot(GearSoundSlot.POS_H), 0.001f)
        assertEquals(gear.currentSwipePan, gear.panForSlot(GearSoundSlot.NEG_H), 0.001f)

        val prevSound = gear.currentSwipeSound
        gear.soundMode = GearSoundMode.SWIPE_RANDOM
        gear.rollSwipeSound()
        assertNotEquals("rollSwipeSound should pick a distinct next sound", prevSound, gear.currentSwipeSound)

        val snap = gear.toSnapshot()
        assertTrue(snap.conciseSummary().contains("划动随机"))

        val cloned = gear.copyWithId(99)
        assertEquals(99, cloned.id)
        assertEquals(gear.soundMode, cloned.soundMode)
        assertEquals(gear.channelMode, cloned.channelMode)
    }

    @Test
    fun curated_themes_and_presets_validate_cleanly() {
        assertEquals(5, ThemeMode.entries.size)
        assertEquals(ThemeMode.WARM_CREAM, ThemeMode.fromId("light"))
        assertEquals(ThemeMode.NIGHT_BLACK, ThemeMode.fromId("dark"))
        assertEquals(ThemeMode.WARM_CREAM, ThemeMode.fromId("system"))
        assertEquals(ThemeMode.MIST_SAGE, ThemeMode.fromId("mist_sage"))
        assertEquals(ThemeMode.FROST_BLUE, ThemeMode.fromId("frost_blue"))
        assertEquals(ThemeMode.TWILIGHT_SLATE, ThemeMode.fromId("twilight_slate"))

        val presets = defaultGearPresets()
        assertEquals(4, presets.size)
        assertTrue(presets.all { it.gears.isNotEmpty() && it.name.isNotBlank() })

        assertEquals(4, StereoMode.entries.size)
        assertEquals(StereoMode.AUTO, StereoMode.fromId("unknown_id"))
        assertEquals(StereoMode.WIDE, StereoMode.fromId("wide"))
    }

    @Test
    fun persistence_defaults_timbre_lookup_and_sleep_countdown_work() {
        assertEquals(com.example.audio.ParticleTimbre.HARP, com.example.audio.ParticleTimbre.fromId("unknown"))
        assertEquals(com.example.audio.ParticleTimbre.GUZHENG, com.example.audio.ParticleTimbre.fromId("guzheng"))

        val defaults = com.example.data.SereneSettingsState()
        assertEquals(15, defaults.sleepTimerMinutes)
        assertEquals(25f, defaults.bubbleRadiusDp, 0.01f)
        assertEquals(0.90f, defaults.bubbleVolume, 0.01f)
        assertTrue(defaults.particleRandomTimbre)
        assertTrue(defaults.particleRandomPalette)
        assertTrue(defaults.particleRandomSharpness)
        assertEquals(36, defaults.waterPebbleCount)
        assertEquals(2.2f, defaults.waterSensitivity, 0.01f)
        assertFalse(defaults.seenHintGears)
        assertFalse(defaults.seenHintBubbles)
        assertFalse(defaults.seenHintParticles)
        assertFalse(defaults.seenHintWater)

        assertEquals("15:00", com.example.ui.formatSleepCountdown(900))
        assertEquals("00:05", com.example.ui.formatSleepCountdown(5))
        assertEquals("00:00", com.example.ui.formatSleepCountdown(-3))
    }

    @Test
    fun poster_statement_formats_today_and_total_for_gears_and_bubbles() {
        assertEquals(
            "您今日已拨响解压应用-齿轮拨片42次",
            com.example.ui.components.formatPosterStatement(
                scope = com.example.ui.components.PosterScope.TODAY,
                gameName = "齿轮拨片",
                actionVerb = "拨响",
                count = 42L
            )
        )
        assertEquals(
            "您总计已拨响解压应用-齿轮拨片1080次",
            com.example.ui.components.formatPosterStatement(
                scope = com.example.ui.components.PosterScope.TOTAL,
                gameName = "齿轮拨片",
                actionVerb = "拨响",
                count = 1080L
            )
        )
        assertEquals(
            "您今日已按破解压应用-气泡膜25次",
            com.example.ui.components.formatPosterStatement(
                scope = com.example.ui.components.PosterScope.TODAY,
                gameName = "气泡膜",
                actionVerb = "按破",
                count = 25L
            )
        )
    }

    @Test
    fun gear_poster_layout_never_clips_bounds_or_overlaps() {
        val sizes = listOf(600f to 536f, 900f to 800f, 400f to 360f)
        for ((w, h) in sizes) {
            for (seed in 1L..50L) {
                val spec = com.example.ui.scenes.gears.createRandomGearPosterSpec(seed * 997L)
                val layout = com.example.ui.scenes.gears.computeGearPosterLayout(w, h, 2f, spec)
                assertTrue(layout.sphereRadius > 0f && layout.normalRadius > 0f)
                assertTrue(layout.sphereCx - layout.sphereRadius * 1.14f >= 0f)
                assertTrue(layout.sphereCx + layout.sphereRadius * 1.14f <= w)
                assertTrue(layout.sphereCy - layout.sphereRadius * 1.14f >= 0f)
                assertTrue(layout.sphereCy + layout.sphereRadius * 1.14f <= h)

                assertTrue(layout.normalCx - layout.normalRadius * 1.18f >= 0f)
                assertTrue(layout.normalCx + layout.normalRadius * 1.18f <= w)
                assertTrue(layout.normalCy - layout.normalRadius * 1.18f >= 0f)
                assertTrue(layout.normalCy + layout.normalRadius * 1.18f <= h)

                val dist = hypot(layout.sphereCx - layout.normalCx, layout.sphereCy - layout.normalCy)
                assertTrue(
                    "Poster gears must not overlap (dist=$dist, sum=${layout.sphereRadius + layout.normalRadius})",
                    dist >= layout.sphereRadius + layout.normalRadius
                )
            }
        }
    }

    @Test
    fun bubble_wrap_mode_defaults_to_regular_and_maps_falling() {
        val defaults = com.example.data.SereneSettingsState()
        assertEquals("regular", defaults.bubbleModeId)
        assertEquals(1.0f, defaults.bubbleFallingSpeed, 0.001f)
        assertEquals(60_000L, com.example.ui.scenes.bubbles.BUBBLE_FALLING_IDLE_TIMEOUT_MS)
        assertEquals(
            com.example.ui.scenes.bubbles.BubbleWrapMode.REGULAR,
            com.example.ui.scenes.bubbles.BubbleWrapMode.fromId("regular")
        )
        assertEquals(
            com.example.ui.scenes.bubbles.BubbleWrapMode.FALLING,
            com.example.ui.scenes.bubbles.BubbleWrapMode.fromId("falling")
        )

        val metrics = com.example.ui.scenes.bubbles.computeFallingGridMetrics(
            widthPx = 1080f,
            heightPx = 2400f,
            radiusPx = 75f,
            density = 3f
        )
        assertEquals("Total rows must be even to preserve honeycomb stagger parity on wrap", 0, metrics.totalRows % 2)
        assertTrue("Top row must start above viewport", metrics.startY < 0f)
        val lastRowY = metrics.startY + (metrics.totalRows - 1) * metrics.rowHeight
        assertTrue("Grid must cover down to bottom viewport", lastRowY > 2400f)
        assertTrue("Recycle threshold must be past bottom edge", metrics.recycleThresholdY > 2400f)
    }
}
