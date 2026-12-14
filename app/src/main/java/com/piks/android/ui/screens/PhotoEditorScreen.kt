package com.piks.android.ui.screens

import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.RotateLeft
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Compare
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.piks.android.media.PhotoFilterPreset
import com.piks.android.media.PiksMediaCache
import com.piks.android.ui.components.PiksConfirmDialog
import com.piks.android.ui.components.piksTopBarPadding
import com.piks.android.ui.theme.PiksThemeColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class EditorTab { CROP, FILTERS, ADJUST }
private enum class AdjustChannel(val label: String) {
    EXPOSURE("Exposure"),
    BRIGHTNESS("Brightness"),
    CONTRAST("Contrast"),
    SATURATION("Saturation"),
    WARMTH("Warmth"),
    TINT("Tint"),
    FADE("Fade"),
    VIGNETTE("Vignette"),
    SHARPEN("Sharpen"),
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
    val accentColor = PiksThemeColors.current.accent
    val context = LocalContext.current
    val density = LocalDensity.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    var sourceBitmap by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    var filterThumbBitmap by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    var baseFilename by remember(item.id) { mutableStateOf(item.filename ?: "photo_${item.id.take(8)}.jpg") }
    var loading by remember(item.id) { mutableStateOf(true) }
    var loadError by remember(item.id) { mutableStateOf<String?>(null) }
    var exporting by remember { mutableStateOf(false) }
    var saveMenuExpanded by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember(item.id) { mutableStateOf(false) }

    var params by remember(item.id) { mutableStateOf(PhotoEditParams()) }
    var undoStack by remember(item.id) { mutableStateOf<List<PhotoEditParams>>(emptyList()) }
    var redoStack by remember(item.id) { mutableStateOf<List<PhotoEditParams>>(emptyList()) }
    var dragStartParams by remember(item.id) { mutableStateOf<PhotoEditParams?>(null) }
    var comparingOriginal by remember(item.id) { mutableStateOf(false) }
    var straighteningActive by remember(item.id) { mutableStateOf(false) }
    // Continuous cumulative 90° angle so 270° -> 0° rotates smoothly +90° instead of whipping -270°
    var cumulativeRot90 by remember(item.id) { mutableStateOf(0f) }

    var activeTab by remember { mutableStateOf(EditorTab.CROP) }
    var activeAspect by remember { mutableStateOf(CropAspectPreset.FREE) }
    var activeAdjust by remember { mutableStateOf(AdjustChannel.EXPOSURE) }
    var stageSize by remember { mutableStateOf(IntSize.Zero) }

    fun requestClose() {
        if (exporting) return
        if (params.hasChanges) {
            showDiscardConfirm = true
        } else {
            onClose()
        }
    }

    BackHandler(onBack = ::requestClose)

    fun syncCumulativeRotation(targetDegrees: Int) {
        val currentMod = ((cumulativeRot90.roundToInt() % 360) + 360) % 360
        val targetMod = ((targetDegrees % 360) + 360) % 360
        var delta = targetMod - currentMod
        if (delta > 180) delta -= 360
        if (delta < -180) delta += 360
        cumulativeRot90 += delta.toFloat()
    }

    fun commitEdit(next: PhotoEditParams, rotationStepDelta: Float? = null) {
        if (next == params) return
        undoStack = (undoStack + params).takeLast(30)
        redoStack = emptyList()
        if (rotationStepDelta != null) {
            cumulativeRot90 += rotationStepDelta
        } else {
            syncCumulativeRotation(next.rotationDegrees)
        }
        params = next
    }

    fun undo() {
        val prev = undoStack.lastOrNull() ?: return
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        redoStack = (redoStack + params).takeLast(30)
        undoStack = undoStack.dropLast(1)
        syncCumulativeRotation(prev.rotationDegrees)
        params = prev
    }

