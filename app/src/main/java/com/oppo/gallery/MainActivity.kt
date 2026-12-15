package com.oppo.gallery
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Home

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.List
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

data class PhotoItem(
    val uri: Uri,
    val name: String,
    val folder: String
)

data class StrokeLine(
    val points: List<Offset>,
    val color: Int
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                OppoGalleryApp()
            }
        }
    }
}

@Composable
fun OppoGalleryApp() {
    val context = LocalContext.current
    var photos by remember { mutableStateOf<List<PhotoItem>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedTab by remember { mutableIntStateOf(1) } // 0 = Фото, 1 = Альбомы, 2 = Обновления
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var viewerList by remember { mutableStateOf<List<PhotoItem>>(emptyList()) }
    var viewerStartIndex by remember { mutableIntStateOf(-1) }
    var editingPhoto by remember { mutableStateOf<PhotoItem?>(null) }

    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_IMAGES
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            photos = loadDevicePhotos(context)
        }
    }

    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            photos = loadDevicePhotos(context)
            viewerStartIndex = -1
            Toast.makeText(context, "Фото удалено", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(Unit) {
        launcher.launch(permission)
    }

    // ЭКРАН РЕДАКТОРА
    if (editingPhoto != null) {
        BackHandler { editingPhoto = null }
        PhotoEditorScreen(
            photo = editingPhoto!!,
            onClose = { editingPhoto = null },
            onSaved = {
                editingPhoto = null
                viewerStartIndex = -1
                photos = loadDevicePhotos(context)
            }
        )
        return
    }

    // ПОЛНОЭКРАННЫЙ ПРОСМОТР СО СВАЙПАМИ ВЛЕВО-ВПРАВО
    if (viewerStartIndex >= 0 && viewerList.isNotEmpty()) {
        BackHandler { viewerStartIndex = -1 }
        val pagerState = rememberPagerState(
            initialPage = viewerStartIndex.coerceIn(0, viewerList.lastIndex),
            pageCount = { viewerList.size }
        )
        val currentPhoto = viewerList[pagerState.currentPage]

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                AsyncImage(
                    model = viewerList[page].uri,
                    contentDescription = viewerList[page].name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Верхняя плашка с названием файла и счетчиком
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { viewerStartIndex = -1 }) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentPhoto.name,
                        color = Color.White,
                        fontSize = 14.sp,
                        maxLines = 1
                    )
                    Text(
                        text = "${pagerState.currentPage + 1} из ${viewerList.size}",
                        color = Color.LightGray,
                        fontSize = 11.sp
                    )
                }
            }

            // Нижняя панель ColorOS: Поделиться / Редактор / Удалить
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF1C1C1E).copy(alpha = 0.92f))
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { sharePhoto(context, currentPhoto.uri) }
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Поделиться", color = Color.White, fontSize = 11.sp)
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { editingPhoto = currentPhoto }
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Редактор", color = Color.White, fontSize = 11.sp)
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            val pi = MediaStore.createDeleteRequest(
                                context.contentResolver,
                                listOf(currentPhoto.uri)
                            )
                            deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                        } else {
                            context.contentResolver.delete(currentPhoto.uri, null, null)
                            photos = loadDevicePhotos(context)
                            viewerStartIndex = -1
                        }
                    }
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFFF453A))
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Удалить", color = Color(0xFFFF453A), fontSize = 11.sp)
                }
            }
        }
        return
    }

    // ВНУТРИ АЛЬБОМА
    if (selectedFolder != null) {
        BackHandler { selectedFolder = null }
        val folderPhotos = photos.filter { it.folder == selectedFolder }
                Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(selectedFolder ?: "", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = { selectedFolder = null }) {
                            Icon(Icons.Default.ArrowBack, contentDescription = null)
                        }
                    }
                )
            }
        ) { padding ->
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(folderPhotos.size) { idx ->
                    AsyncImage(
                        model = folderPhotos[idx].uri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                viewerList = folderPhotos
                                viewerStartIndex = idx
                            }
                    )
                }
            }
        }
        return
    }

    // ГЛАВНЫЙ ЭКРАН (ФОТО И АЛЬБОМЫ + ПОИСК)
    val filteredPhotos = remember(photos, searchQuery) {
        if (searchQuery.isBlank()) photos
        else photos.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
            it.folder.contains(searchQuery, ignoreCase = true)
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Home, contentDescription = null) },
                    label = { Text("Фото") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.List, contentDescription = null) },
                    label = { Text("Альбомы") }
                )
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = if (selectedTab == 0) "Фото" else "Альбомы",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Время, места, названия...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (selectedTab == 0) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(filteredPhotos.size) { idx ->
                        AsyncImage(
                            model = filteredPhotos[idx].uri,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    viewerList = filteredPhotos
                                    viewerStartIndex = idx
                                }
                        )
                    }
                }
            } else {
                val folders = remember(filteredPhotos) { filteredPhotos.groupBy { it.folder }.toList() }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(folders.size) { idx ->
                        val (folderName, list) = folders[idx]
                        Column(modifier = Modifier.clickable { selectedFolder = folderName }) {
                            AsyncImage(
                                model = list.first().uri,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(16.dp))
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(folderName, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
                            Text("${list.size}", fontSize = 12.sp, color = Color.Gray)
                        }
                    }
                }
            }
        }
    }
}

