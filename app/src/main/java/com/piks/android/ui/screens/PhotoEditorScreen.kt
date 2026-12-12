package com.piks.android.ui.screens

import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.RotateLeft
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.piks.android.AppContainer
import com.piks.android.crypto.PiksCryptoEngine
import com.piks.android.data.api.MediaItem
import com.piks.android.media.CropAspectPreset
import com.piks.android.media.NormalizedCropRect
import com.piks.android.media.PhotoEditEngine
import com.piks.android.media.PhotoEditParams
import com.piks.android.media.PiksMediaCache
import com.piks.android.ui.theme.PiksThemeColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class EditorTab { CROP, ADJUST }
private enum class AdjustChannel(val label: String) {
    BRIGHTNESS("Brightness"),
    CONTRAST("Contrast"),
    SATURATION("Saturation"),
    WARMTH("Warmth"),
}

private enum class CropDragHandle {
    TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, MOVE
}

@Composable
fun PhotoEditorScreen(
    item: MediaItem,
    container: AppContainer,
    onSaveToPiks: (sourceItem: MediaItem, editedFile: File) -> Unit,
    onSaveToDevice: (filename: String, editedFile: File) -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)

    val accentColor = PiksThemeColors.current.accent
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    var sourceBitmap by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    var orientedPreviewBitmap by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    var baseFilename by remember(item.id) { mutableStateOf(item.filename ?: "photo_${item.id.take(8)}.jpg") }
    var loading by remember(item.id) { mutableStateOf(true) }
    var loadError by remember(item.id) { mutableStateOf<String?>(null) }
    var exporting by remember { mutableStateOf(false) }
    var saveMenuExpanded by remember { mutableStateOf(false) }

    var params by remember(item.id) { mutableStateOf(PhotoEditParams()) }
    var activeTab by remember { mutableStateOf(EditorTab.CROP) }
    var activeAspect by remember { mutableStateOf(CropAspectPreset.FREE) }
    var activeAdjust by remember { mutableStateOf(AdjustChannel.BRIGHTNESS) }
    var stageSize by remember { mutableStateOf(IntSize.Zero) }

    // Load a memory-safe preview bitmap (<= 1440px ARGB_8888) without holding raw multi-MB bytes in UI state
    LaunchedEffect(item.id) {
        loading = true
        loadError = null
        try {
            val cacheKey = PiksMediaCache.photoKey(item.id)
            if (item.isEncrypted) {
                container.vaultManager.getDecryptedMetadata(item)?.filename?.let {
                    if (it.isNotBlank()) baseFilename = it
                }
            }
            val decoded = withContext(Dispatchers.IO) {
                val bytes = container.mediaCache.get(cacheKey, vault = item.isEncrypted) ?: run {
                    val fetched = if (item.isEncrypted) {
                        val fileKey = container.vaultManager.unwrapItemFileKey(item)
                            ?: throw IllegalStateException("Unlock Vault to edit encrypted photo")
                        try {
                            val enc = container.api.fetchBytesWithProgressDirect(
                                mediaId = item.id,
                                fallbackUrl = container.api.mediaBlobUrl(item.id),
                            ) { _, _ -> }
                            PiksCryptoEngine.decryptBufferPiks1(enc, fileKey)
                        } finally {
                            fileKey.fill(0)
                        }
                    } else {
                        container.api.fetchBytesWithProgressDirect(
                            mediaId = item.id,
                            fallbackUrl = container.api.mediaBlobUrl(item.id),
                        ) { _, _ -> }
                    }
                    container.mediaCache.put(cacheKey, fetched, vault = item.isEncrypted)
                    fetched
                }
                decodeOrientedEditorBitmap(bytes, maxDimension = 1440)
            } ?: throw IllegalStateException("Unsupported image format")
            sourceBitmap = decoded
            orientedPreviewBitmap = decoded
            loading = false
        } catch (t: Throwable) {
            loading = false
            loadError = t.message ?: "Failed to load photo for editing"
        }
    }

    // Recompute rotated/flipped preview bitmap off the main thread (never manually recycle bitmaps held by Compose RenderThread)
    LaunchedEffect(sourceBitmap, params.rotationDegrees, params.flipHorizontal) {
        val src = sourceBitmap ?: run {
            orientedPreviewBitmap = null
            return@LaunchedEffect
        }
        val rot = params.rotationDegrees % 360
        if (rot == 0 && !params.flipHorizontal) {
            orientedPreviewBitmap = src
            return@LaunchedEffect
        }
        try {
            val transformed = withContext(Dispatchers.Default) {
                val m = Matrix()
                if (rot != 0) m.postRotate(rot.toFloat())
                if (params.flipHorizontal) m.postScale(-1f, 1f)
                Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
            }
            orientedPreviewBitmap = transformed
        } catch (_: Throwable) {
            orientedPreviewBitmap = src
        }
    }

    val previewImageBitmap = remember(orientedPreviewBitmap) {
        orientedPreviewBitmap?.asImageBitmap()
    }

    val colorFilter = remember(params.brightness, params.contrast, params.saturation, params.warmth) {
        val hasColorAdj = params.brightness != 0f || params.contrast != 1f || params.saturation != 1f || params.warmth != 0f
        if (hasColorAdj) {
            ColorFilter.colorMatrix(ColorMatrix(PhotoEditEngine.buildColorMatrixValues(params)))
        } else {
            null
        }
    }

    fun editedOutputFilename(): String {
        val stem = baseFilename.substringBeforeLast('.').ifBlank { "piks_photo" }
        return "${stem}_edited.jpg"
    }

    fun runExport(action: suspend (File, String) -> Unit) {
        val fallbackBmp = sourceBitmap ?: return
        if (exporting) return
        scope.launch {
            exporting = true
            try {
                val outName = editedOutputFilename()
                val outDir = File(context.cacheDir, "piks_share").apply { mkdirs() }
                val outFile = File(outDir, "${UUID.randomUUID().toString().take(8)}_$outName")
                withContext(Dispatchers.IO) {
                    val cachedBytes = container.mediaCache.get(
                        PiksMediaCache.photoKey(item.id),
                        vault = item.isEncrypted,
                    )
                    val exportSrc = if (cachedBytes != null) {
                        decodeOrientedEditorBitmap(cachedBytes, maxDimension = 2560) ?: fallbackBmp
                    } else {
                        fallbackBmp
                    }
                    PhotoEditEngine.exportEditedJpeg(
                        source = exportSrc,
                        params = params,
                        originalBytesForExif = cachedBytes,
                        destFile = outFile,
                    )
                }
                action(outFile, outName)
            } catch (t: Throwable) {
                Toast.makeText(context, t.message ?: "Export failed", Toast.LENGTH_SHORT).show()
            } finally {
                exporting = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(25f)
            .background(Color(0xFF0A0A0D))
            .pointerInput(Unit) {}
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top editor toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose, enabled = !exporting) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close editor", tint = Color.White)
                }
                Text(
                    text = "Edit Photo",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (params.hasChanges) {
                    IconButton(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            params = PhotoEditParams()
                            activeAspect = CropAspectPreset.FREE
                        },
                        enabled = !exporting,
                    ) {
                        Icon(
                            Icons.Outlined.RestartAlt,
                            contentDescription = "Reset edits",
                            tint = Color.White.copy(alpha = 0.85f),
                        )
                    }
                }
                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (sourceBitmap != null && !exporting) accentColor else Color.White.copy(alpha = 0.16f))
                            .clickable(enabled = sourceBitmap != null && !exporting) {
                                saveMenuExpanded = true
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (exporting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp,
                                color = Color.White,
                            )
                        } else {
                            Icon(
                                Icons.Outlined.Save,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Text(
                            text = if (exporting) "Saving…" else "Save",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    DropdownMenu(
                        expanded = saveMenuExpanded,
                        onDismissRequest = { saveMenuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Save copy to Piks") },
                            leadingIcon = { Icon(Icons.Outlined.CloudUpload, contentDescription = null) },
                            onClick = {
                                saveMenuExpanded = false
                                runExport { file, _ ->
                                    onSaveToPiks(item, file)
                                    onClose()
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Save to Device") },
                            leadingIcon = { Icon(Icons.Outlined.Download, contentDescription = null) },
                            onClick = {
                                saveMenuExpanded = false
                                runExport { file, name ->
                                    onSaveToDevice(name, file)
                                    onClose()
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Share edited") },
                            leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                            onClick = {
                                saveMenuExpanded = false
                                runExport { file, name ->
                                    val uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        file,
                                    )
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "image/jpeg"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        putExtra(Intent.EXTRA_TITLE, name)
                                        clipData = ClipData.newUri(context.contentResolver, name, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share $name"))
                                }
                            },
                        )
                    }
                }
            }
        }

        // Main live preview + interactive crop frame
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .onSizeChanged { stageSize = it },
            contentAlignment = Alignment.Center,
        ) {
            when {
                loading -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(color = accentColor, strokeWidth = 2.5.dp)
                        Text("Loading full photo…", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.72f))
                    }
                }
                loadError != null -> {
                    Text(
                        text = loadError!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFFB7185),
                    )
                }
                orientedPreviewBitmap != null && previewImageBitmap != null -> {
                    val bmp = orientedPreviewBitmap!!
                    val imgBounds = remember(stageSize, bmp.width, bmp.height) {
                        computeFittedImageBounds(stageSize, bmp.width, bmp.height)
                    }

                    Image(
                        bitmap = previewImageBitmap,
                        contentDescription = "Photo preview",
                        contentScale = ContentScale.Fit,
                        colorFilter = colorFilter,
                        modifier = Modifier.fillMaxSize(),
                    )

                    // Interactive Crop Overlay
                    if (activeTab == EditorTab.CROP && imgBounds.width > 1f && imgBounds.height > 1f) {
                        CropOverlay(
                            imageBounds = imgBounds,
                            crop = params.crop,
                            aspectRatio = activeAspect.ratio,
                            accentColor = accentColor,
                            onCropChange = { next -> params = params.copy(crop = next) },
                        )
                    } else if (!params.crop.isFullFrame && imgBounds.width > 1f && imgBounds.height > 1f) {
                        // Subtle dimmed mask showing active crop while adjusting colors
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawCropScrim(
                                imageBounds = imgBounds,
                                crop = params.crop,
                                drawGuides = false,
                                accentColor = accentColor,
                            )
                        }
                    }
                }
            }
        }

        // Bottom control panel
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF141418))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (activeTab == EditorTab.CROP) {
                // Aspect ratio presets
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CropAspectPreset.entries.forEach { preset ->
                        val selected = activeAspect == preset
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (selected) accentColor else Color.White.copy(alpha = 0.08f))
                                .clickable {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    activeAspect = preset
                                    val bmp = orientedPreviewBitmap
                                    val imgAspect = if (bmp != null && bmp.height > 0) bmp.width.toFloat() / bmp.height.toFloat() else 1f
                                    params = params.copy(
                                        crop = NormalizedCropRect.forAspectRatio(imgAspect, preset.ratio),
                                    )
                                }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            )
                        }
                    }
                }

                // Rotate & Flip actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EditorQuickAction(
                        icon = Icons.AutoMirrored.Outlined.RotateLeft,
                        label = "Rotate L",
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            activeAspect = CropAspectPreset.FREE
                            params = params.rotatedLeft()
                        },
                    )
                    EditorQuickAction(
                        icon = Icons.AutoMirrored.Outlined.RotateRight,
                        label = "Rotate R",
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            activeAspect = CropAspectPreset.FREE
                            params = params.rotatedRight()
                        },
                    )
                    EditorQuickAction(
                        icon = Icons.Outlined.Flip,
                        label = "Flip",
                        active = params.flipHorizontal,
                        accentColor = accentColor,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            params = params.toggledFlip()
                        },
                    )
                }
            } else {
                // Adjust channel chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AdjustChannel.entries.forEach { channel ->
                        val selected = activeAdjust == channel
                        val modified = when (channel) {
                            AdjustChannel.BRIGHTNESS -> params.brightness != 0f
                            AdjustChannel.CONTRAST -> params.contrast != 1f
                            AdjustChannel.SATURATION -> params.saturation != 1f
                            AdjustChannel.WARMTH -> params.warmth != 0f
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    when {
                                        selected -> accentColor
                                        modified -> accentColor.copy(alpha = 0.28f)
                                        else -> Color.White.copy(alpha = 0.08f)
                                    },
                                )
                                .clickable {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    activeAdjust = channel
                                }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = channel.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            )
                        }
                    }
                }

                // Active adjustment slider
                val (sliderVal, valueRange, displayText) = when (activeAdjust) {
                    AdjustChannel.BRIGHTNESS -> Triple(
                        params.brightness,
                        -50f..50f,
                        "${if (params.brightness > 0) "+" else ""}${params.brightness.roundToInt()}",
                    )
                    AdjustChannel.CONTRAST -> Triple(
                        params.contrast,
                        0.5f..1.5f,
                        "${(params.contrast * 100f).roundToInt()}%",
                    )
                    AdjustChannel.SATURATION -> Triple(
                        params.saturation,
                        0f..2f,
                        "${(params.saturation * 100f).roundToInt()}%",
                    )
                    AdjustChannel.WARMTH -> Triple(
                        params.warmth,
                        -50f..50f,
                        "${if (params.warmth > 0) "+" else ""}${params.warmth.roundToInt()}",
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(activeAdjust.label, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.78f))
                        Text(displayText, style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                    Slider(
                        value = sliderVal,
                        onValueChange = { v ->
                            params = when (activeAdjust) {
                                AdjustChannel.BRIGHTNESS -> params.copy(brightness = v)
                                AdjustChannel.CONTRAST -> params.copy(contrast = v)
                                AdjustChannel.SATURATION -> params.copy(saturation = v)
                                AdjustChannel.WARMTH -> params.copy(warmth = v)
                            }
                        },
                        valueRange = valueRange,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = accentColor,
                            inactiveTrackColor = Color.White.copy(alpha = 0.2f),
                        ),
                    )
                }
            }

            // Bottom mode switcher (Crop & Rotate | Adjust)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                EditorModePill(
                    icon = Icons.Outlined.Crop,
                    label = "Crop & Rotate",
                    active = activeTab == EditorTab.CROP,
                    accentColor = accentColor,
                    modifier = Modifier.weight(1f),
                    onClick = { activeTab = EditorTab.CROP },
                )
                EditorModePill(
                    icon = Icons.Outlined.Tune,
                    label = "Adjust",
                    active = activeTab == EditorTab.ADJUST,
                    accentColor = accentColor,
                    modifier = Modifier.weight(1f),
                    onClick = { activeTab = EditorTab.ADJUST },
                )
            }
        }
    }
}