    fun redo() {
        val next = redoStack.lastOrNull() ?: return
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        undoStack = (undoStack + params).takeLast(30)
        redoStack = redoStack.dropLast(1)
        syncCumulativeRotation(next.rotationDegrees)
        params = next
    }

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
            filterThumbBitmap = withContext(Dispatchers.Default) {
                val longest = maxOf(decoded.width, decoded.height).coerceAtLeast(1)
                val scale = minOf(1f, 160f / longest)
                Bitmap.createScaledBitmap(
                    decoded,
                    maxOf(1, (decoded.width * scale).roundToInt()),
                    maxOf(1, (decoded.height * scale).roundToInt()),
                    true,
                )
            }
            loading = false
        } catch (t: Throwable) {
            loading = false
            loadError = t.message ?: "Failed to load photo for editing"
        }
    }

    val sourceImageBitmap = remember(sourceBitmap) {
        sourceBitmap?.asImageBitmap()
    }
    val filterThumbImageBitmap = remember(filterThumbBitmap) {
        filterThumbBitmap?.asImageBitmap()
    }

    val colorFilter = remember(
        params.exposure,
        params.brightness,
        params.contrast,
        params.saturation,
        params.warmth,
        params.tint,
        params.fade,
        params.filter,
        params.filterIntensity,
    ) {
        if (params.hasColorChanges) {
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
            .piksTopBarPadding()
            .navigationBarsPadding(),
    ) {
        // Top editor toolbar (Close | Undo / Redo / Compare / Reset / Save)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = ::requestClose, enabled = !exporting) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close editor", tint = Color.White)
                }
                Text(
                    text = "Edit",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(
                    onClick = { undo() },
                    enabled = undoStack.isNotEmpty() && !exporting,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.Undo,
                        contentDescription = "Undo",
                        tint = if (undoStack.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.28f),
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = { redo() },
                    enabled = redoStack.isNotEmpty() && !exporting,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.Redo,
                        contentDescription = "Redo",
                        tint = if (redoStack.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.28f),
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (params.hasChanges) {
                    // Press & hold to compare with original unedited photo
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (comparingOriginal) accentColor.copy(alpha = 0.35f) else Color.Transparent)
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onPress = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        comparingOriginal = true
                                        tryAwaitRelease()
                                        comparingOriginal = false
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.Compare,
                            contentDescription = "Hold to compare original",
                            tint = if (comparingOriginal) accentColor else Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            commitEdit(PhotoEditParams())
                            activeAspect = CropAspectPreset.FREE
                        },
                        enabled = !exporting,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            Icons.Outlined.RestartAlt,
                            contentDescription = "Reset edits",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Spacer(Modifier.width(4.dp))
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
                sourceBitmap != null && sourceImageBitmap != null -> {
                    val bmp = sourceBitmap!!
                    val isQuarterTurn = ((params.rotationDegrees % 180) + 180) % 180 != 0
                    val rotW = if (isQuarterTurn) bmp.height else bmp.width
                    val rotH = if (isQuarterTurn) bmp.width else bmp.height
                    val baseBounds = remember(stageSize, bmp.width, bmp.height) {
                        computeFittedImageBounds(stageSize, bmp.width, bmp.height)
                    }
                    val imgBounds = remember(stageSize, rotW, rotH) {
                        computeFittedImageBounds(stageSize, rotW, rotH)
                    }
                    val targetFitRatio = if (isQuarterTurn && baseBounds.height > 0.5f) {
                        imgBounds.width / baseBounds.height
                    } else {
                        1f
                    }
                    val straightenZoom = remember(params.straightenDegrees, rotW, rotH) {
                        PhotoEditEngine.straightenAutoScale(
                            params.straightenDegrees,
                            rotW.toFloat(),
                            rotH.toFloat(),
                        )
                    }

                    // Pure GPU springs for discrete actions (Rotate / Flip / Compare / Reset)
                    val animatedRot90 by animateFloatAsState(
                        targetValue = if (comparingOriginal) 0f else cumulativeRot90,
                        animationSpec = spring(dampingRatio = 0.84f, stiffness = 340f),
                        label = "editorRot90",
                    )
                    val animatedFitRatio by animateFloatAsState(
                        targetValue = if (comparingOriginal) 1f else targetFitRatio,
                        animationSpec = spring(dampingRatio = 0.84f, stiffness = 340f),
                        label = "editorFitRatio",
                    )
                    val animatedFlipX by animateFloatAsState(
                        targetValue = if (!comparingOriginal && params.flipHorizontal) -1f else 1f,
                        animationSpec = spring(dampingRatio = 0.80f, stiffness = 360f),
                        label = "editorFlipX",
                    )
                    val animatedFlipY by animateFloatAsState(
                        targetValue = if (!comparingOriginal && params.flipVertical) -1f else 1f,
                        animationSpec = spring(dampingRatio = 0.80f, stiffness = 360f),
                        label = "editorFlipY",
                    )
                    val animatedFrameW by animateFloatAsState(
                        targetValue = if (comparingOriginal) baseBounds.width else imgBounds.width,
                        animationSpec = spring(dampingRatio = 0.84f, stiffness = 340f),
                        label = "editorFrameW",
                    )
                    val animatedFrameH by animateFloatAsState(
                        targetValue = if (comparingOriginal) baseBounds.height else imgBounds.height,
                        animationSpec = spring(dampingRatio = 0.84f, stiffness = 340f),
                        label = "editorFrameH",
                    )

                    // Straighten tracks finger 1:1 on GPU while dragging (zero spring lag/stutter),
                    // and springs smoothly on tap-to-reset, Undo/Redo, or Compare.
                    val settledStraighten by animateFloatAsState(
                        targetValue = if (comparingOriginal) 0f else params.straightenDegrees,
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                        label = "straightenRot",
                    )
                    val settledStraightenZoom by animateFloatAsState(
                        targetValue = if (comparingOriginal) 1f else straightenZoom,
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                        label = "straightenZoom",
                    )
                    val liveStraighten = if (straighteningActive && !comparingOriginal) params.straightenDegrees else settledStraighten
                    val liveStraightenZoom = if (straighteningActive && !comparingOriginal) straightenZoom else settledStraightenZoom
                    val vignetteAlpha = if (comparingOriginal) 0f else (params.vignette.coerceIn(0f, 100f) / 100f)

                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        // Clipped photo frame matches the exact rotated photo bounds so straightening
                        // rotates cleanly inside the frame with zero corner bleed
                        val frameWdp = with(density) { animatedFrameW.coerceAtLeast(1f).toDp() }
                        val frameHdp = with(density) { animatedFrameH.coerceAtLeast(1f).toDp() }
                        val baseWdp = with(density) { baseBounds.width.coerceAtLeast(1f).toDp() }
                        val baseHdp = with(density) { baseBounds.height.coerceAtLeast(1f).toDp() }

                        Box(
                            modifier = Modifier
                                .size(width = frameWdp, height = frameHdp)
                                .clipToBounds(),
                            contentAlignment = Alignment.Center,
                        ) {
                            // Outer GPU layer: fine straighten + auto-zoom
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        rotationZ = liveStraighten
                                        scaleX = liveStraightenZoom
                                        scaleY = liveStraightenZoom
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                // Middle GPU layer: H/V flip in post-rotation screen axes
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            scaleX = animatedFlipX
                                            scaleY = animatedFlipY
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    // Inner GPU layer: static source bitmap rotated by 90° steps & scaled to fit
                                    Image(
                                        bitmap = sourceImageBitmap,
                                        contentDescription = if (comparingOriginal) "Original photo" else "Photo preview",
                                        contentScale = ContentScale.FillBounds,
                                        colorFilter = if (comparingOriginal) null else colorFilter,
                                        modifier = Modifier
                                            .size(width = baseWdp, height = baseHdp)
                                            .graphicsLayer {
                                                rotationZ = animatedRot90
                                                scaleX = animatedFitRatio
                                                scaleY = animatedFitRatio
                                            },
                                    )
                                }
                            }

                            // Live radial vignette overlay clipped inside the exact photo frame
                            if (vignetteAlpha > 0.01f) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    val r = maxOf(size.width, size.height) * 0.68f
                                    drawRect(
                                        brush = Brush.radialGradient(
                                            colorStops = arrayOf(
                                                0.40f to Color.Transparent,
                                                0.78f to Color.Black.copy(alpha = vignetteAlpha * 0.28f),
                                                1.00f to Color.Black.copy(alpha = vignetteAlpha * 0.84f),
                                            ),
                                            center = Offset(cx, cy),
                                            radius = r,
                                        ),
                                    )
                                }
                            }
                        }

                        // Live alignment grid while dragging the Straighten slider
                        androidx.compose.animation.AnimatedVisibility(
                            visible = straighteningActive && !comparingOriginal && imgBounds.width > 1f,
                            enter = fadeIn(tween(140)),
                            exit = fadeOut(tween(220)),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val gridColor = Color.White.copy(alpha = 0.42f)
                                val steps = 6
                                val imgRight = imgBounds.left + imgBounds.width
                                val imgBottom = imgBounds.top + imgBounds.height
                                for (i in 1 until steps) {
                                    val frac = i.toFloat() / steps
                                    val x = imgBounds.left + imgBounds.width * frac
                                    val y = imgBounds.top + imgBounds.height * frac
                                    drawLine(gridColor, Offset(x, imgBounds.top), Offset(x, imgBottom), strokeWidth = if (i == steps / 2) 1.5f else 0.9f)
                                    drawLine(gridColor, Offset(imgBounds.left, y), Offset(imgRight, y), strokeWidth = if (i == steps / 2) 1.5f else 0.9f)
                                }
                            }
                        }

                        // Interactive Crop Overlay
                        if (!comparingOriginal && activeTab == EditorTab.CROP && imgBounds.width > 1f && imgBounds.height > 1f) {
                            CropOverlay(
                                imageBounds = imgBounds,
                                crop = params.crop,
                                aspectRatio = activeAspect.ratio,
                                accentColor = accentColor,
                                onCropChange = { next -> params = params.copy(crop = next) },
                            )
                        } else if (!comparingOriginal && !params.crop.isFullFrame && imgBounds.width > 1f && imgBounds.height > 1f) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawCropScrim(
                                    imageBounds = imgBounds,
                                    crop = params.crop,
                                    drawGuides = false,
                                    accentColor = accentColor,
                                )
                            }
                        }

                        // Floating "ORIGINAL" badge while holding Compare
                        androidx.compose.animation.AnimatedVisibility(
                            visible = comparingOriginal,
                            enter = fadeIn(tween(120)),
                            exit = fadeOut(tween(150)),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color.Black.copy(alpha = 0.76f))
                                    .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(999.dp))
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = "ORIGINAL",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom animated studio control panel
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF141418))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                    (slideInHorizontally(tween(220)) { dir * it / 5 } + fadeIn(tween(180))) togetherWith
                        (slideOutHorizontally(tween(180)) { -dir * it / 5 } + fadeOut(tween(140)))
                },
                label = "editorTabContent",
            ) { tab ->
                when (tab) {
                    EditorTab.CROP -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            // Aspect ratio presets
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CropAspectPreset.entries.forEach { preset ->
                                    val selected = activeAspect == preset
                                    val chipBg by animateColorAsState(
                                        targetValue = if (selected) accentColor else Color.White.copy(alpha = 0.08f),
                                        animationSpec = tween(160),
                                        label = "aspectChip",
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(chipBg)
                                            .clickable {
                                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                                activeAspect = preset
                                                val bmp = sourceBitmap
                                                val isQuarter = ((params.rotationDegrees % 180) + 180) % 180 != 0
                                                val imgAspect = if (bmp != null && bmp.width > 0 && bmp.height > 0) {
                                                    if (isQuarter) bmp.height.toFloat() / bmp.width.toFloat() else bmp.width.toFloat() / bmp.height.toFloat()
                                                } else {
                                                    1f
                                                }
                                                commitEdit(
                                                    params.copy(
                                                        crop = NormalizedCropRect.forAspectRatio(imgAspect, preset.ratio),
                                                    ),
                                                )
                                            }
                                            .padding(horizontal = 13.dp, vertical = 6.dp),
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

                            // Fine Straighten slider (-45° .. +45°)
                            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Straighten",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White.copy(alpha = 0.78f),
                                    )
                                    val degText = if (abs(params.straightenDegrees) < 0.1f) {
                                        "0°"
                                    } else {
                                        "${if (params.straightenDegrees > 0) "+" else ""}${"%.1f".format(params.straightenDegrees)}°"
                                    }
                                    Text(
                                        text = degText,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (abs(params.straightenDegrees) >= 0.1f) accentColor else Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable(enabled = abs(params.straightenDegrees) >= 0.1f) {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            commitEdit(params.copy(straightenDegrees = 0f))
                                        },
                                    )
                                }
                                Slider(
                                    value = params.straightenDegrees,
                                    onValueChange = { v ->
                                        if (dragStartParams == null) dragStartParams = params
                                        straighteningActive = true
                                        val snapped = if (abs(v) < 0.35f) 0f else v
                                        if (snapped == 0f && params.straightenDegrees != 0f) {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        }
                                        params = params.copy(straightenDegrees = snapped)
                                    },
                                    onValueChangeFinished = {
                                        straighteningActive = false
                                        dragStartParams?.let { start ->
                                            if (start != params) {
                                                undoStack = (undoStack + start).takeLast(30)
                                                redoStack = emptyList()
                                            }
                                        }
                                        dragStartParams = null
                                    },
                                    valueRange = -45f..45f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = Color.White,
                                        activeTrackColor = accentColor,
                                        inactiveTrackColor = Color.White.copy(alpha = 0.2f),
                                    ),
                                    modifier = Modifier.height(34.dp),
                                )
                            }

                            // Rotate L / Rotate R / Flip H / Flip V quick actions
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
                                        commitEdit(params.rotatedLeft(), rotationStepDelta = -90f)
                                    },
                                )
                                EditorQuickAction(
                                    icon = Icons.AutoMirrored.Outlined.RotateRight,
                                    label = "Rotate R",
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        activeAspect = CropAspectPreset.FREE
                                        commitEdit(params.rotatedRight(), rotationStepDelta = 90f)
                                    },
                                )
                                EditorQuickAction(
                                    icon = Icons.Outlined.Flip,
                                    label = "Flip H",
                                    active = params.flipHorizontal,
                                    accentColor = accentColor,
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        commitEdit(params.toggledFlip())
                                    },
                                )
                                EditorQuickAction(
                                    icon = Icons.Outlined.Flip,
                                    label = "Flip V",
                                    active = params.flipVertical,
                                    accentColor = accentColor,
                                    iconRotation = 90f,
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        commitEdit(params.toggledFlipVertical())
                                    },
                                )
                            }
                        }
                    }

                    EditorTab.FILTERS -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            // Live thumbnail filter strip
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                PhotoFilterPreset.entries.forEach { preset ->
                                    val selected = params.filter == preset
                                    val cardScale by animateFloatAsState(
                                        targetValue = if (selected) 1.06f else 1f,
                                        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
                                        label = "filterScale",
                                    )
                                    val presetFilter = remember(preset) {
                                        if (preset == PhotoFilterPreset.ORIGINAL) {
                                            null
                                        } else {
                                            ColorFilter.colorMatrix(ColorMatrix(PhotoEditEngine.presetMatrixValues(preset)))
                                        }
                                    }
                                    Column(
                                        modifier = Modifier
                                            .graphicsLayer {
                                                scaleX = cardScale
                                                scaleY = cardScale
                                            }
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                commitEdit(
                                                    params.copy(
                                                        filter = preset,
                                                        filterIntensity = if (preset == PhotoFilterPreset.ORIGINAL) 1f else params.filterIntensity.coerceAtLeast(0.2f),
                                                    ),
                                                )
                                            }
                                            .padding(2.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(62.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0xFF23262E))
                                                .border(
                                                    width = if (selected) 2.dp else 1.dp,
                                                    color = if (selected) accentColor else Color.White.copy(alpha = 0.14f),
                                                    shape = RoundedCornerShape(10.dp),
                                                ),
                                        ) {
                                            filterThumbImageBitmap?.let { thumb ->
                                                Image(
                                                    bitmap = thumb,
                                                    contentDescription = preset.label,
                                                    contentScale = ContentScale.Crop,
                                                    colorFilter = presetFilter,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                            }
                                        }
                                        Text(
                                            text = preset.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) accentColor else Color.White.copy(alpha = 0.78f),
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        )
                                    }
                                }
                            }

                            // Smoothly expandable Filter Intensity slider
                            AnimatedVisibility(
                                visible = params.filter != PhotoFilterPreset.ORIGINAL,
                                enter = expandVertically(tween(180)) + fadeIn(tween(180)),
                                exit = shrinkVertically(tween(150)) + fadeOut(tween(120)),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text("Strength", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.78f))
                                        Text(
                                            "${(params.filterIntensity * 100f).roundToInt()}%",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                    Slider(
                                        value = params.filterIntensity,
                                        onValueChange = { v ->
                                            if (dragStartParams == null) dragStartParams = params
                                            params = params.copy(filterIntensity = v)
                                        },
                                        onValueChangeFinished = {
                                            dragStartParams?.let { start ->
                                                if (start != params) {
                                                    undoStack = (undoStack + start).takeLast(30)
                                                    redoStack = emptyList()
                                                }
                                            }
                                            dragStartParams = null
                                        },
                                        valueRange = 0f..1f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = Color.White,
                                            activeTrackColor = accentColor,
                                            inactiveTrackColor = Color.White.copy(alpha = 0.2f),
                                        ),
                                        modifier = Modifier.height(34.dp),
                                    )
                                }
                            }
                        }
                    }

                    EditorTab.ADJUST -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            // Auto Enhance chip + 9 adjustment channel chips
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                // 1-tap Auto Enhance magic button
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(accentColor.copy(alpha = 0.22f))
                                        .border(1.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                                        .clickable {
                                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                            commitEdit(params.autoEnhanced())
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        Icons.Outlined.AutoFixHigh,
                                        contentDescription = "Auto enhance",
                                        tint = accentColor,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = "Auto",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }

                                AdjustChannel.entries.forEach { channel ->
                                    val selected = activeAdjust == channel
                                    val modified = when (channel) {
                                        AdjustChannel.EXPOSURE -> params.exposure != 0f
                                        AdjustChannel.BRIGHTNESS -> params.brightness != 0f
                                        AdjustChannel.CONTRAST -> params.contrast != 1f
                                        AdjustChannel.SATURATION -> params.saturation != 1f
                                        AdjustChannel.WARMTH -> params.warmth != 0f
                                        AdjustChannel.TINT -> params.tint != 0f
                                        AdjustChannel.FADE -> params.fade != 0f
                                        AdjustChannel.VIGNETTE -> params.vignette != 0f
                                        AdjustChannel.SHARPEN -> params.sharpen != 0f
                                    }
                                    val chipBg by animateColorAsState(
                                        targetValue = when {
                                            selected -> accentColor
                                            modified -> accentColor.copy(alpha = 0.26f)
                                            else -> Color.White.copy(alpha = 0.08f)
                                        },
                                        animationSpec = tween(160),
                                        label = "adjustChipBg",
                                    )
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(chipBg)
                                            .clickable {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                activeAdjust = channel
                                            }
                                            .padding(horizontal = 13.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        if (modified && !selected) {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(accentColor),
                                            )
                                        }
                                        Text(
                                            text = channel.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        )
                                    }
                                }
                            }

                            // Active adjustment slider with 1-tap value reset
                            val (sliderVal, valueRange, displayText) = when (activeAdjust) {
                                AdjustChannel.EXPOSURE -> Triple(
                                    params.exposure,
                                    -100f..100f,
                                    "${if (params.exposure > 0) "+" else ""}${"%.2f".format(params.exposure / 100f)} EV",
                                )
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
                                AdjustChannel.TINT -> Triple(
                                    params.tint,
                                    -50f..50f,
                                    "${if (params.tint > 0) "+" else ""}${params.tint.roundToInt()}",
                                )
                                AdjustChannel.FADE -> Triple(
                                    params.fade,
                                    0f..100f,
                                    "${params.fade.roundToInt()}%",
                                )
                                AdjustChannel.VIGNETTE -> Triple(
                                    params.vignette,
                                    0f..100f,
                                    "${params.vignette.roundToInt()}%",
                                )
                                AdjustChannel.SHARPEN -> Triple(
                                    params.sharpen,
                                    0f..100f,
                                    "${params.sharpen.roundToInt()}%",
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(activeAdjust.label, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.78f))
                                    Text(
                                        text = displayText,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            commitEdit(
                                                when (activeAdjust) {
                                                    AdjustChannel.EXPOSURE -> params.copy(exposure = 0f)
                                                    AdjustChannel.BRIGHTNESS -> params.copy(brightness = 0f)
                                                    AdjustChannel.CONTRAST -> params.copy(contrast = 1f)
                                                    AdjustChannel.SATURATION -> params.copy(saturation = 1f)
                                                    AdjustChannel.WARMTH -> params.copy(warmth = 0f)
                                                    AdjustChannel.TINT -> params.copy(tint = 0f)
                                                    AdjustChannel.FADE -> params.copy(fade = 0f)
                                                    AdjustChannel.VIGNETTE -> params.copy(vignette = 0f)
                                                    AdjustChannel.SHARPEN -> params.copy(sharpen = 0f)
                                                },
                                            )
                                        },
                                    )
                                }
                                Slider(
                                    value = sliderVal,
                                    onValueChange = { v ->
                                        if (dragStartParams == null) dragStartParams = params
                                        params = when (activeAdjust) {
                                            AdjustChannel.EXPOSURE -> params.copy(exposure = v)
                                            AdjustChannel.BRIGHTNESS -> params.copy(brightness = v)
                                            AdjustChannel.CONTRAST -> params.copy(contrast = v)
                                            AdjustChannel.SATURATION -> params.copy(saturation = v)
                                            AdjustChannel.WARMTH -> params.copy(warmth = v)
                                            AdjustChannel.TINT -> params.copy(tint = v)
                                            AdjustChannel.FADE -> params.copy(fade = v)
                                            AdjustChannel.VIGNETTE -> params.copy(vignette = v)
                                            AdjustChannel.SHARPEN -> params.copy(sharpen = v)
                                        }
                                    },
                                    onValueChangeFinished = {
                                        dragStartParams?.let { start ->
                                            if (start != params) {
                                                undoStack = (undoStack + start).takeLast(30)
                                                redoStack = emptyList()
                                            }
                                        }
                                        dragStartParams = null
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
                    }
                }
            }

            // Bottom mode switcher (Crop | Filters | Adjust)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                EditorModePill(
                    icon = Icons.Outlined.Crop,
                    label = "Crop",
                    active = activeTab == EditorTab.CROP,
                    accentColor = accentColor,
                    modifier = Modifier.weight(1f),
                    onClick = { activeTab = EditorTab.CROP },
                )
                EditorModePill(
                    icon = Icons.Outlined.AutoAwesome,
                    label = "Filters",
                    active = activeTab == EditorTab.FILTERS,
                    accentColor = accentColor,
                    modifier = Modifier.weight(1f),
                    onClick = { activeTab = EditorTab.FILTERS },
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

    if (showDiscardConfirm) {
        PiksConfirmDialog(
            title = "Discard edits?",
            description = "You have unsaved changes to this photo. Discard them and exit?",
            confirmLabel = "Discard",
            danger = true,
            onConfirm = {
                showDiscardConfirm = false
                onClose()
            },
            onDismiss = { showDiscardConfirm = false },
        )
    }
}

@Composable
private fun EditorQuickAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean = false,
    accentColor: Color = Color.White,
    iconRotation: Float = 0f,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(
        targetValue = if (active) accentColor.copy(alpha = 0.25f) else Color.Transparent,
        animationSpec = tween(160),
        label = "quickActionBg",
    )
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (active) accentColor else Color.White,
            modifier = Modifier
                .size(21.dp)
                .graphicsLayer { rotationZ = iconRotation },
        )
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
    val bg by animateColorAsState(
        targetValue = if (active) accentColor else Color.Transparent,
        animationSpec = tween(180),
        label = "modePillBg",
    )
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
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
