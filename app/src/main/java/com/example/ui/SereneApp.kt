package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.scenes.about.AboutScreen
import com.example.ui.scenes.bubbles.BubbleWrapScene
import com.example.ui.scenes.gears.GearSoundPickerScreen
import com.example.ui.scenes.gears.GearsScene
import com.example.ui.scenes.home.HomeScreen
import com.example.ui.scenes.particles.FluidParticleScene
import com.example.ui.scenes.settings.SettingsScreen
import com.example.ui.scenes.water.WaterBottleScene
import com.example.ui.theme.SereneSpaceTheme

const val ROUTE_HOME = "home"
const val ROUTE_GEARS = "gears"
const val ROUTE_BUBBLES = "bubbles"
const val ROUTE_PARTICLES = "particles"
const val ROUTE_WATER = "water"
const val ROUTE_ABOUT = "about"
const val ROUTE_SETTINGS = "settings"
const val ROUTE_SOUND_PICKER = "sound_picker"

@Composable
fun SereneApp(
    viewModel: SereneViewModel = viewModel()
) {
    val navController = rememberNavController()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val prefsLoaded by viewModel.prefsLoaded.collectAsStateWithLifecycle()
    val sleepTimerState by viewModel.sleepTimerState.collectAsStateWithLifecycle()
    val gearSession by viewModel.gearSessionCount.collectAsStateWithLifecycle()
    val gearToday by viewModel.gearTodayCount.collectAsStateWithLifecycle()
    val gearTotal by viewModel.gearTotalCount.collectAsStateWithLifecycle()
    val bubbleSession by viewModel.bubbleSessionCount.collectAsStateWithLifecycle()
    val bubbleToday by viewModel.bubbleTodayCount.collectAsStateWithLifecycle()
    val bubbleTotal by viewModel.bubbleTotalCount.collectAsStateWithLifecycle()
    val activeGearSnapshot by viewModel.activeGearSnapshot.collectAsStateWithLifecycle()
    val isHeadphonesConnected by viewModel.isHeadphonesConnected.collectAsStateWithLifecycle()

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_HOME

    // Strict foreground lifecycle observer: stops all audio & vibration when leaving foreground
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onAppForegrounded()
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> viewModel.onAppBackgrounded()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    fun navigateFromHome(route: String) {
        if (route == currentRoute) return
        viewModel.audioEngine.clearContinuousAudio()
        navController.navigate(route) {
            popUpTo(ROUTE_HOME) {
                inclusive = false
            }
            launchSingleTop = true
        }
    }

    SereneSpaceTheme(themeMode = settings.themeMode) {
        Box(modifier = Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = ROUTE_HOME,
                modifier = Modifier.fillMaxSize()
            ) {
                composable(ROUTE_HOME) {
                    HomeScreen(
                        themeMode = settings.themeMode,
                        hapticEngine = viewModel.hapticEngine,
                        onNavigate = { route -> navigateFromHome(route) }
                    )
                }
                composable(ROUTE_GEARS) {
                    GearsScene(
                        themeMode = settings.themeMode,
                        gears = viewModel.gears,
                        selectedGearId = viewModel.selectedGearId,
                        onSelectGear = { viewModel.selectedGearId = it },
                        allocateGearId = viewModel::allocateNextGearId,
                        onPersistGears = viewModel::persistGears,
                        presets = viewModel.gearPresets,
                        onApplyPreset = viewModel::applyGearPreset,
                        onSavePreset = viewModel::saveCurrentGearsAsPreset,
                        onDeletePreset = viewModel::deleteGearPreset,
                        onClearCanvas = viewModel::clearAllGears,
                        onClearCounts = viewModel::clearGearCounts,
                        audioEngine = viewModel.audioEngine,
                        hapticEngine = viewModel.hapticEngine,
                        shakeEnabled = settings.gearShakeEnabled,
                        onToggleShake = viewModel::toggleGearShake,
                        sessionTicks = gearSession,
                        todayTicks = gearToday,
                        totalTicks = gearTotal,
                        onGearTickTriggered = { viewModel.recordGearTrigger(1L) },
                        shouldReopenSettings = (currentRoute == ROUTE_GEARS && viewModel.reopenGearSettingsAfterSoundPicker),
                        onSettingsReopened = { viewModel.reopenGearSettingsAfterSoundPicker = false },
                        onOpenSoundPicker = { gear ->
                            viewModel.setSoundTarget(gear)
                            viewModel.reopenGearSettingsAfterSoundPicker = true
                            navController.navigate(ROUTE_SOUND_PICKER) {
                                launchSingleTop = true
                            }
                        },
                        showOnboardingHint = prefsLoaded && !settings.seenHintGears,
                        onDismissOnboardingHint = { viewModel.markGameHintSeen("gears") }
                    )
                }
                composable(ROUTE_SOUND_PICKER) {
                    val targetGear = viewModel.activeSoundTargetGear
                    val pageIdx = if (targetGear != null) {
                        viewModel.gears.indexOfFirst { it.id == targetGear.id }.let { if (it >= 0) it + 1 else 1 }
                    } else 1
                    GearSoundPickerScreen(
                        themeMode = settings.themeMode,
                        gear = targetGear,
                        gearIndexOnPage = pageIdx,
                        snapshot = activeGearSnapshot,
                        cachedMediaTracks = viewModel.cachedMediaTracks,
                        onCacheMediaTracks = { viewModel.cachedMediaTracks = it },
                        audioEngine = viewModel.audioEngine,
                        hapticEngine = viewModel.hapticEngine,
                        onSnapshotChanged = { viewModel.refreshGearSnapshot(it) },
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(ROUTE_BUBBLES) {
                    BubbleWrapScene(
                        themeMode = settings.themeMode,
                        audioEngine = viewModel.audioEngine,
                        hapticEngine = viewModel.hapticEngine,
                        sessionPops = bubbleSession,
                        todayPops = bubbleToday,
                        totalPops = bubbleTotal,
                        bubbleSoundId = settings.bubbleSoundId,
                        initialBubbleRadiusDp = settings.bubbleRadiusDp,
                        initialBubbleVolume = settings.bubbleVolume,
                        bubbleModeId = settings.bubbleModeId,
                        initialFallingSpeed = settings.bubbleFallingSpeed,
                        onSelectBubbleSound = viewModel::setBubbleSound,
                        onBubbleRadiusChange = viewModel::setBubbleRadiusDp,
                        onBubbleVolumeChange = viewModel::setBubbleVolume,
                        onSelectBubbleMode = viewModel::setBubbleMode,
                        onFallingSpeedChange = viewModel::setBubbleFallingSpeed,
                        onBubblePopped = { viewModel.recordBubblePop(1L) },
                        onClearCounts = viewModel::clearBubbleCounts,
                        showOnboardingHint = prefsLoaded && !settings.seenHintBubbles,
                        onDismissOnboardingHint = { viewModel.markGameHintSeen("bubbles") }
                    )
                }
                composable(ROUTE_PARTICLES) {
                    FluidParticleScene(
                        themeMode = settings.themeMode,
                        audioEngine = viewModel.audioEngine,
                        hapticEngine = viewModel.hapticEngine,
                        persistedTimbreId = settings.particleTimbreId,
                        persistedPaletteIdx = settings.particlePaletteIdx,
                        persistedSharpness = settings.particleSharpness,
                        persistedRandomTimbre = settings.particleRandomTimbre,
                        persistedRandomPalette = settings.particleRandomPalette,
                        persistedRandomSharpness = settings.particleRandomSharpness,
                        onTimbreChange = viewModel::setParticleTimbreId,
                        onPaletteChange = viewModel::setParticlePaletteIdx,
                        onSharpnessChange = viewModel::setParticleSharpness,
                        onRandomTimbreChange = viewModel::setParticleRandomTimbre,
                        onRandomPaletteChange = viewModel::setParticleRandomPalette,
                        onRandomSharpnessChange = viewModel::setParticleRandomSharpness,
                        showOnboardingHint = prefsLoaded && !settings.seenHintParticles,
                        onDismissOnboardingHint = { viewModel.markGameHintSeen("particles") }
                    )
                }
                composable(ROUTE_WATER) {
                    WaterBottleScene(
                        themeMode = settings.themeMode,
                        audioEngine = viewModel.audioEngine,
                        hapticEngine = viewModel.hapticEngine,
                        stoneSoundId = settings.waterStoneSoundId,
                        wallSoundId = settings.waterWallSoundId,
                        initialPebbleCount = settings.waterPebbleCount,
                        initialSensitivity = settings.waterSensitivity,
                        onSelectStoneSound = viewModel::setWaterStoneSound,
                        onSelectWallSound = viewModel::setWaterWallSound,
                        onPebbleCountChange = viewModel::setWaterPebbleCount,
                        onSensitivityChange = viewModel::setWaterSensitivity,
                        showOnboardingHint = prefsLoaded && !settings.seenHintWater,
                        onDismissOnboardingHint = { viewModel.markGameHintSeen("water") }
                    )
                }
                composable(ROUTE_ABOUT) {
                    AboutScreen(
                        themeMode = settings.themeMode,
                        hapticEngine = viewModel.hapticEngine
                    )
                }
                composable(ROUTE_SETTINGS) {
                    SettingsScreen(
                        settings = settings,
                        sleepTimerState = sleepTimerState,
                        isHeadphonesConnected = isHeadphonesConnected,
                        onSelectTheme = viewModel::setThemeMode,
                        onSelectSoundscape = viewModel::selectSoundscape,
                        onAmbientVolumeChange = viewModel::updateAmbientVolume,
                        onSleepTimerMinutesChange = viewModel::setSleepTimerMinutes,
                        onToggleSleepTimer = viewModel::toggleSleepTimer,
                        onSelectStereoMode = viewModel::setStereoMode,
                        onToggleHaptics = viewModel::toggleHaptics,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }
}
