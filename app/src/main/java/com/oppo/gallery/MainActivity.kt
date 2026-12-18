@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.oppo.gallery

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.List
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke as ComposeStroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

data class MediaItem(
    val id: Long,
    val uri: Uri,
    val name: String,
    val album: String,
    val isVideo: Boolean,
    val durationMs: Long
)

data class DrawStroke(
    val points: List<Offset>,
    val color: Color,
    val widthPx: Float
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    GalleryApp()
                }
            }
        }
    }
}

private fun requiredPermissions(): Array<String> {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO
        )
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
}

private fun hasMediaPermission(context: Context): Boolean {
    return requiredPermissions().any { perm ->
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }
}

private suspend fun loadDeviceMedia(context: Context): List<MediaItem> = withContext(Dispatchers.IO) {
    val result = mutableListOf<MediaItem>()
    val collection = MediaStore.Files.getContentUri("external")
    val projection = arrayOf(
        MediaStore.Files.FileColumns._ID,
        MediaStore.Files.FileColumns.DISPLAY_NAME,
        MediaStore.Files.FileColumns.BUCKET_DISPLAY_NAME,
        MediaStore.Files.FileColumns.MEDIA_TYPE,
        MediaStore.MediaColumns.DURATION
    )
    val selection =
        "${MediaStore.Files.FileColumns.MEDIA_TYPE}=? OR ${MediaStore.Files.FileColumns.MEDIA_TYPE}=?"
    val selectionArgs = arrayOf(
        MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString(),
        MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString()
    )
    val sortOrder = "${MediaStore.Files.FileColumns.DATE_ADDED} DESC"

    context.contentResolver.query(
        collection,
        projection,
        selection,
        selectionArgs,
        sortOrder
    )?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
        val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
        val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.BUCKET_DISPLAY_NAME)
        val typeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MEDIA_TYPE)
        val durationCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DURATION)

        while (cursor.moveToNext()) {
            val id = cursor.getLong(idCol)
            val mediaType = cursor.getInt(typeCol)
            val isVideo = mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
            val baseUri = if (isVideo) {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
            val uri = ContentUris.withAppendedId(baseUri, id)
            val name = cursor.getString(nameCol) ?: if (isVideo) "video_$id.mp4" else "photo_$id.jpg"
            val album = cursor.getString(bucketCol)?.takeIf { it.isNotBlank() } ?: "Другое"
            val duration = cursor.getLong(durationCol).coerceAtLeast(0L)
            result.add(MediaItem(id, uri, name, album, isVideo, duration))
        }
    }
    result
}

private suspend fun loadBitmapSampled(
    context: Context,
    uri: Uri,
    maxSide: Int
): Bitmap? = withContext(Dispatchers.IO) {
    runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        var sample = 1
        while (bounds.outWidth / sample > maxSide || bounds.outHeight / sample > maxSide) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
    }.getOrNull()
}

private suspend fun saveEditedBitmap(
    context: Context,
    sourceUri: Uri,
    strokes: List<DrawStroke>,
    viewSize: IntSize
): Boolean = withContext(Dispatchers.IO) {
    val decoded = loadBitmapSampled(context, sourceUri, 2048) ?: return@withContext false
    val mutable = decoded.copy(Bitmap.Config.ARGB_8888, true) ?: return@withContext false

    if (viewSize.width > 0 && viewSize.height > 0 && strokes.isNotEmpty()) {
        val viewW = viewSize.width.toFloat()
        val viewH = viewSize.height.toFloat()
        val bmpW = mutable.width.toFloat()
        val bmpH = mutable.height.toFloat()
        val fitScale = minOf(viewW / bmpW, viewH / bmpH)
        val drawW = bmpW * fitScale
        val drawH = bmpH * fitScale
        val left = (viewW - drawW) / 2f
        val top = (viewH - drawH) / 2f
        val bitmapCanvas = android.graphics.Canvas(mutable)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        for (stroke in strokes) {
            if (stroke.points.size < 2) continue
            paint.color = stroke.color.toArgb()
            paint.strokeWidth = stroke.widthPx / fitScale
            for (i in 1 until stroke.points.size) {
                val p1 = stroke.points[i - 1]
                val p2 = stroke.points[i]
                bitmapCanvas.drawLine(
                    (p1.x - left) / fitScale,
                    (p1.y - top) / fitScale,
                    (p2.x - left) / fitScale,
                    (p2.y - top) / fitScale,
                    paint
                )
            }
        }
    }

    val fileName = "edit_${System.currentTimeMillis()}.jpg"
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_PICTURES}/MyOppoGallery"
            )
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    }

    val resolver = context.contentResolver
    val targetUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        ?: return@withContext false

    val ok = runCatching {
        resolver.openOutputStream(targetUri)?.use { out ->
            mutable.compress(Bitmap.CompressFormat.JPEG, 92, out)
        } ?: false
    }.getOrDefault(false)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
        resolver.update(targetUri, done, null, null)
    }
    ok
}