@Composable
private fun EditorQuickAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean = false,
    accentColor: Color = Color.White,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) accentColor.copy(alpha = 0.25f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(icon, contentDescription = label, tint = if (active) accentColor else Color.White, modifier = Modifier.size(22.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
    }
}

@Composable
private fun EditorModePill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) accentColor else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        Spacer(Modifier.size(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

private data class FittedRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)

private fun computeFittedImageBounds(stage: IntSize, bmpW: Int, bmpH: Int): FittedRect {
    if (stage.width <= 0 || stage.height <= 0 || bmpW <= 0 || bmpH <= 0) {
        return FittedRect(0f, 0f, 0f, 0f)
    }
    val stageAspect = stage.width.toFloat() / stage.height.toFloat()
    val bmpAspect = bmpW.toFloat() / bmpH.toFloat()
    val fittedW: Float
    val fittedH: Float
    if (bmpAspect > stageAspect) {
        fittedW = stage.width.toFloat()
        fittedH = fittedW / bmpAspect
    } else {
        fittedH = stage.height.toFloat()
        fittedW = fittedH * bmpAspect
    }
    return FittedRect(
        left = (stage.width - fittedW) / 2f,
        top = (stage.height - fittedH) / 2f,
        width = fittedW,
        height = fittedH,
    )
}

@Composable
private fun CropOverlay(
    imageBounds: FittedRect,
    crop: NormalizedCropRect,
    aspectRatio: Float?,
    accentColor: Color,
    onCropChange: (NormalizedCropRect) -> Unit,
) {
    val latestCrop by rememberUpdatedState(crop)
    val latestBounds by rememberUpdatedState(imageBounds)
    val latestAspect by rememberUpdatedState(aspectRatio)
    val latestOnChange by rememberUpdatedState(onCropChange)

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                var activeHandle: CropDragHandle? = null
                val touchSlop = 58f
                detectDragGestures(
                    onDragStart = { start ->
                        val b = latestBounds
                        val c = latestCrop
                        val l = b.left + c.left * b.width
                        val t = b.top + c.top * b.height
                        val r = b.left + c.right * b.width
                        val bt = b.top + c.bottom * b.height

                        activeHandle = when {
                            abs(start.x - l) < touchSlop && abs(start.y - t) < touchSlop -> CropDragHandle.TOP_LEFT
                            abs(start.x - r) < touchSlop && abs(start.y - t) < touchSlop -> CropDragHandle.TOP_RIGHT
                            abs(start.x - l) < touchSlop && abs(start.y - bt) < touchSlop -> CropDragHandle.BOTTOM_LEFT
                            abs(start.x - r) < touchSlop && abs(start.y - bt) < touchSlop -> CropDragHandle.BOTTOM_RIGHT
                            start.x in l..r && start.y in t..bt -> CropDragHandle.MOVE
                            else -> null
                        }
                    },
                    onDrag = { change, dragAmount ->
                        val handle = activeHandle ?: return@detectDragGestures
                        change.consume()
                        val b = latestBounds
                        val cur = latestCrop
                        val dx = dragAmount.x / b.width
                        val dy = dragAmount.y / b.height
                        val minSpan = NormalizedCropRect.MIN_CROP_SPAN
                        val ratio = latestAspect
                        val imgAspect = b.width / b.height

                        val updated = when (handle) {
                            CropDragHandle.MOVE -> {
                                val w = cur.right - cur.left
                                val h = cur.bottom - cur.top
                                val nl = (cur.left + dx).coerceIn(0f, 1f - w)
                                val nt = (cur.top + dy).coerceIn(0f, 1f - h)
                                NormalizedCropRect(nl, nt, nl + w, nt + h)
                            }
                            CropDragHandle.TOP_LEFT -> {
                                var nl = (cur.left + dx).coerceIn(0f, cur.right - minSpan)
                                var nt = (cur.top + dy).coerceIn(0f, cur.bottom - minSpan)
                                if (ratio != null) {
                                    val newW = cur.right - nl
                                    val neededH = (newW * imgAspect) / ratio
                                    nt = (cur.bottom - neededH).coerceIn(0f, cur.bottom - minSpan)
                                    val clampedW = ((cur.bottom - nt) * ratio) / imgAspect
                                    nl = (cur.right - clampedW).coerceIn(0f, cur.right - minSpan)
                                }
                                NormalizedCropRect(nl, nt, cur.right, cur.bottom)
                            }
                            CropDragHandle.TOP_RIGHT -> {
                                var nr = (cur.right + dx).coerceIn(cur.left + minSpan, 1f)
                                var nt = (cur.top + dy).coerceIn(0f, cur.bottom - minSpan)
                                if (ratio != null) {
                                    val newW = nr - cur.left
                                    val neededH = (newW * imgAspect) / ratio
                                    nt = (cur.bottom - neededH).coerceIn(0f, cur.bottom - minSpan)
                                    val clampedW = ((cur.bottom - nt) * ratio) / imgAspect
                                    nr = (cur.left + clampedW).coerceIn(cur.left + minSpan, 1f)
                                }
                                NormalizedCropRect(cur.left, nt, nr, cur.bottom)
                            }
                            CropDragHandle.BOTTOM_LEFT -> {
                                var nl = (cur.left + dx).coerceIn(0f, cur.right - minSpan)
                                var nb = (cur.bottom + dy).coerceIn(cur.top + minSpan, 1f)
                                if (ratio != null) {
                                    val newW = cur.right - nl
                                    val neededH = (newW * imgAspect) / ratio
                                    nb = (cur.top + neededH).coerceIn(cur.top + minSpan, 1f)
                                    val clampedW = ((nb - cur.top) * ratio) / imgAspect
                                    nl = (cur.right - clampedW).coerceIn(0f, cur.right - minSpan)
                                }
                                NormalizedCropRect(nl, cur.top, cur.right, nb)
                            }
                            CropDragHandle.BOTTOM_RIGHT -> {
                                var nr = (cur.right + dx).coerceIn(cur.left + minSpan, 1f)
                                var nb = (cur.bottom + dy).coerceIn(cur.top + minSpan, 1f)
                                if (ratio != null) {
                                    val newW = nr - cur.left
                                    val neededH = (newW * imgAspect) / ratio
                                    nb = (cur.top + neededH).coerceIn(cur.top + minSpan, 1f)
                                    val clampedW = ((nb - cur.top) * ratio) / imgAspect
                                    nr = (cur.left + clampedW).coerceIn(cur.left + minSpan, 1f)
                                }
                                NormalizedCropRect(cur.left, cur.top, nr, nb)
                            }
                        }
                        latestOnChange(updated)
                    },
                    onDragEnd = { activeHandle = null },
                    onDragCancel = { activeHandle = null },
                )
            },
    ) {
        drawCropScrim(
            imageBounds = imageBounds,
            crop = crop,
            drawGuides = true,
            accentColor = accentColor,
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCropScrim(
    imageBounds: FittedRect,
    crop: NormalizedCropRect,
    drawGuides: Boolean,
    accentColor: Color,
) {
    val l = imageBounds.left + crop.left * imageBounds.width
    val t = imageBounds.top + crop.top * imageBounds.height
    val r = imageBounds.left + crop.right * imageBounds.width
    val b = imageBounds.top + crop.bottom * imageBounds.height
    val scrim = Color.Black.copy(alpha = 0.56f)

    // Exterior scrim bands
    drawRect(scrim, topLeft = Offset(0f, 0f), size = Size(size.width, t.coerceAtLeast(0f)))
    drawRect(scrim, topLeft = Offset(0f, b), size = Size(size.width, (size.height - b).coerceAtLeast(0f)))
    drawRect(scrim, topLeft = Offset(0f, t), size = Size(l.coerceAtLeast(0f), (b - t).coerceAtLeast(0f)))
    drawRect(scrim, topLeft = Offset(r, t), size = Size((size.width - r).coerceAtLeast(0f), (b - t).coerceAtLeast(0f)))

    if (!drawGuides) return

    val w = (r - l).coerceAtLeast(1f)
    val h = (b - t).coerceAtLeast(1f)

    // Outer frame border
    drawRect(
        color = Color.White.copy(alpha = 0.9f),
        topLeft = Offset(l, t),
        size = Size(w, h),
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx()),
    )

    // Rule-of-thirds interior lines
    val gridColor = Color.White.copy(alpha = 0.32f)
    val gridStroke = 0.8.dp.toPx()
    drawLine(gridColor, Offset(l + w / 3f, t), Offset(l + w / 3f, b), gridStroke)
    drawLine(gridColor, Offset(l + 2f * w / 3f, t), Offset(l + 2f * w / 3f, b), gridStroke)
    drawLine(gridColor, Offset(l, t + h / 3f), Offset(r, t + h / 3f), gridStroke)
    drawLine(gridColor, Offset(l, t + 2f * h / 3f), Offset(r, t + 2f * h / 3f), gridStroke)

    // Crisp corner L-brackets
    val arm = 20.dp.toPx().coerceAtMost(minOf(w, h) * 0.35f)
    val handleStroke = 3.5.dp.toPx()
    // Top-left
    drawLine(accentColor, Offset(l, t), Offset(l + arm, t), handleStroke)
    drawLine(accentColor, Offset(l, t), Offset(l, t + arm), handleStroke)
    // Top-right
    drawLine(accentColor, Offset(r - arm, t), Offset(r, t), handleStroke)
    drawLine(accentColor, Offset(r, t), Offset(r, t + arm), handleStroke)
    // Bottom-left
    drawLine(accentColor, Offset(l, b), Offset(l + arm, b), handleStroke)
    drawLine(accentColor, Offset(l, b - arm), Offset(l, b), handleStroke)
    // Bottom-right
    drawLine(accentColor, Offset(r - arm, b), Offset(r, b), handleStroke)
    drawLine(accentColor, Offset(r, b - arm), Offset(r, b), handleStroke)
}

private fun decodeOrientedEditorBitmap(bytes: ByteArray, maxDimension: Int): Bitmap? {
    var orientation = ExifInterface.ORIENTATION_NORMAL
    try {
        orientation = ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
        )
    } catch (_: Exception) {
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sampleSize = 1
    val longest = maxOf(bounds.outWidth, bounds.outHeight)
    while (longest / sampleSize > maxDimension) {
        sampleSize *= 2
    }
    var decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }) ?: return null

    // Guarantee final dimensions strictly <= maxDimension to prevent OOM or hardware canvas upload limits
    val curLongest = maxOf(decoded.width, decoded.height)
    if (curLongest > maxDimension) {
        val ratio = maxDimension.toFloat() / curLongest.toFloat()
        val scaledW = (decoded.width * ratio).roundToInt().coerceAtLeast(1)
        val scaledH = (decoded.height * ratio).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(decoded, scaledW, scaledH, true)
        if (scaled !== decoded) decoded.recycle()
        decoded = scaled
    }

    val m = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            m.postRotate(90f)
            m.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            m.postRotate(270f)
            m.postScale(-1f, 1f)
        }
        else -> return decoded
    }
    return try {
        val oriented = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true)
        if (oriented !== decoded) decoded.recycle()
        oriented
    } catch (_: Throwable) {
        decoded
    }
}