// ЭКРАН РЕДАКТОРА ФОТО (ПОВОРОТ, ЯРКОСТЬ, Ч/Б ФИЛЬТР, КИСТЬ)
@Composable
fun PhotoEditorScreen(
    photo: PhotoItem,
    onClose: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    var rotation by remember { mutableStateOf(0f) }
    var brightness by remember { mutableStateOf(0f) }
    var isGrayscale by remember { mutableStateOf(false) }
    var isDrawMode by remember { mutableStateOf(false) }
    val strokes = remember { mutableStateListOf<StrokeLine>() }
    var currentPoints by remember { mutableStateOf<List<Offset>>(emptyList()) }

    val colorMatrix = remember(brightness, isGrayscale) {
        ColorMatrix().apply {
            if (isGrayscale) setToSaturation(0f)
            val array = this.values
            array[4] = brightness
            array[9] = brightness
            array[14] = brightness
        }
    }

    Scaffold(
        containerColor = Color.Black,
        topBar = {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onClose) { Text("Закрыть", color = Color.White) }
                Text("Редактор", color = Color.White, fontWeight = FontWeight.Bold)
                Button(onClick = {
                    saveBitmapToGallery(context, photo.uri, rotation, brightness, isGrayscale)
                    Toast.makeText(context, "Сохранено в галерею!", Toast.LENGTH_SHORT).show()
                    onSaved()
                }) { Text("Сохранить") }
            }
        },
        bottomBar = {
            Column(modifier = Modifier.fillMaxWidth().background(Color(0xFF1C1C1E)).padding(16.dp)) {
                Text("Яркость", color = Color.White, fontSize = 12.sp)
                Slider(value = brightness, onValueChange = { brightness = it }, valueRange = -100f..100f)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    TextButton(onClick = { rotation = (rotation + 90f) % 360f }) {
                        Text("Поворот 90°", color = Color.White)
                    }
                    TextButton(onClick = { isGrayscale = !isGrayscale }) {
                        Text(if (isGrayscale) "Цветное" else "Ч/Б фильтр", color = Color.White)
                    }
                    TextButton(onClick = { isDrawMode = !isDrawMode }) {
                        Text(if (isDrawMode) "Кисть: ВКЛ" else "Кисть: ВЫКЛ", color = if (isDrawMode) Color.Red else Color.White)
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = photo.uri,
                contentDescription = null,
                colorFilter = ColorFilter.colorMatrix(colorMatrix),
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(rotationZ = rotation)
            )
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(isDrawMode) {
                        if (!isDrawMode) return@pointerInput
                        detectDragGestures(
                            onDragStart = { offset -> currentPoints = listOf(offset) },
                            onDrag = { change, _ ->
                                change.consume()
                                currentPoints = currentPoints + change.position
                            },
                            onDragEnd = {
                                if (currentPoints.isNotEmpty()) {
                                    strokes.add(StrokeLine(currentPoints, android.graphics.Color.RED))
                                    currentPoints = emptyList()
                                }
                            }
                        )
                    }
            ) {
                (strokes + listOf(StrokeLine(currentPoints, android.graphics.Color.RED))).forEach { line ->
                    for (i in 0 until line.points.size - 1) {
                        drawLine(
                            color = Color(line.color),
                            start = line.points[i],
                            end = line.points[i + 1],
                            strokeWidth = 10f
                        )
                    }
                }
            }
        }
    }
}

fun loadDevicePhotos(context: Context): List<PhotoItem> {
    val result = mutableListOf<PhotoItem>()
    val projection = arrayOf(
        MediaStore.Images.Media._ID,
        MediaStore.Images.Media.DISPLAY_NAME,
        MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
        MediaStore.Images.Media.SIZE
    )
    val selection = "${MediaStore.Images.Media.SIZE} > 15360"
    val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

    context.contentResolver.query(
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
        projection,
        selection,
        null,
        sortOrder
    )?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
        val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
        val folderCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)

        while (cursor.moveToNext()) {
            val id = cursor.getLong(idCol)
            val name = cursor.getString(nameCol) ?: "Фото"
            val folder = cursor.getString(folderCol) ?: "Прочее"
            if (folder.startsWith("drawable", ignoreCase = true)) continue
            val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
            result.add(PhotoItem(uri, name, folder))
        }
    }
    return result
}

fun sharePhoto(context: Context, uri: Uri) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/*"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Поделиться фото"))
}

fun saveBitmapToGallery(context: Context, uri: Uri, rotation: Float, brightness: Float, isGrayscale: Boolean) {
    try {
        val stream = context.contentResolver.openInputStream(uri) ?: return
        val original = BitmapFactory.decodeStream(stream) ?: return
        stream.close()

        val matrix = android.graphics.Matrix().apply { postRotate(rotation) }
        val rotated = Bitmap.createBitmap(original, 0, 0, original.width, original.height, matrix, true)

        val result = Bitmap.createBitmap(rotated.width, rotated.height, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(result)
        val paint = android.graphics.Paint()
        val cm = android.graphics.ColorMatrix().apply {
            if (isGrayscale) setSaturation(0f)
            val arr = array
            arr[4] = brightness
            arr[9] = brightness
            arr[14] = brightness
        }
        paint.colorFilter = android.graphics.ColorMatrixColorFilter(cm)
        canvas.drawBitmap(rotated, 0f, 0f, paint)

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "Edited_${System.currentTimeMillis()}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/MyOppoGallery")
            }
        }
        val outUri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return
        context.contentResolver.openOutputStream(outUri)?.use { out ->
            result.compress(Bitmap.CompressFormat.JPEG, 95, out)
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }
}

