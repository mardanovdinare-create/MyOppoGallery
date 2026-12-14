package com.oppo.gallery

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.List
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

data class PhotoItem(
    val uri: Uri,
    val name: String,
    val folder: String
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
    var selectedTab by remember { mutableIntStateOf(1) } // 0 = Фото, 1 = Альбомы
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var fullscreenPhoto by remember { mutableStateOf<PhotoItem?>(null) }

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

    LaunchedEffect(Unit) {
        launcher.launch(permission)
    }

    // Полноэкранный просмотр фото
    if (fullscreenPhoto != null) {
        BackHandler { fullscreenPhoto = null }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = fullscreenPhoto!!.uri,
                contentDescription = fullscreenPhoto!!.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
            IconButton(
                onClick = { fullscreenPhoto = null },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(16.dp)
            ) {
                Icon(Icons.Default.Close, contentDescription = "Закрыть", tint = Color.White)
            }
        }
        return
    }

    // Если открыт конкретный альбом
    if (selectedFolder != null) {
        BackHandler { selectedFolder = null }
        val folderPhotos = photos.filter { it.folder == selectedFolder }
        Scaffold(
            containerColor = Color.White,
            topBar = {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { selectedFolder = null }) {
                        Text("← Назад", color = Color(0xFF0066FF), fontSize = 16.sp)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(selectedFolder!!, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
            }
        ) { padding ->
            PhotoGrid(
                items = folderPhotos,
                padding = padding,
                onPhotoClick = { fullscreenPhoto = it }
            )
        }
        return
    }

    val filteredPhotos = remember(photos, searchQuery) {
        if (searchQuery.isBlank()) photos
        else photos.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
            it.folder.contains(searchQuery, ignoreCase = true)
        }
    }

    Scaffold(
        containerColor = Color.White,
        topBar = {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = if (selectedTab == 0) "Фото" else "Альбомы",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Время, места, названия...", fontSize = 14.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = Color(0xFFF2F3F5),
                        focusedContainerColor = Color(0xFFF2F3F5),
                        unfocusedBorderColor = Color.Transparent,
                        focusedBorderColor = Color(0xFF0066FF)
                    )
                )
            }
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Outlined.Home, contentDescription = null) },
                    label = { Text("Фото") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Outlined.List, contentDescription = null) },
                    label = { Text("Альбомы") }
                )
            }
        }
    ) { padding ->
        if (selectedTab == 0) {
            PhotoGrid(
                items = filteredPhotos,
                padding = padding,
                onPhotoClick = { fullscreenPhoto = it }
            )
        } else {
            val albums = filteredPhotos.groupBy { it.folder }.toList()
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(
                    top = padding.calculateTopPadding(),
                    bottom = padding.calculateBottomPadding() + 16.dp,
                    start = 16.dp,
                    end = 16.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(albums) { (folderName, folderItems) ->
                    Column(
                        modifier = Modifier.clickable { selectedFolder = folderName }
                    ) {
                        AsyncImage(
                            model = folderItems.first().uri,
                            contentDescription = folderName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFFF2F3F5))
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = folderName,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                        Text(
                            text = "${folderItems.size}",
                            fontSize = 11.sp,
                            color = Color.Gray
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PhotoGrid(
    items: List<PhotoItem>,
    padding: PaddingValues,
    onPhotoClick: (PhotoItem) -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(
            top = padding.calculateTopPadding(),
            bottom = padding.calculateBottomPadding() + 16.dp,
            start = 4.dp,
            end = 4.dp
        ),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        items(items) { photo ->
            AsyncImage(
                model = photo.uri,
                contentDescription = photo.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .aspectRatio(1f)
                    .background(Color(0xFFF2F3F5))
                    .clickable { onPhotoClick(photo) }
            )
        }
    }
}
fun loadDevicePhotos(context: Context): List<PhotoItem> {
    val list = mutableListOf<PhotoItem>()
    val projection = arrayOf(
        MediaStore.Images.Media._ID,
        MediaStore.Images.Media.DISPLAY_NAME,
        MediaStore.Images.Media.BUCKET_DISPLAY_NAME
    )
    val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

    context.contentResolver.query(
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
        projection, null, null, sortOrder
    )?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
        val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
        val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)

        while (cursor.moveToNext()) {
            val id = cursor.getLong(idCol)
            val name = cursor.getString(nameCol) ?: "Photo"
            val folder = cursor.getString(bucketCol) ?: "Другое"
            val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
            list.add(PhotoItem(uri, name, folder))
        }
    }
    return list
}

