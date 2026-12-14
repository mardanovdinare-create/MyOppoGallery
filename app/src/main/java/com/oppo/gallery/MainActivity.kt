package com.oppo.gallery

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
