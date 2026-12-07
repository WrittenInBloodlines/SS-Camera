package com.ss.camera

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executor

private data class MediaItem(val uri: String, val name: String, val date: Long, val video: Boolean)

private val ink = Color(0xFF101114)
private val panel = Color(0xFF1B1D22)
private val muted = Color(0xFF9A9DA7)
private val accent = Color(0xFFE7D8B7)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.BLACK
        window.navigationBarColor = android.graphics.Color.BLACK
        setContent { CameraApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun CameraApp() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var page by remember { mutableStateOf("Gallery") }
    var media by remember { mutableStateOf(emptyList<MediaItem>()) }
    var trashUris by remember { mutableStateOf(context.getSharedPreferences("camera_library", Context.MODE_PRIVATE).getStringSet("trash", mutableSetOf())?.toSet() ?: emptySet()) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var selecting by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showFilters by remember { mutableStateOf(false) }
    var showAlbums by remember { mutableStateOf(false) }
    var showTrash by remember { mutableStateOf(false) }
    var albumNames by remember { mutableStateOf(context.getSharedPreferences("camera_library", Context.MODE_PRIVATE).getStringSet("albums", mutableSetOf())?.toList() ?: emptyList()) }
    var albumDialog by remember { mutableStateOf(false) }
    var albumName by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("Original") }
    var ratio by remember { mutableStateOf("Full") }
    var timer by remember { mutableIntStateOf(0) }
    var burst by remember { mutableIntStateOf(1) }
    var front by remember { mutableStateOf(false) }
    var videoMode by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var recordingHandle by remember { mutableStateOf<androidx.camera.video.Recording?>(null) }
    var capture by remember { mutableStateOf<ImageCapture?>(null) }
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var camera by remember { mutableStateOf<androidx.camera.core.Camera?>(null) }
    var frontFlashEnabled by remember { mutableStateOf(false) }
    var flashActive by remember { mutableStateOf(false) }
    var flashTint by remember { mutableStateOf(Color.White) }
    var flashStrength by remember { mutableFloatStateOf(0.9f) }
    var backgroundTone by remember { mutableStateOf(Color(0xFF101114)) }
    var controlOpacity by remember { mutableFloatStateOf(0.82f) }
    var toast by remember { mutableStateOf("") }
    var permissionGranted by remember { mutableStateOf(
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    ) }
    val permissionList = if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO) else arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_EXTERNAL_STORAGE)
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permissionGranted = it[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }

    fun refreshGallery() {
        val found = mutableListOf<MediaItem>()
        val collections = listOf(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI to false,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI to true
        )
        collections.forEach { (collection, isVideo) ->
            val projection = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.DATE_ADDED)
            runCatching {
                context.contentResolver.query(collection, projection, null, null, "${MediaStore.MediaColumns.DATE_ADDED} DESC")?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                    val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                    val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val uri = android.content.ContentUris.withAppendedId(collection, id).toString()
                        found.add(MediaItem(uri, cursor.getString(nameCol) ?: "Untitled", cursor.getLong(dateCol) * 1000, isVideo))
                    }
                }
            }
        }
        media = found.sortedByDescending { it.date }
    }
    LaunchedEffect(Unit) { refreshGallery() }

    MaterialTheme(colorScheme = darkColorScheme(
        background = ink, surface = panel, primary = accent, onPrimary = ink,
        onBackground = Color.White, onSurface = Color.White, secondary = muted
    )) {
        Scaffold(containerColor = backgroundTone) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                if (page == "Gallery") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (selecting) "${selected.size} Selected" else "Gallery", fontSize = 26.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        if (selecting) {
                            TextButton(onClick = { selecting = false; selected = emptySet() }) { Text("Cancel") }
                            TextButton(onClick = {
                                if (showTrash) trashUris = trashUris - selected else trashUris = trashUris + selected
                                context.getSharedPreferences("camera_library", Context.MODE_PRIVATE).edit().putStringSet("trash", trashUris).apply()
                                selecting = false; selected = emptySet(); refreshGallery()
                            }) { Text(if (showTrash) "Restore" else "Move to Trash") }
                            if (showTrash) TextButton(onClick = {
                                media.filter { selected.contains(it.uri) }.forEach { runCatching { context.contentResolver.delete(android.net.Uri.parse(it.uri), null, null) } }
                                trashUris = trashUris - selected
                                context.getSharedPreferences("camera_library", Context.MODE_PRIVATE).edit().putStringSet("trash", trashUris).apply()
                                selecting = false; selected = emptySet(); refreshGallery()
                            }) { Text("Delete forever") }
                        } else {
                            IconButton(onClick = { showAlbums = true }) { Icon(Icons.Default.CollectionsBookmark, "Albums", tint = accent) }
                            IconButton(onClick = { showSettings = true }) { Icon(Icons.Default.MoreHoriz, "More", tint = Color.White) }
                        }
                    }
                    Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(selected = !showTrash, onClick = { showTrash = false }, label = { Text("All") })
                        FilterChip(selected = showTrash, onClick = { showTrash = true }, label = { Text("Recently Deleted") })
                        FilterChip(selected = showAlbums, onClick = { showAlbums = !showAlbums }, label = { Text("Albums") })
                    }
                    if (showAlbums) {
                        Column(Modifier.fillMaxWidth().padding(20.dp)) {
                            Text("Your albums", fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                            albumNames.forEach { name -> Text(name, Modifier.fillMaxWidth().padding(vertical = 12.dp), color = accent) }
                            OutlinedButton(onClick = { albumDialog = true }) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Create album") }
                            Text("Album groups and custom organization are coming next.", color = muted, fontSize = 12.sp)
                        }
                    } else {
                        val visible = if (showTrash) media.filter { trashUris.contains(it.uri) } else media.filterNot { trashUris.contains(it.uri) }
                        if (visible.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.PhotoLibrary, null, tint = muted, modifier = Modifier.size(52.dp))
                                    Spacer(Modifier.height(12.dp))
                                    Text(if (showTrash) "Trash is empty" else "No photos or videos yet", color = muted)
                                    Text("Your captures will appear here automatically", color = muted, fontSize = 12.sp)
                                }
                            }
                        } else {
                            LazyVerticalGrid(columns = GridCells.Adaptive(112.dp), contentPadding = PaddingValues(8.dp), modifier = Modifier.weight(1f)) {
                                items(visible, key = { it.uri }) { item ->
                                    Box(Modifier.padding(4.dp).aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(panel)
                                        .combinedClickable(onClick = {
                                            if (selecting) selected = if (selected.contains(item.uri)) selected - item.uri else selected + item.uri
                                            else toast = item.name
                                        }, onLongClick = { selecting = true; selected = selected + item.uri })) {
                                        AsyncImage(model = item.uri, contentDescription = item.name, modifier = Modifier.fillMaxSize())
                                        if (item.video) Icon(Icons.Default.PlayCircle, null, Modifier.align(Alignment.Center).size(30.dp), tint = Color.White)
                                        if (selected.contains(item.uri)) Box(Modifier.fillMaxSize().background(accent.copy(alpha = 0.25f)))
                                        Text(if (selected.contains(item.uri)) "✓" else SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(item.date)),
                                            Modifier.align(Alignment.BottomStart).padding(6.dp), color = Color.White, fontSize = 10.sp)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { showSettings = true }) { Icon(Icons.Default.MoreHoriz, "Gallery options", tint = muted) }
                        Spacer(Modifier.weight(1f))
                        Button(onClick = { page = "Camera"; if (!permissionGranted) permissionLauncher.launch(permissionList) },
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ink), shape = RoundedCornerShape(50)) {
                            Icon(Icons.Default.PhotoCamera, null); Spacer(Modifier.width(8.dp)); Text("Camera")
                        }
                    }
                } else {
                    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
                        val landscape = maxWidth > maxHeight
                        var previewView by remember { mutableStateOf<PreviewView?>(null) }
                        if (permissionGranted) {
                            AndroidView(factory = { ctx ->
                                PreviewView(ctx).also { view ->
                                    view.scaleType = PreviewView.ScaleType.FILL_CENTER
                                    previewView = view
                                    val future = ProcessCameraProvider.getInstance(ctx)
                                    future.addListener({
                                        val provider = future.get()
                                        val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
                                        val imageCapture = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
                                        val recorder = Recorder.Builder().setQualitySelector(QualitySelector.from(Quality.HD)).build()
                                        val video = VideoCapture.withOutput(recorder)
                                        try {
                                            provider.unbindAll()
                                            val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                                            camera = provider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture, video)
                                            capture = imageCapture
                                            videoCapture = video
                                        } catch (_: Exception) { toast = "Camera unavailable" }
                                    }, ContextCompat.getMainExecutor(ctx))
                                }
                            }, modifier = Modifier.fillMaxSize())
                        } else {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Button(onClick = { permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) }) { Text("Allow camera access") }
                            }
                        }
                        val tint = when (filter) {
                            "Violet" -> Color(0xFF9B55D6).copy(alpha = 0.18f)
                            "Warm" -> Color(0xFFFFB45C).copy(alpha = 0.16f)
                            "Cool" -> Color(0xFF62A9FF).copy(alpha = 0.16f)
                            "Mono" -> Color.Gray.copy(alpha = 0.20f)
                            "Dream" -> Color(0xFFFF8FCB).copy(alpha = 0.14f)
                            else -> Color.Transparent
                        }
                        Box(Modifier.fillMaxSize().background(tint))
                        if (flashActive) Box(Modifier.fillMaxSize().background(flashTint.copy(alpha = flashStrength)))
                        Column(Modifier.fillMaxSize().padding(if (landscape) 12.dp else 18.dp), verticalArrangement = Arrangement.SpaceBetween) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { page = "Gallery"; refreshGallery() }, modifier = Modifier.background(Color.Black.copy(alpha = controlOpacity), CircleShape)) {
                                    Icon(Icons.Default.ArrowBack, "Gallery", tint = Color.White)
                                }
                                Spacer(Modifier.weight(1f))
                                Text(if (videoMode) "VIDEO" else "PHOTO", color = Color.White, fontSize = 12.sp, letterSpacing = 2.sp)
                                Spacer(Modifier.weight(1f))
                                IconButton(onClick = { showFilters = !showFilters }, modifier = Modifier.background(Color.Black.copy(alpha = controlOpacity), CircleShape)) {
                                    Icon(Icons.Default.AutoAwesome, "Filters", tint = Color.White)
                                }
                                IconButton(onClick = { showSettings = true }, modifier = Modifier.background(Color.Black.copy(alpha = controlOpacity), CircleShape)) {
                                    Icon(Icons.Default.MoreVert, "Settings", tint = Color.White)
                                }
                            }
                            if (showFilters) {
                                Row(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.78f), RoundedCornerShape(18.dp)).padding(8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                                    listOf("Original", "Warm", "Cool", "Violet", "Mono", "Dream").forEach { f ->
                                        Text(f, Modifier.clip(RoundedCornerShape(12.dp)).clickable { filter = f }.background(if (filter == f) accent else Color.Transparent).padding(horizontal = 9.dp, vertical = 10.dp), color = if (filter == f) ink else Color.White, fontSize = 11.sp)
                                    }
                                }
                            }
                            Row(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = controlOpacity), RoundedCornerShape(24.dp)).padding(horizontal = 12.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceAround) {
                                IconButton(onClick = { front = !front; camera = null; previewView?.let { view ->
                                    val future = ProcessCameraProvider.getInstance(context)
                                    future.addListener({
                                        val provider = future.get()
                                        val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
                                        val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                                        try { provider.unbindAll(); val ic = ImageCapture.Builder().build(); val rec = Recorder.Builder().setQualitySelector(QualitySelector.from(Quality.HD)).build(); val vc = VideoCapture.withOutput(rec); camera = provider.bindToLifecycle(lifecycleOwner, selector, preview, ic, vc); capture = ic; videoCapture = vc } catch (_: Exception) { toast = "Camera switch failed" }
                                    }, ContextCompat.getMainExecutor(context))
                                } }) { Icon(Icons.Default.Cameraswitch, "Switch camera", tint = Color.White) }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(ratio, color = Color.White, fontSize = 11.sp)
                                    Text("FORMAT", color = muted, fontSize = 9.sp)
                                }
                                Box(Modifier.size(68.dp).clip(CircleShape).background(Color.White).padding(5.dp).clip(CircleShape)
                                    .background(if (recording) Color.Red else Color.White).clickable {
                                        if (videoMode) {
                                            if (recording) { recordingHandle?.stop(); recording = false; recordingHandle = null; refreshGallery() }
                                            else {
                                                val vc = videoCapture
                                                if (vc != null) {
                                                    val values = ContentValues().apply { put(MediaStore.Video.Media.DISPLAY_NAME, "Camera_${System.currentTimeMillis()}.mp4"); put(MediaStore.Video.Media.MIME_TYPE, "video/mp4") }
                                                    val output = MediaStoreOutputOptions.Builder(context.contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI).setContentValues(values).build()
                                                    val pending = vc.output.prepareRecording(context, output).withAudioEnabled()
                                                    recordingHandle = pending.start(ContextCompat.getMainExecutor(context)) { event ->
                                                        if (event is VideoRecordEvent.Finalize) { recording = false; refreshGallery(); toast = if (event.hasError()) "Video could not be saved" else "Video saved" }
                                                        if (event is VideoRecordEvent.Start) recording = true
                                                    }
                                                }
                                            }
                                        } else {
                                            scope.launch {
                                                if (timer > 0) { for (n in timer downTo 1) { toast = n.toString(); delay(1000) } }
                                                if (front && frontFlashEnabled) { flashActive = true; delay(220); flashActive = false }
                                                val total = burst.coerceIn(1, 5)
                                                repeat(total) {
                                                    val ic = capture ?: return@launch
                                                    val values = ContentValues().apply {
                                                        put(MediaStore.Images.Media.DISPLAY_NAME, "Camera_${System.currentTimeMillis()}_${it + 1}.jpg")
                                                        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                                                    }
                                                    val output = ImageCapture.OutputFileOptions.Builder(context.contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values).build()
                                                    ic.takePicture(output, ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageSavedCallback {
                                                        override fun onImageSaved(result: ImageCapture.OutputFileResults) { refreshGallery(); toast = "Photo saved" }
                                                        override fun onError(error: ImageCaptureException) { toast = "Capture failed" }
                                                    })
                                                    if (total > 1) delay(250)
                                                }
                                            }
                                        }
                                    }) 
                                IconButton(onClick = { showSettings = true }) { Icon(Icons.Default.Tune, "Camera options", tint = Color.White) }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                                TextButton(onClick = { videoMode = false }) { Text("PHOTO", color = if (!videoMode) accent else Color.White) }
                                TextButton(onClick = { videoMode = true }) { Text("VIDEO", color = if (videoMode) accent else Color.White) }
                            }
                        }
                    }
                }
            }
            if (showSettings) {
                ModalBottomSheet(onDismissRequest = { showSettings = false }, containerColor = panel) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(bottom = 30.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(if (page == "Camera") "Camera settings" else "Gallery settings", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                        if (page == "Camera") {
                            Text("Timer", color = muted)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(0, 3, 5, 10).forEach { n -> FilterChip(selected = timer == n, onClick = { timer = n }, label = { Text(if (n == 0) "Off" else "${n}s") }) } }
                            Text("Burst photos", color = muted)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { (1..5).forEach { n -> FilterChip(selected = burst == n, onClick = { burst = n }, label = { Text("$n") }) } }
                            Text("Aspect ratio", color = muted)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("Full", "1:1", "9:16", "3:4", "16:9").forEach { r -> FilterChip(selected = ratio == r, onClick = { ratio = r }, label = { Text(r) }) } }
                            Text("Front screen flash", color = muted)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(Color.White, Color(0xFFFFD6B0), Color(0xFFB7D7FF), Color(0xFFE6C5FF)).forEach { c ->
                                    Box(Modifier.size(30.dp).clip(CircleShape).background(c).clickable { flashTint = c })
                                }
                                FilterChip(selected = frontFlashEnabled, onClick = { frontFlashEnabled = !frontFlashEnabled }, label = { Text(if (frontFlashEnabled) "On" else "Off") })
                            }
                            Text("Flash strength")
                            Slider(value = flashStrength, onValueChange = { flashStrength = it })
                            Text("Control panel opacity")
                            Slider(value = controlOpacity, onValueChange = { controlOpacity = it })
                        }
                        Text("Interface background", color = muted)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf(Color(0xFF101114), Color(0xFF202A35), Color(0xFF30251F), Color(0xFF252033)).forEach { c -> Box(Modifier.size(34.dp).clip(CircleShape).background(c).clickable { backgroundTone = c }) }
                        }
                        TextButton(onClick = { showSettings = false }, modifier = Modifier.align(Alignment.End)) { Text("Done") }
                    }
                }
            }
            if (albumDialog) {
                AlertDialog(onDismissRequest = { albumDialog = false }, title = { Text("New album") },
                    text = { OutlinedTextField(value = albumName, onValueChange = { albumName = it }, label = { Text("Album name") }) },
                    confirmButton = { TextButton(onClick = { if (albumName.isNotBlank()) albumNames = albumNames + albumName.trim(); context.getSharedPreferences("camera_library", Context.MODE_PRIVATE).edit().putStringSet("albums", albumNames.toSet()).apply(); albumName = ""; albumDialog = false }) { Text("Create") } },
                    dismissButton = { TextButton(onClick = { albumDialog = false }) { Text("Cancel") } })
            }
            if (toast.isNotBlank()) {
                LaunchedEffect(toast) { delay(1800); toast = "" }
                SnackbarHost(hostState = remember { SnackbarHostState() }, modifier = Modifier.padding(12.dp)) { }
            }
        }
    }
}