private fun formatDuration(durationMs: Long): String {
    val totalSec = durationMs / 1000L
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.getDefault(), "%d:%02d", min, sec)
}

@Composable
fun GalleryApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var granted by remember { mutableStateOf(hasMediaPermission(context)) }
    var media by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedAlbum by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var openedItem by remember { mutableStateOf<MediaItem?>(null) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        granted = hasMediaPermission(context)
    }

    LaunchedEffect(granted) {
        if (granted) {
            media = loadDeviceMedia(context)
        }
    }

    if (openedItem != null) {
        MediaViewerScreen(
            item = openedItem!!,
            onClose = { openedItem = null },
            onSaved = {
                scope.launch {
                    media = loadDeviceMedia(context)
                }
            }
        )
        return
    }

    val filtered = remember(media, searchQuery, selectedAlbum) {
        val q = searchQuery.trim().lowercase(Locale.getDefault())
        media.filter { item ->
            val matchAlbum = selectedAlbum == null || item.album == selectedAlbum
            val matchSearch = q.isEmpty() ||
                item.name.lowercase(Locale.getDefault()).contains(q) ||
                item.album.lowercase(Locale.getDefault()).contains(q)
            matchAlbum && matchSearch
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = {
                        selectedTab = 0
                        selectedAlbum = null
                    },
                    icon = { Icon(Icons.Outlined.Home, contentDescription = "Фото") },
                    label = { Text("Фото", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = {
                        selectedTab = 1
                        selectedAlbum = null
                    },
                    icon = { Icon(Icons.Outlined.List, contentDescription = "Альбомы") },
                    label = { Text("Альбомы", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selectedAlbum != null) {
                    IconButton(onClick = { selectedAlbum = null }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Назад"
                        )
                    }
                }
                Text(
                    text = selectedAlbum ?: if (selectedTab == 0) "Фото" else "Альбомы",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Поиск по имени или альбому") },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            )

            Spacer(modifier = Modifier.height(6.dp))

            if (!granted) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Button(onClick = { launcher.launch(requiredPermissions()) }) {
                        Text("Разрешить доступ к фото и видео")
                    }
                }
            } else if (selectedTab == 1 && selectedAlbum == null) {
                val albums = remember(filtered) {
                    filtered.groupBy { it.album }.entries.toList()
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(albums, key = { it.key }) { (albumName, list) ->
                        Column(
                            modifier = Modifier.clickable { selectedAlbum = albumName }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFFEAECEF))
                            ) {
                                MediaThumbnail(item = list.first())
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = albumName,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = list.size.toString(),
                                fontSize = 12.sp,
                                color = Color.Gray,
                                maxLines = 1
                            )
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filtered, key = { "${it.isVideo}_${it.id}" }) { item ->
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .background(Color(0xFFEAECEF))
                                .clickable { openedItem = item }
                        ) {
                            MediaThumbnail(item = item)
                            if (item.isVideo) {
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(4.dp)
                                        .background(
                                            Color.Black.copy(alpha = 0.65f),
                                            RoundedCornerShape(10.dp)
                                        )
                                        .padding(horizontal = 5.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    if (item.durationMs > 0L) {
                                        Text(
                                            text = formatDuration(item.durationMs),
                                            color = Color.White,
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaThumbnail(item: MediaItem) {
    val context = LocalContext.current
    val thumb by produceState<Bitmap?>(initialValue = null, item.uri, item.isVideo) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    context.contentResolver.loadThumbnail(item.uri, android.util.Size(320, 320), null)
                } else {
                    loadBitmapSampled(context, item.uri, 320)
                }
            }.getOrNull()
        }
    }

    if (thumb != null) {
        Image(
            bitmap = thumb!!.asImageBitmap(),
            contentDescription = item.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    } else if (item.isVideo) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = "Видео",
                tint = Color.DarkGray,
                modifier = Modifier.size(36.dp)
            )
        }
    }
}
@Composable
private fun MediaViewerScreen(
    item: MediaItem,
    onClose: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val animatedScale by animateFloatAsState(targetValue = scale, label = "zoom")

    var drawMode by remember { mutableStateOf(false) }
    var brushColor by remember { mutableStateOf(Color(0xFFFF3B30)) }
    var brushWidth by remember { mutableFloatStateOf(10f) }
    var stageSize by remember { mutableStateOf(IntSize.Zero) }
    val strokes = remember { mutableStateListOf<DrawStroke>() }
    var activePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }

    val fullBitmap by produceState<Bitmap?>(initialValue = null, item.uri, item.isVideo) {
        value = if (item.isVideo) null else loadBitmapSampled(context, item.uri, 1600)
    }

    val palette = listOf(
        Color(0xFFFF3B30),
        Color(0xFFFFCC00),
        Color(0xFF34C759),
        Color(0xFF0A84FF),
        Color.White
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (item.isVideo) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        val controller = MediaController(ctx)
                        controller.setAnchorView(this)
                        setMediaController(controller)
                        setVideoURI(item.uri)
                        setOnPreparedListener { start() }
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .align(Alignment.Center)
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { stageSize = it }
                    .pointerInput(drawMode) {
                        if (!drawMode) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (scale > 1f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                    } else {
                                        scale = 2.5f
                                    }
                                }
                            )
                        }
                    }
                    .pointerInput(drawMode) {
                        if (!drawMode) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val next = (scale * zoom).coerceIn(1f, 4f)
                                scale = next
                                offset = if (next > 1f) offset + pan else Offset.Zero
                            }
                        }
                    }
            ) {
                if (fullBitmap != null) {
                    Image(
                        bitmap = fullBitmap!!.asImageBitmap(),
                        contentDescription = item.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = animatedScale,
                                scaleY = animatedScale,
                                translationX = offset.x,
                                translationY = offset.y
                            )
                    )
                }

                if (drawMode) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(brushColor, brushWidth) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        activePoints = listOf(start)
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        activePoints = activePoints + change.position
                                    },
                                    onDragEnd = {
                                        if (activePoints.size >= 2) {
                                            strokes.add(DrawStroke(activePoints, brushColor, brushWidth))
                                        }
                                        activePoints = emptyList()
                                    },
                                    onDragCancel = {
                                        activePoints = emptyList()
                                    }
                                )
                            }
                    ) {
                        val all = if (activePoints.size >= 2) {
                            strokes + DrawStroke(activePoints, brushColor, brushWidth)
                        } else {
                            strokes
                        }
                        for (stroke in all) {
                            val path = Path()
                            stroke.points.forEachIndexed { idx, pt ->
                                if (idx == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
                            }
                            drawPath(
                                path = path,
                                color = stroke.color,
                                style = ComposeStroke(
                                    width = stroke.widthPx,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "Закрыть", tint = Color.White)
            }
            if (!item.isVideo) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (drawMode) {
                        TextButton(
                            onClick = {
                                if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex)
                            }
                        ) {
                            Text("Отмена", color = Color.White)
                        }
                        TextButton(
                            onClick = {
                                scope.launch {
                                    val saved = saveEditedBitmap(context, item.uri, strokes.toList(), stageSize)
                                    Toast.makeText(
                                        context,
                                        if (saved) "Сохранено в Pictures/MyOppoGallery" else "Ошибка сохранения",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    if (saved) {
                                        strokes.clear()
                                        drawMode = false
                                        onSaved()
                                    }
                                }
                            }
                        ) {
                            Text("Сохранить", color = Color(0xFF64D2FF))
                        }
                    }
                    IconButton(
                        onClick = {
                            drawMode = !drawMode
                            if (drawMode) {
                                scale = 1f
                                offset = Offset.Zero
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Рисовать",
                            tint = if (drawMode) Color(0xFF64D2FF) else Color.White
                        )
                    }
                }
            }
        }

        if (!item.isVideo && !drawMode) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        scale = (scale - 0.5f).coerceAtLeast(1f)
                        if (scale == 1f) offset = Offset.Zero
                    }
                ) {
                    Text("−", color = Color.White, fontSize = 20.sp)
                }
                TextButton(
                    onClick = {
                        scale = 1f
                        offset = Offset.Zero
                    }
                ) {
                    Text("${(scale * 100).toInt()}%", color = Color.White)
                }
                TextButton(
                    onClick = { scale = (scale + 0.5f).coerceAtMost(4f) }
                ) {
                    Text("+", color = Color.White, fontSize = 20.sp)
                }
            }
        }

        if (!item.isVideo && drawMode) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.7f))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (color in palette) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    width = if (brushColor == color) 3.dp else 1.dp,
                                    color = if (brushColor == color) Color(0xFF64D2FF) else Color.White,
                                    shape = CircleShape
                                )
                                .clickable { brushColor = color }
                        )
                    }
                }
                Slider(
                    value = brushWidth,
                    onValueChange = { brushWidth = it },
                    valueRange = 4f..32f,
                    modifier = Modifier.fillMaxWidth(0.75f)
                )
            }
        }
    }
}


    


