package com.example.ui.scenes.gears

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.audio.AsmrTriggerSound
import com.example.audio.HapticEngine
import com.example.audio.SereneAudioEngine
import com.example.audio.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.random.Random

data class MediaAudioTrack(
    val uriString: String,
    val title: String,
    val durationMs: Long
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GearSoundPickerScreen(
    themeMode: ThemeMode,
    gear: GearState?,
    gearIndexOnPage: Int = 1,
    snapshot: GearConfigSnapshot?,
    cachedMediaTracks: List<MediaAudioTrack>?,
    onCacheMediaTracks: (List<MediaAudioTrack>) -> Unit,
    audioEngine: SereneAudioEngine,
    hapticEngine: HapticEngine,
    onSnapshotChanged: (GearState) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = themeMode.isDark

    val gearType = snapshot?.gearType ?: gear?.gearType ?: GearType.NORMAL
    val soundMode = snapshot?.soundMode ?: gear?.soundMode ?: GearSoundMode.SINGLE
    val channelMode = snapshot?.channelMode ?: gear?.channelMode ?: GearChannelMode.POSITIONAL
    val availableSlots = remember(gearType) { GearSoundSlot.slotsFor(gearType) }
    var selectedSlot by remember(gear?.id, gearType) {
        mutableStateOf(availableSlots.first())
    }
    if (selectedSlot !in availableSlots || soundMode == GearSoundMode.SINGLE) {
        selectedSlot = GearSoundSlot.POS_H
    }

    var mediaTracks by remember { mutableStateOf(cachedMediaTracks ?: emptyList()) }
    var isLoadingMedia by remember { mutableStateOf(cachedMediaTracks == null) }

    // Defer MediaStore query past navigation transition & reuse ViewModel cache to avoid UI jank
    LaunchedEffect(Unit) {
        if (cachedMediaTracks != null) {
            mediaTracks = cachedMediaTracks
            isLoadingMedia = false
        } else {
            delay(160L)
            val loaded = withContext(Dispatchers.IO) {
                queryShortAudioLibrary(context)
            }
            mediaTracks = loaded
            isLoadingMedia = false
            onCacheMediaTracks(loaded)
        }
    }

    val bgModifier = when {
        themeMode == ThemeMode.NIGHT_BLACK -> Modifier.background(Color.Black)
        isDark -> Modifier.background(MaterialTheme.colorScheme.background)
        else -> Modifier.background(
            Brush.verticalGradient(
                colors = listOf(
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.40f),
                    MaterialTheme.colorScheme.background,
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.34f)
                )
            )
        )
    }

    val activeSlot = if (soundMode == GearSoundMode.SINGLE) GearSoundSlot.POS_H else selectedSlot
    val currentBuiltIn = snapshot?.soundFor(activeSlot)
        ?: gear?.soundFor(activeSlot)
        ?: AsmrTriggerSound.WOODEN_FISH
    val currentCustomUri = snapshot?.customUriFor(activeSlot) ?: gear?.customUriFor(activeSlot)
    val gearNormX = snapshot?.normX ?: gear?.normX ?: 0.5f
    val currentPan = when (channelMode) {
        GearChannelMode.POSITIONAL -> ((gearNormX - 0.5f) * 2f).coerceIn(-0.92f, 0.92f)
        GearChannelMode.MONO_CENTER -> 0f
        GearChannelMode.DIRECTIONAL_LR -> if (activeSlot == GearSoundSlot.NEG_H || activeSlot == GearSoundSlot.NEG_V) -1f else 1f
        GearChannelMode.SWIPE_RANDOM_LR,
        GearChannelMode.ALWAYS_RANDOM_LR -> if (Random.nextBoolean()) 1f else -1f
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .then(bgModifier)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("sound_picker_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.settings_back)
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.gears_sound_entry),
                        style = MaterialTheme.typography.headlineSmall
                    )
                    if (gear != null) {
                        Text(
                            text = "齿轮 #$gearIndexOnPage · ${gearType.displayName}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 1. Channel Mode - Compact 5-step slider
        item(key = "channel_mode_slider") {
            val chModes = GearChannelMode.entries
            val chIdx = chModes.indexOf(channelMode).coerceIn(0, chModes.lastIndex)
            GearTierSliderCard(
                title = stringResource(R.string.gears_channel_mode_title),
                icon = Icons.Rounded.Headphones,
                accentColor = MaterialTheme.colorScheme.secondary,
                tierLabels = chModes.map { it.shortLabel },
                activeTierTitle = channelMode.displayName,
                activeTierDescription = channelMode.description,
                selectedIndex = chIdx,
                sliderTestTag = "channel_mode_slider",
                onSelectIndex = { idx ->
                    val chosenMode = chModes[idx]
                    if (gear != null && gear.channelMode != chosenMode) {
                        gear.channelMode = chosenMode
                        onSnapshotChanged(gear)
                    }
                    val previewPan = when (chosenMode) {
                        GearChannelMode.POSITIONAL -> ((gearNormX - 0.5f) * 2f).coerceIn(-0.92f, 0.92f)
                        GearChannelMode.MONO_CENTER -> 0f
                        GearChannelMode.DIRECTIONAL_LR -> if (activeSlot == GearSoundSlot.NEG_H || activeSlot == GearSoundSlot.NEG_V) -1f else 1f
                        GearChannelMode.SWIPE_RANDOM_LR,
                        GearChannelMode.ALWAYS_RANDOM_LR -> if (Random.nextBoolean()) 1f else -1f
                    }
                    audioEngine.playAsmrPreview(currentBuiltIn, pan = previewPan)
                    hapticEngine.triggerGearTick(0.5f)
                }
            )
        }

        // 2. Gear Mode (ABOVE Sound Mode) - Compact 2-step slider
        item(key = "gear_type_slider") {
            val gTypes = GearType.entries
            val gIdx = gTypes.indexOf(gearType).coerceIn(0, gTypes.lastIndex)
            GearTierSliderCard(
                title = stringResource(R.string.gears_type),
                icon = Icons.Rounded.Tune,
                accentColor = MaterialTheme.colorScheme.tertiary,
                tierLabels = gTypes.map { it.displayName },
                activeTierTitle = gearType.displayName,
                activeTierDescription = gearType.description,
                selectedIndex = gIdx,
                sliderTestTag = "gear_type_slider_sound_picker",
                onSelectIndex = { idx ->
                    val chosenType = gTypes[idx]
                    if (gear != null && gear.gearType != chosenType) {
                        gear.gearType = chosenType
                        onSnapshotChanged(gear)
                    }
                    audioEngine.playAsmrPreview(currentBuiltIn, pan = currentPan)
                    hapticEngine.triggerGearTick(0.55f)
                }
            )
        }

        // 3. Sound Mode (BELOW Gear Mode) - Compact 4-step slider
        item(key = "sound_mode_slider") {
            val sModes = GearSoundMode.entries
            val sIdx = sModes.indexOf(soundMode).coerceIn(0, sModes.lastIndex)
            GearTierSliderCard(
                title = stringResource(R.string.gears_sound_mode_title),
                icon = Icons.Rounded.Shuffle,
                accentColor = MaterialTheme.colorScheme.primary,
                tierLabels = sModes.map { it.displayName },
                activeTierTitle = soundMode.displayName,
                activeTierDescription = soundMode.description,
                selectedIndex = sIdx,
                sliderTestTag = "sound_mode_slider",
                onSelectIndex = { idx ->
                    val chosenMode = sModes[idx]
                    if (gear != null && gear.soundMode != chosenMode) {
                        gear.soundMode = chosenMode
                        onSnapshotChanged(gear)
                    }
                    if (chosenMode == GearSoundMode.SWIPE_RANDOM || chosenMode == GearSoundMode.ALWAYS_RANDOM) {
                        val sample = AsmrTriggerSound.entries[Random.nextInt(AsmrTriggerSound.entries.size)]
                        audioEngine.playAsmrPreview(sample, pan = currentPan)
                    } else {
                        audioEngine.playAsmrPreview(currentBuiltIn, pan = currentPan)
                    }
                    hapticEngine.triggerGearTick(0.55f)
                }
            )
        }

        // Directional Slot Tabs (shown ONLY in MULTI mode)
        if (soundMode == GearSoundMode.MULTI) {
            item(key = "slot_tabs") {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    maxItemsInEachRow = 2
                ) {
                    availableSlots.forEach { slot ->
                        val isSlotSelected = selectedSlot == slot
                        val assignedName = snapshot?.soundDisplayNameFor(slot)
                            ?: gear?.let { it.customNameFor(slot) ?: it.soundFor(slot).displayName }
                            ?: ""
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSlotSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            tonalElevation = if (isSlotSelected) 3.dp else 1.dp,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .border(
                                    width = if (isSlotSelected) 1.8.dp else 0.7.dp,
                                    color = if (isSlotSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                    },
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .testTag("sound_slot_tab_${slot.name}")
                                .clickable {
                                    selectedSlot = slot
                                    val slotPan = snapshot?.panForSlot(slot) ?: gear?.panForSlot(slot) ?: 0f
                                    val customUri = snapshot?.customUriFor(slot) ?: gear?.customUriFor(slot)
                                    if (customUri != null) {
                                        audioEngine.preloadCustomTriggerUri(customUri)
                                        audioEngine.playCustomTriggerPreview(customUri, pan = slotPan)
                                    } else {
                                        val builtIn = snapshot?.soundFor(slot) ?: gear?.soundFor(slot)
                                        if (builtIn != null) audioEngine.playAsmrPreview(builtIn, pan = slotPan)
                                    }
                                    hapticEngine.triggerGearTick(0.45f)
                                }
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Text(
                                    text = slot.labelFor(gearType),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSlotSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                Text(
                                    text = assignedName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        if (soundMode == GearSoundMode.SWIPE_RANDOM || soundMode == GearSoundMode.ALWAYS_RANDOM) {
            item(key = "random_banner") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "当前为「${soundMode.displayName}」模式",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (soundMode == GearSoundMode.SWIPE_RANDOM) {
                                    "每次手指拨动此齿轮时会自动抽取一个新内置音效，切换回单音效或多音效可手动指定。"
                                } else {
                                    "齿轮每一次发声都会随机切换内置音效，切换回单音效或多音效可手动指定。"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            item(key = "sound_edit_label") {
                Text(
                    text = if (soundMode == GearSoundMode.SINGLE) {
                        "统一触发音效"
                    } else {
                        "正在编辑「${selectedSlot.labelFor(gearType)}」触发音效"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Built-in ASMR Trigger Sounds Grid (scaled down neatly, 3 items per row)
            item(key = "builtin_grid") {
                val rows = remember { AsmrTriggerSound.entries.chunked(3) }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    rows.forEach { rowSounds ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            rowSounds.forEach { sound ->
                                val chosen = currentCustomUri == null && currentBuiltIn == sound
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (chosen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                    tonalElevation = 1.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(
                                            width = if (chosen) 1.5.dp else 0.6.dp,
                                            color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                        .clickable {
                                            if (gear != null) {
                                                gear.setBuiltInSound(activeSlot, sound)
                                                onSnapshotChanged(gear)
                                            }
                                            audioEngine.playAsmrPreview(sound, pan = currentPan)
                                            hapticEngine.triggerGearTick(0.75f)
                                        }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = sound.displayName,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = sound.subtitle,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 10.sp,
                                                lineHeight = 13.sp
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            repeat((3 - rowSounds.size).coerceAtLeast(0)) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // Local MediaStore <= 2s header
            item(key = "local_header") {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LibraryMusic,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = "本地短音（2秒内 · 按时长排序）",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (isLoadingMedia) {
                item(key = "local_loading") {
                    Text(
                        text = "正在扫描媒体库短音效...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (mediaTracks.isEmpty()) {
                item(key = "local_empty") {
                    Text(
                        text = "未在音频媒体库中发现 2 秒内的短音效",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(
                    items = mediaTracks,
                    key = { it.uriString }
                ) { track ->
                    val chosen = currentCustomUri == track.uriString
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (chosen) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .border(
                                width = if (chosen) 1.5.dp else 0.5.dp,
                                color = if (chosen) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(16.dp)
                            )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AudioFile,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val durationText = if (track.durationMs < 1000L) {
                                    "${track.durationMs} ms"
                                } else {
                                    String.format("%.2f s", track.durationMs / 1000f)
                                }
                                Text(
                                    text = durationText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            FilledTonalIconButton(
                                onClick = {
                                    audioEngine.preloadCustomTriggerUri(track.uriString)
                                    audioEngine.playCustomTriggerPreview(track.uriString, pan = currentPan)
                                    hapticEngine.triggerGearTick(0.45f)
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "试听"
                                )
                            }

                            if (chosen) {
                                Button(
                                    onClick = {
                                        audioEngine.preloadCustomTriggerUri(track.uriString)
                                        audioEngine.playCustomTriggerPreview(track.uriString, pan = currentPan)
                                    },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(
                                        text = "已选",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        audioEngine.preloadCustomTriggerUri(track.uriString)
                                        audioEngine.playCustomTriggerPreview(track.uriString, pan = currentPan)
                                        if (gear != null) {
                                            gear.setCustomSound(activeSlot, track.uriString, track.title)
                                            onSnapshotChanged(gear)
                                        }
                                        hapticEngine.triggerGearTick(0.65f)
                                    },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(
                                        text = "选中",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
internal fun GearTierSliderCard(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    tierLabels: List<String>,
    activeTierTitle: String,
    activeTierDescription: String,
    selectedIndex: Int,
    sliderTestTag: String,
    onSelectIndex: (Int) -> Unit
) {
    val count = tierLabels.size.coerceAtLeast(1)
    val clampedIndex = selectedIndex.coerceIn(0, count - 1)
    val currentSelected by rememberUpdatedState(clampedIndex)
    val currentOnSelect by rememberUpdatedState(onSelectIndex)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 0.7.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                shape = RoundedCornerShape(18.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = activeTierTitle,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
            }

            // Segmented Pill Bar with animated sliding capsule + tap/drag switching
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .border(
                        width = 0.7.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.30f),
                        shape = RoundedCornerShape(14.dp)
                    )
                    .padding(3.dp)
                    .testTag(sliderTestTag)
                    .pointerInput(count) {
                        detectHorizontalDragGestures { change, _ ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val targetIdx = ((change.position.x / w) * count).toInt().coerceIn(0, count - 1)
                            if (targetIdx != currentSelected) {
                                currentOnSelect(targetIdx)
                            }
                            change.consume()
                        }
                    }
            ) {
                val segmentWidth = maxWidth / count
                val thumbOffset by animateDpAsState(
                    targetValue = segmentWidth * clampedIndex,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "segmented_pill_thumb"
                )

                Box(
                    modifier = Modifier
                        .offset(x = thumbOffset)
                        .width(segmentWidth)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(11.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(
                            width = 1.4.dp,
                            color = accentColor.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(11.dp)
                        )
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tierLabels.forEachIndexed { idx, label ->
                        val active = idx == clampedIndex
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(11.dp))
                                .clickable {
                                    if (idx != currentSelected) {
                                        currentOnSelect(idx)
                                    }
                                }
                                .padding(horizontal = 2.dp)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = if (count >= 5) 11.sp else 12.sp
                                ),
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Text(
                text = activeTierDescription,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun queryShortAudioLibrary(context: Context): List<MediaAudioTrack> {
    val list = mutableListOf<MediaAudioTrack>()
    val uris = listOf<Uri>(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        MediaStore.Audio.Media.INTERNAL_CONTENT_URI
    )

    val projection = arrayOf(
        MediaStore.Audio.Media._ID,
        MediaStore.Audio.Media.TITLE,
        MediaStore.Audio.Media.DURATION
    )

    for (collection in uris) {
        try {
            context.contentResolver.query(
                collection,
                projection,
                "${MediaStore.Audio.Media.DURATION} > 0 AND ${MediaStore.Audio.Media.DURATION} <= 2000",
                null,
                "${MediaStore.Audio.Media.DURATION} ASC, ${MediaStore.Audio.Media.TITLE} ASC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                while (cursor.moveToNext() && list.size < 80) {
                    val id = cursor.getLong(idCol)
                    val title = cursor.getString(titleCol) ?: "Audio #$id"
                    val dur = cursor.getLong(durCol)
                    if (dur in 1L..2000L) {
                        val itemUri = ContentUris.withAppendedId(collection, id).toString()
                        list.add(MediaAudioTrack(itemUri, title, dur))
                    }
                }
            }
        } catch (_: Exception) {
        }
    }
    return list.sortedWith(compareBy<MediaAudioTrack> { it.durationMs }.thenBy { it.title })
}
