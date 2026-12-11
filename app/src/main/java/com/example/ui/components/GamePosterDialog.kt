package com.example.ui.components

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.R
import com.example.audio.HapticEngine
import com.example.audio.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class PosterScope {
    TODAY,
    TOTAL;

    val word: String
        get() = if (this == TODAY) "今日" else "总计"
}

fun formatPosterStatement(
    scope: PosterScope,
    gameName: String,
    actionVerb: String,
    count: Long
): String = "您${scope.word}已${actionVerb}解压应用-${gameName}${count}次"

@Composable
fun GamePosterDialog(
    gameName: String,
    actionVerb: String,
    todayCount: Long,
    totalCount: Long,
    thumbnail: ImageBitmap? = null,
    thumbnailContent: (@Composable (seed: Long) -> Unit)? = null,
    themeMode: ThemeMode,
    hapticEngine: HapticEngine,
    onClearCounts: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedScope by remember { mutableStateOf(PosterScope.TODAY) }
    var isGenerated by remember { mutableStateOf(false) }
    var posterSeed by remember { mutableLongStateOf(System.nanoTime()) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var confirmClearArmed by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }

    LaunchedEffect(confirmClearArmed) {
        if (confirmClearArmed) {
            delay(3500L)
            confirmClearArmed = false
        }
    }

    val posterGraphicsLayer = rememberGraphicsLayer()
    var cachedPosterBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val activeCount = if (selectedScope == PosterScope.TODAY) todayCount else totalCount
    val scopeWord = selectedScope.word
    val dateText = remember {
        SimpleDateFormat("yyyy.MM.dd", Locale.getDefault()).format(Date())
    }

    // Capture the rendered Compose poster card as a crisp Android Bitmap right after it composes
    LaunchedEffect(isGenerated, selectedScope, posterSeed, themeMode) {
        if (isGenerated) {
            cachedPosterBitmap = null
            withFrameNanos { }
            withFrameNanos { }
            cachedPosterBitmap = try {
                posterGraphicsLayer.toImageBitmap().asAndroidBitmap()
            } catch (_: Throwable) {
                null
            }
        }
    }

    val saveDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBusy = true
            val bmp = cachedPosterBitmap ?: try {
                posterGraphicsLayer.toImageBitmap().asAndroidBitmap()
            } catch (_: Throwable) {
                null
            }
            val saved = if (bmp != null) writeBitmapToUri(context, bmp, uri) else false
            isBusy = false
            statusMessage = if (saved) "海报已保存到指定位置" else "保存失败，请重试"
        }
    }

    suspend fun obtainPosterBitmap(): Bitmap? {
        cachedPosterBitmap?.let { return it }
        return try {
            posterGraphicsLayer.toImageBitmap().asAndroidBitmap().also {
                cachedPosterBitmap = it
            }
        } catch (_: Throwable) {
            null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .widthIn(max = 420.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (isGenerated) "我的解压海报" else stringResource(R.string.poster_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "关闭",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (!isGenerated) {
                    // 3-Option Popup Menu: Generate Today Poster, Generate Total Poster, Clear Counts
                    Button(
                        onClick = {
                            hapticEngine.triggerBubblePop(0.7f)
                            confirmClearArmed = false
                            selectedScope = PosterScope.TODAY
                            posterSeed = System.nanoTime()
                            statusMessage = null
                            isGenerated = true
                        },
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("poster_generate_today_button")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarToday,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.poster_generate_today),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = "今日 $todayCount 次",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f)
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = {
                            hapticEngine.triggerBubblePop(0.7f)
                            confirmClearArmed = false
                            selectedScope = PosterScope.TOTAL
                            posterSeed = System.nanoTime()
                            statusMessage = null
                            isGenerated = true
                        },
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("poster_generate_total_button")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.EmojiEvents,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.poster_generate_total),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = "总计 $totalCount 次",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = {
                            if (!confirmClearArmed) {
                                hapticEngine.triggerGearTick(0.42f)
                                statusMessage = null
                                confirmClearArmed = true
                            } else {
                                hapticEngine.triggerGearTick(0.65f)
                                confirmClearArmed = false
                                onClearCounts()
                                statusMessage = "已清除今日与总计计数"
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        colors = if (confirmClearArmed) {
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            )
                        } else {
                            ButtonDefaults.filledTonalButtonColors()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("poster_clear_counts_button")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (confirmClearArmed) {
                                        Icons.Rounded.WarningAmber
                                    } else {
                                        Icons.Rounded.RestartAlt
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (confirmClearArmed) {
                                        "再次点击确认清除"
                                    } else {
                                        stringResource(R.string.poster_clear_counts)
                                    },
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = when {
                                    confirmClearArmed -> "确认清零?"
                                    todayCount == 0L && totalCount == 0L -> "当前为 0"
                                    else -> "轻触两次清零"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (confirmClearArmed) {
                                    MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.90f)
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                }
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = statusMessage != null,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = statusMessage.orEmpty(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                } else {
                    // Generated Poster Card (recorded into posterGraphicsLayer for export)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .drawWithContent {
                                posterGraphicsLayer.record {
                                    this@drawWithContent.drawContent()
                                }
                                drawLayer(posterGraphicsLayer)
                            }
                    ) {
                        PosterArtworkCard(
                            gameName = gameName,
                            actionVerb = actionVerb,
                            scopeWord = scopeWord,
                            count = activeCount,
                            dateText = dateText,
                            posterSeed = posterSeed,
                            thumbnail = thumbnail,
                            thumbnailContent = thumbnailContent,
                            themeMode = themeMode
                        )
                    }

                    AnimatedVisibility(
                        visible = statusMessage != null,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = statusMessage.orEmpty(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                hapticEngine.triggerGearTick(0.45f)
                                statusMessage = null
                                isGenerated = false
                            },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(0.9f)
                                .testTag("poster_reselect_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.poster_reselect),
                                maxLines = 1
                            )
                        }

                        FilledTonalButton(
                            onClick = {
                                hapticEngine.triggerGearTick(0.55f)
                                scope.launch {
                                    isBusy = true
                                    val bmp = obtainPosterBitmap()
                                    if (bmp == null) {
                                        statusMessage = "海报正在渲染，请稍后再试"
                                        isBusy = false
                                        return@launch
                                    }
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                        val ok = saveBitmapToGalleryQ(
                                            context = context,
                                            bitmap = bmp,
                                            fileName = "serene_${gameName}_${System.currentTimeMillis()}.png"
                                        )
                                        statusMessage = if (ok) "已保存到相册「图片/解压」" else "保存失败，请重试"
                                        isBusy = false
                                    } else {
                                        isBusy = false
                                        saveDocumentLauncher.launch("serene_${gameName}_${System.currentTimeMillis()}.png")
                                    }
                                }
                            },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .testTag("poster_save_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.poster_save),
                                maxLines = 1
                            )
                        }

                        Button(
                            onClick = {
                                hapticEngine.triggerBubblePop(0.6f)
                                scope.launch {
                                    isBusy = true
                                    val bmp = obtainPosterBitmap()
                                    val ok = if (bmp != null) {
                                        sharePosterBitmap(
                                            context = context,
                                            bitmap = bmp,
                                            shareText = formatPosterStatement(
                                                scope = selectedScope,
                                                gameName = gameName,
                                                actionVerb = actionVerb,
                                                count = activeCount
                                            )
                                        )
                                    } else false
                                    if (!ok) {
                                        statusMessage = "未能唤起系统分享，请尝试保存图片"
                                    }
                                    isBusy = false
                                }
                            },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1.05f)
                                .testTag("poster_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.poster_share),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PosterArtworkCard(
    gameName: String,
    actionVerb: String,
    scopeWord: String,
    count: Long,
    dateText: String,
    posterSeed: Long,
    thumbnail: ImageBitmap?,
    thumbnailContent: (@Composable (seed: Long) -> Unit)?,
    themeMode: ThemeMode
) {
    val isDark = themeMode.isDark
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val bgTop = if (themeMode == ThemeMode.NIGHT_BLACK) Color(0xFF0C0E14) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
    val bgMid = if (themeMode == ThemeMode.NIGHT_BLACK) Color(0xFF06070B) else MaterialTheme.colorScheme.surface
    val bgBottom = if (themeMode == ThemeMode.NIGHT_BLACK) Color(0xFF10131C) else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
    val inkColor = if (isDark) Color(0xFFF2F4FA) else MaterialTheme.colorScheme.onSurface
    val mutedInk = if (isDark) Color(0xFFA6AEC4) else MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(colors = listOf(bgTop, bgMid, bgBottom))
            )
            .border(
                width = 1.dp,
                color = primaryColor.copy(alpha = 0.28f),
                shape = RoundedCornerShape(22.dp)
            )
    ) {
        // Subtle atmospheric corner circles
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
                color = primaryColor.copy(alpha = if (isDark) 0.12f else 0.14f),
                radius = size.width * 0.34f,
                center = Offset(size.width * 0.92f, size.height * 0.08f)
            )
            drawCircle(
                color = secondaryColor.copy(alpha = if (isDark) 0.10f else 0.14f),
                radius = size.width * 0.28f,
                center = Offset(size.width * 0.08f, size.height * 0.92f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Brand Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.duck_icon_contrast_1796646873741),
                        contentDescription = "解压图标",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .border(1.dp, primaryColor.copy(alpha = 0.45f), CircleShape)
                    )
                    Column {
                        Text(
                            text = "解压 · $gameName",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = inkColor
                        )
                        Text(
                            text = dateText,
                            style = MaterialTheme.typography.labelSmall,
                            color = mutedInk
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = primaryColor.copy(alpha = if (isDark) 0.24f else 0.14f)
                ) {
                    Text(
                        text = if (scopeWord == "今日") "今日记录" else "累计成就",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Celebratory Statement
            val statement = buildAnnotatedString {
                append("您")
                append(scopeWord)
                append("已")
                append(actionVerb)
                append("解压应用-")
                append(gameName)
                withStyle(
                    SpanStyle(
                        color = primaryColor,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 22.sp
                    )
                ) {
                    append(" $count ")
                }
                append("次")
            }
            Text(
                text = statement,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = inkColor,
                lineHeight = 28.sp,
                modifier = Modifier.testTag("poster_statement_text")
            )

            // Thumbnail Area (custom procedural gear artwork or captured live game canvas)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.12f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (isDark) Color(0xFF141821) else Color.White.copy(alpha = 0.72f))
                    .border(
                        width = 1.2.dp,
                        color = primaryColor.copy(alpha = 0.30f),
                        shape = RoundedCornerShape(18.dp)
                    )
            ) {
                when {
                    thumbnailContent != null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("poster_thumbnail_custom")
                        ) {
                            thumbnailContent(posterSeed)
                        }
                    }
                    thumbnail != null -> {
                        Image(
                            bitmap = thumbnail,
                            contentDescription = "当前游戏画面缩略图",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("poster_thumbnail_image")
                        )
                    }
                    else -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$gameName · 画面缩略图",
                                style = MaterialTheme.typography.bodySmall,
                                color = mutedInk
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = mutedInk.copy(alpha = 0.22f))

            // Footer
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "指尖轻触 · 掌心减压空间",
                    style = MaterialTheme.typography.labelSmall,
                    color = mutedInk
                )
                Text(
                    text = "SERENE SPACE",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                    color = primaryColor.copy(alpha = 0.8f)
                )
            }
        }
    }
}

private suspend fun saveBitmapToGalleryQ(
    context: Context,
    bitmap: Bitmap,
    fileName: String
): Boolean = withContext(Dispatchers.IO) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext false
    try {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/解压")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return@withContext false
        val wrote = resolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        } ?: false
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        wrote
    } catch (_: Throwable) {
        false
    }
}

private suspend fun writeBitmapToUri(
    context: Context,
    bitmap: Bitmap,
    uri: Uri
): Boolean = withContext(Dispatchers.IO) {
    try {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        } ?: false
    } catch (_: Throwable) {
        false
    }
}

private suspend fun sharePosterBitmap(
    context: Context,
    bitmap: Bitmap,
    shareText: String
): Boolean {
    val fileUri = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.cacheDir, "posters").apply { mkdirs() }
            dir.listFiles()?.forEach { old ->
                if (System.currentTimeMillis() - old.lastModified() > 24L * 3600L * 1000L) {
                    old.delete()
                }
            }
            val file = File(dir, "serene_poster_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (_: Throwable) {
            null
        }
    } ?: return false

    return try {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, fileUri)
            putExtra(Intent.EXTRA_TEXT, shareText)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "分享解压海报").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        true
    } catch (_: Throwable) {
        false
    }
}
