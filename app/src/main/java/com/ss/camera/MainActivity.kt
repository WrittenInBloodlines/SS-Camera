package com.ss.camera

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.AspectRatio
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.video.Recording
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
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
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class MediaItem(val file: File, val date: Long, val video: Boolean) {
    val uri: Uri get() = Uri.fromFile(file)
    val name: String get() = file.name
}

private val ink = Color(0xFF090A0D)
private val panel = Color(0xE61A1C22)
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
    val prefs = remember { context.getSharedPreferences("camera_library", Context.MODE_PRIVATE) }
    val libraryDir = remember {
        File(context.getExternalFilesDir(null), "SSCamera").apply { mkdirs() }
    }

    var page by remember { mutableStateOf("Gallery") }
    var media by remember { mutableStateOf(emptyList<MediaItem>()) }
    var trashPaths by remember { mutableStateOf(prefs.getStringSet("trash", mutableSetOf())?.toSet() ?: emptySet()) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var selecting by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showFilters by remember { mutableStateOf(false) }
    var showTrash by remember { mutableStateOf(false) }
    var chooseAppBackground by remember { mutableStateOf(false) }
    val albumNamesState = remember { mutableStateOf(prefs.getStringSet("albums", mutableSetOf<String>())?.toList() ?: emptyList<String>()) }
    val groupNamesState = remember { mutableStateOf(prefs.getStringSet("album_groups", mutableSetOf<String>())?.toList() ?: emptyList<String>()) }
    var activeAlbum by remember { mutableStateOf<String?>(null) }
    var activeGroup by remember { mutableStateOf<String?>(null) }
    var albumDialog by remember { mutableStateOf(false) }
    var albumName by remember { mutableStateOf("") }
    var groupDialog by remember { mutableStateOf(false) }
    var groupName by remember { mutableStateOf("") }
    val groupAlbumSelectionState = remember { mutableStateOf<Set<String>>(emptySet()) }
    var assignAlbumDialog by remember { mutableStateOf(false) }
    var showAlbumEditDialog by remember { mutableStateOf(false) }
    var editingAlbum by remember { mutableStateOf<String?>(null) }
    var editingAlbumName by remember { mutableStateOf("") }
    val albumEditSelectionState = remember { mutableStateOf<Set<String>>(emptySet()) }
    var showGroupEditDialog by remember { mutableStateOf(false) }
    var editingGroup by remember { mutableStateOf<String?>(null) }
    var editingGroupName by remember { mutableStateOf("") }
    val groupEditSelectionState = remember { mutableStateOf<Set<String>>(emptySet()) }
    var filter by remember { mutableStateOf("Original") }
    var ratio by remember { mutableStateOf("Full") }
    var timer by remember { mutableIntStateOf(0) }
    var burst by remember { mutableIntStateOf(1) }
    var front by remember { mutableStateOf(false) }
    var videoMode by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var recordingHandle by remember { mutableStateOf<Recording?>(null) }
    var capture by remember { mutableStateOf<ImageCapture?>(null) }
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var frontFlashEnabled by remember { mutableStateOf(false) }
    var flashActive by remember { mutableStateOf(false) }
    var flashTint by remember { mutableStateOf(Color.White) }
    var flashStrength by remember { mutableFloatStateOf(0.9f) }
    var backgroundTone by remember { mutableStateOf(Color(0xFF101114)) }
    var backgroundUri by remember { mutableStateOf(prefs.getString("background_uri", null)) }
    var controlOpacity by remember { mutableFloatStateOf(0.82f) }
    var countdownNumber by remember { mutableIntStateOf(0) }
    var capturePulse by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    var cameraReady by remember { mutableStateOf(false) }

    var permissionGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        permissionGranted = result[Manifest.permission.CAMERA] == true || ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }
    val backgroundPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            backgroundUri = uri.toString()
            prefs.edit().putString("background_uri", backgroundUri).apply()
        }
    }

    fun refreshGallery() {
        media = libraryDir.listFiles()?.filter { it.isFile && it.extension.lowercase() in listOf("jpg", "jpeg", "png", "mp4") }
            ?.map { MediaItem(it, it.lastModified(), it.extension.lowercase() == "mp4") }
            ?.sortedByDescending { it.date } ?: emptyList()
    }

    fun saveTrash() {
        prefs.edit().putStringSet("trash", trashPaths).apply()
    }

    fun bindCamera(view: PreviewView) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            runCatching {
                val provider = future.get()
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
                val image = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
                val recorder = Recorder.Builder().setQualitySelector(QualitySelector.from(Quality.HD)).build()
                val video = VideoCapture.withOutput(recorder)
                provider.unbindAll()
                val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                provider.bindToLifecycle(lifecycleOwner, selector, preview, image, video)
                capture = image
                videoCapture = video
                cameraReady = true
            }.onFailure {
                cameraReady = false
                notice = "Camera could not start"
            }
        }, ContextCompat.getMainExecutor(context))
    }

    LaunchedEffect(Unit) { refreshGallery() }
    LaunchedEffect(previewView, front, permissionGranted) {
        val view = previewView
        if (view != null && permissionGranted && page == "Camera") bindCamera(view)
    }
    LaunchedEffect(recording) {
        while (recording) {
            delay(1000)
            elapsedSeconds += 1
        }
    }

    val scale by animateFloatAsState(if (capturePulse) 0.78f else 1f, tween(100), label = "capturePulse")

    MaterialTheme(colorScheme = darkColorScheme(
        background = ink, surface = panel, primary = accent, onPrimary = ink,
        onBackground = Color.White, onSurface = Color.White, secondary = muted
    )) {
        Box(Modifier.fillMaxSize().background(backgroundTone)) {
            if (backgroundUri != null && page == "Gallery") {
                AsyncImage(model = backgroundUri, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.62f)))
            }
            Scaffold(containerColor = Color.Transparent) { padding ->
                if (page == "Gallery") {
                    Column(Modifier.fillMaxSize().padding(padding)) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (selecting) "${selected.size} Selected" else "S•S Camera", fontSize = 25.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            if (selecting) {
                                TextButton(onClick = { selecting = false; selected = emptySet() }) { Text("Cancel") }
                                TextButton(onClick = {
                                    if (showTrash) {
                                        trashPaths = trashPaths - selected
                                    } else {
                                        trashPaths = trashPaths + selected
                                    }
                                    saveTrash()
                                    selecting = false
                                    selected = emptySet()
                                    refreshGallery()
                                }) { Text(if (showTrash) "Restore" else "Trash") }
                                if (!showTrash) TextButton(onClick = { assignAlbumDialog = true }) { Text("Add to album") }
                                if (showTrash) TextButton(onClick = {
                                    media.filter { selected.contains(it.file.absolutePath) }.forEach { it.file.delete() }
                                    trashPaths = trashPaths - selected
                                    saveTrash()
                                    selecting = false
                                    selected = emptySet()
                                    refreshGallery()
                                }) { Text("Delete") }
                                if (!showTrash) TextButton(onClick = {
                                    media.filter { selected.contains(it.file.absolutePath) }.forEach { item ->
                                        runCatching {
                                            item.file.copyTo(File(libraryDir, "Copy_${System.currentTimeMillis()}_${item.file.name}"))
                                        }
                                    }
                                    selecting = false
                                    selected = emptySet()
                                    refreshGallery()
                                }) { Text("Duplicate") }
                            } else {
                                IconButton(onClick = { showSettings = true }) { Icon(Icons.Default.Tune, "Settings", tint = accent) }
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = !showTrash && activeAlbum == null && activeGroup == null, onClick = { showTrash = false; activeAlbum = null; activeGroup = null }, label = { Text("All") })
                                FilterChip(selected = showTrash, onClick = { showTrash = true; activeAlbum = null; activeGroup = null }, label = { Text("Trash") })
                            }
                            if (!showTrash && !selecting) {
                                TextButton(onClick = { albumName = ""; albumDialog = true }) { Text("+ Album") }
                                TextButton(onClick = { groupName = ""; groupAlbumSelectionState.value = emptySet(); groupDialog = true }) { Text("+ Group") }
                            }
                            if (!showTrash && !selecting && activeAlbum != null) {
                                TextButton(onClick = {
                                    val name = activeAlbum!!
                                    editingAlbum = name
                                    editingAlbumName = name
                                    albumEditSelectionState.value = (prefs.getStringSet("album_items_$name", emptySet()) ?: emptySet()).toSet()
                                    showAlbumEditDialog = true
                                }) { Text("Edit album") }
                            }
                            if (!showTrash && !selecting && activeGroup != null) {
                                TextButton(onClick = {
                                    val name = activeGroup!!
                                    editingGroup = name
                                    editingGroupName = name
                                    groupEditSelectionState.value = (prefs.getStringSet("group_albums_$name", emptySet()) ?: emptySet()).toSet()
                                    showGroupEditDialog = true
                                }) { Text("Edit group") }
                            }
                        }
                        if (!showTrash && albumNamesState.value.isNotEmpty()) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                albumNamesState.value.forEach { name -> FilterChip(selected = activeAlbum == name, onClick = { activeAlbum = if (activeAlbum == name) null else name; activeGroup = null }, label = { Text(name, maxLines = 1) }) }
                            }
                        }
                        if (!showTrash && groupNamesState.value.isNotEmpty()) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                groupNamesState.value.forEach { name -> FilterChip(selected = activeGroup == name, onClick = { activeGroup = if (activeGroup == name) null else name; activeAlbum = null }, label = { Text("▦ $name", maxLines = 1) }) }
                            }
                        }
                        val visible = when {
                            showTrash -> media.filter { trashPaths.contains(it.file.absolutePath) }
                            activeAlbum != null -> {
                                val paths = prefs.getStringSet("album_items_$activeAlbum", emptySet()) ?: emptySet()
                                media.filter { it.file.absolutePath in paths && it.file.absolutePath !in trashPaths }
                            }
                            activeGroup != null -> {
                                val names = prefs.getStringSet("group_albums_$activeGroup", emptySet()) ?: emptySet()
                                val paths = names.flatMap { album -> prefs.getStringSet("album_items_$album", emptySet()) ?: emptySet() }.toSet()
                                media.filter { it.file.absolutePath in paths && it.file.absolutePath !in trashPaths }
                            }
                            else -> media.filterNot { it.file.absolutePath in trashPaths }
                        }
                        if (visible.isEmpty()) {
                            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.PhotoLibrary, null, tint = muted, modifier = Modifier.size(52.dp))
                                    Spacer(Modifier.height(12.dp))
                                    Text(if (showTrash) "Trash is empty" else "Your private gallery is empty", color = Color.White)
                                    Text("Only captures made in S•S Camera appear here", color = muted, fontSize = 12.sp)
                                }
                            }
                        } else {
                            LazyVerticalGrid(columns = GridCells.Adaptive(112.dp), contentPadding = PaddingValues(8.dp), modifier = Modifier.weight(1f)) {
                                items(visible, key = { it.file.absolutePath }) { item ->
                                    Box(Modifier.padding(4.dp).aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(panel)
                                        .combinedClickable(onClick = {
                                            if (selecting) selected = if (selected.contains(item.file.absolutePath)) selected - item.file.absolutePath else selected + item.file.absolutePath
                                            else notice = item.name
                                        }, onLongClick = { selecting = true; selected = selected + item.file.absolutePath })) {
                                        AsyncImage(model = item.uri, contentDescription = item.name, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                        if (item.video) Icon(Icons.Default.PlayCircle, null, Modifier.align(Alignment.Center).size(30.dp), tint = Color.White)
                                        if (selected.contains(item.file.absolutePath)) Box(Modifier.fillMaxSize().background(accent.copy(alpha = 0.25f)))
                                        Text(SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(item.date)),
                                            Modifier.align(Alignment.BottomStart).padding(6.dp), color = Color.White, fontSize = 10.sp)
                                    }
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { showSettings = true }) { Text("Customize", color = muted) }
                            Spacer(Modifier.weight(1f))
                            Button(onClick = {
                                page = "Camera"
                                if (!permissionGranted) permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                            }, colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ink), shape = RoundedCornerShape(50)) {
                                Icon(Icons.Default.PhotoCamera, null)
                                Spacer(Modifier.width(8.dp))
                                Text("Camera")
                            }
                        }
                    }
                } else {
                    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
                        val landscape = maxWidth > maxHeight
                        if (permissionGranted) {
                            AndroidView(factory = { ctx ->
                                PreviewView(ctx).also { view ->
                                    view.scaleType = PreviewView.ScaleType.FILL_CENTER
                                    previewView = view
                                }
                            }, modifier = Modifier.fillMaxSize())
                        } else {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Button(onClick = { permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) }) { Text("Allow camera access") }
                            }
                        }
                        // A visible crop mask makes the selected photo format obvious in the live preview.
                        val selectedAspect = when (ratio) {
                            "1:1" -> 1f
                            "9:16" -> 9f / 16f
                            "3:4" -> 3f / 4f
                            "16:9" -> 16f / 9f
                            else -> null
                        }
                        if (selectedAspect != null && maxWidth > 0.dp && maxHeight > 0.dp) {
                            val viewportAspect = maxWidth.value / maxHeight.value
                            val frameWidth: androidx.compose.ui.unit.Dp
                            val frameHeight: androidx.compose.ui.unit.Dp
                            if (selectedAspect > viewportAspect) {
                                frameWidth = maxWidth
                                frameHeight = maxWidth / selectedAspect
                            } else {
                                frameHeight = maxHeight
                                frameWidth = maxHeight * selectedAspect
                            }
                            val frameLeft = (maxWidth - frameWidth) / 2
                            val frameTop = (maxHeight - frameHeight) / 2
                            Box(Modifier.fillMaxSize()) {
                                Box(Modifier.fillMaxWidth().height(frameTop).align(Alignment.TopCenter).background(Color.Black.copy(alpha = 0.76f)))
                                Box(Modifier.fillMaxWidth().height(frameTop).align(Alignment.BottomCenter).background(Color.Black.copy(alpha = 0.76f)))
                                Box(Modifier.width(frameLeft).fillMaxHeight().align(Alignment.CenterStart).background(Color.Black.copy(alpha = 0.76f)))
                                Box(Modifier.width(frameLeft).fillMaxHeight().align(Alignment.CenterEnd).background(Color.Black.copy(alpha = 0.76f)))
                                Box(
                                    Modifier.offset(x = frameLeft, y = frameTop)
                                        .size(frameWidth, frameHeight)
                                        .border(3.dp, Color.Black)
                                        .border(1.dp, Color.White.copy(alpha = 0.95f))
                                )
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
                        Column(Modifier.fillMaxSize().padding(if (landscape) 10.dp else 16.dp), verticalArrangement = Arrangement.SpaceBetween) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { if (recording) recordingHandle?.stop(); page = "Gallery"; refreshGallery() }, modifier = Modifier.background(Color.Black.copy(alpha = controlOpacity), CircleShape)) {
                                    Icon(Icons.Default.ArrowBack, "Gallery", tint = Color.White)
                                }
                                Spacer(Modifier.weight(1f))
                                if (recording) {
                                    Text(String.format(Locale.getDefault(), "%02d:%02d", elapsedSeconds / 60, elapsedSeconds % 60),
                                        color = Color.Red, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                } else {
                                    Text(if (videoMode) "VIDEO" else "PHOTO", color = Color.White, fontSize = 12.sp, letterSpacing = 2.sp)
                                }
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
                                        Text(f, Modifier.clip(RoundedCornerShape(12.dp)).clickable { filter = f }.background(if (filter == f) accent else Color.Transparent).padding(horizontal = 8.dp, vertical = 10.dp),
                                            color = if (filter == f) ink else Color.White, fontSize = 10.sp)
                                    }
                                }
                            }
                            Spacer(Modifier.weight(1f))
                            if (countdownNumber > 0) {
                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    Text(countdownNumber.toString(), color = Color.White, fontSize = 92.sp, fontWeight = FontWeight.Light)
                                }
                            }
                            Column(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = controlOpacity), RoundedCornerShape(26.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = { videoMode = false }) { Text("PHOTO", color = if (!videoMode) accent else Color.White) }
                                    TextButton(onClick = { videoMode = true }) { Text("VIDEO", color = if (videoMode) accent else Color.White) }
                                    Spacer(Modifier.width(12.dp))
                                    Text(ratio, color = accent, fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { showSettings = true }.padding(8.dp))
                                }
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceAround) {
                                    IconButton(onClick = { page = "Gallery"; refreshGallery() }) {
                                        Icon(Icons.Default.PhotoLibrary, "Open private gallery", tint = Color.White, modifier = Modifier.size(27.dp))
                                    }
                                    Box(Modifier.size(76.dp).graphicsLayer(scaleX = scale, scaleY = scale)
                                        .clip(CircleShape)
                                        .background(if (videoMode && recording) Color.Red else if (videoMode) Color.Red.copy(alpha = 0.88f) else Color.White)
                                        .clickable(enabled = cameraReady && (!recording || videoMode)) {
                                            if (videoMode) {
                                                if (recording) {
                                                    recordingHandle?.stop()
                                                } else {
                                                    val vc = videoCapture
                                                    if (vc != null) {
                                                        elapsedSeconds = 0
                                                        val outFile = File(libraryDir, "Video_${System.currentTimeMillis()}.mp4")
                                                        val options = FileOutputOptions.Builder(outFile).build()
                                                        recordingHandle = vc.output.prepareRecording(context, options).withAudioEnabled()
                                                            .start(ContextCompat.getMainExecutor(context)) { event ->
                                                                when (event) {
                                                                    is VideoRecordEvent.Start -> recording = true
                                                                    is VideoRecordEvent.Finalize -> {
                                                                        recording = false
                                                                        if (event.hasError()) { outFile.delete(); notice = "Video could not be saved" }
                                                                        else notice = "Video saved to S•S Gallery"
                                                                        refreshGallery()
                                                                    }
                                                                }
                                                            }
                                                    }
                                                }
                                            } else {
                                                scope.launch {
                                                    if (timer > 0) {
                                                        for (n in timer downTo 1) {
                                                            countdownNumber = n
                                                            delay(1000)
                                                        }
                                                        countdownNumber = 0
                                                    }
                                                    if (front && frontFlashEnabled) {
                                                        flashActive = true
                                                        delay(240)
                                                        flashActive = false
                                                    }
                                                    val ic = capture ?: return@launch
                                                    val crop = when (ratio) {
                                                        "1:1" -> android.util.Rational(1, 1)
                                                        "9:16" -> android.util.Rational(9, 16)
                                                        "3:4" -> android.util.Rational(3, 4)
                                                        "16:9" -> android.util.Rational(16, 9)
                                                        else -> null
                                                    }
                                                    if (crop != null) {
                                                        ic.setCropAspectRatio(crop)
                                                    }
                                                    repeat(burst.coerceIn(1, 5)) { index ->
                                                        capturePulse = true
                                                        delay(110)
                                                        capturePulse = false
                                                        val photo = File(libraryDir, "Photo_${System.currentTimeMillis()}_${index + 1}.jpg")
                                                        val output = ImageCapture.OutputFileOptions.Builder(photo).build()
                                                        ic.takePicture(output, ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageSavedCallback {
                                                            override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                                                                refreshGallery()
                                                                notice = if (burst > 1) "Photo ${index + 1} of $burst saved" else "Photo saved to S•S Gallery"
                                                            }
                                                            override fun onError(error: ImageCaptureException) {
                                                                notice = "Photo could not be saved"
                                                            }
                                                        })
                                                        if (index < burst - 1) delay(240)
                                                    }
                                                }
                                            }
                                        }) { }
                                    IconButton(onClick = { front = !front; cameraReady = false }) {
                                        Icon(Icons.Default.Cameraswitch, "Switch camera", tint = Color.White, modifier = Modifier.size(27.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (showSettings) {
                ModalBottomSheet(onDismissRequest = { showSettings = false }, containerColor = panel) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(bottom = 30.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(if (page == "Camera") "Camera settings" else "Gallery appearance", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                        if (page == "Camera") {
                            Text("Timer", color = muted)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(0, 3, 5, 10).forEach { n -> FilterChip(selected = timer == n, onClick = { timer = n }, label = { Text(if (n == 0) "Off" else "${n}s") }) }
                            }
                            Text("Burst photos", color = muted)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                (1..5).forEach { n -> FilterChip(selected = burst == n, onClick = { burst = n }, label = { Text("$n") }) }
                            }
                            Text("Photo format / aspect ratio", color = muted)
                            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                listOf("Full", "1:1", "9:16", "3:4", "16:9").forEach { r ->
                                    FilterChip(selected = ratio == r, onClick = { ratio = r }, label = { Text(r) })
                                }
                            }
                            Text("Front screen flash", color = muted)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                listOf(Color.White, Color(0xFFFFD6B0), Color(0xFFB7D7FF), Color(0xFFE6C5FF)).forEach { c ->
                                    Box(Modifier.size(30.dp).clip(CircleShape).background(c).clickable { flashTint = c })
                                }
                                FilterChip(selected = frontFlashEnabled, onClick = { frontFlashEnabled = !frontFlashEnabled }, label = { Text(if (frontFlashEnabled) "On" else "Off") })
                            }
                            Text("Flash strength")
                            Slider(value = flashStrength, onValueChange = { flashStrength = it })
                            Text("Camera control opacity")
                            Slider(value = controlOpacity, onValueChange = { controlOpacity = it })
                        }
                        Text("Interface background", color = muted)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf(Color(0xFF101114), Color(0xFF202A35), Color(0xFF30251F), Color(0xFF252033)).forEach { c ->
                                Box(Modifier.size(34.dp).clip(CircleShape).background(c).clickable {
                                    backgroundTone = c
                                    backgroundUri = null
                                    prefs.edit().remove("background_uri").apply()
                                })
                            }
                        }
                        OutlinedButton(onClick = { backgroundPicker.launch(arrayOf("image/*")) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Image, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Choose image from Samsung Gallery or Files")
                        }
                        if (backgroundUri != null) {
                            TextButton(onClick = {
                                backgroundUri = null
                                prefs.edit().remove("background_uri").apply()
                            }) { Text("Remove background image") }
                        }
                        TextButton(onClick = { showSettings = false }, modifier = Modifier.align(Alignment.End)) { Text("Done") }
                    }
                }
            }

            if (chooseAppBackground) {
                val backgroundChoices = media.filter { !it.video && !trashPaths.contains(it.file.absolutePath) }
                AlertDialog(
                    onDismissRequest = { chooseAppBackground = false },
                    title = { Text("Choose S•S Gallery background") },
                    text = {
                        if (backgroundChoices.isEmpty()) {
                            Text("Your S•S Camera Gallery has no photos yet.")
                        } else {
                            LazyVerticalGrid(columns = GridCells.Adaptive(88.dp), modifier = Modifier.heightIn(max = 360.dp)) {
                                items(backgroundChoices, key = { it.file.absolutePath }) { item ->
                                    AsyncImage(
                                        model = item.uri,
                                        contentDescription = item.name,
                                        modifier = Modifier.padding(4.dp).aspectRatio(1f).clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                backgroundUri = item.uri.toString()
                                                prefs.edit().putString("background_uri", backgroundUri).apply()
                                                chooseAppBackground = false
                                                showSettings = false
                                            },
                                        contentScale = ContentScale.Crop
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { chooseAppBackground = false }) { Text("Close") } }
                )
            }
            if (albumDialog) {
                AlertDialog(onDismissRequest = { albumDialog = false }, title = { Text("Create album") },
                    text = { OutlinedTextField(value = albumName, onValueChange = { albumName = it }, label = { Text("Album name") }, singleLine = true) },
                    confirmButton = {
                        TextButton(onClick = {
                            val name = albumName.trim()
                            if (name.isNotBlank() && name !in albumNamesState.value) {
                                albumNamesState.value = (albumNamesState.value + name).sorted()
                                prefs.edit().putStringSet("albums", albumNamesState.value.toSet()).apply()
                                if (selected.isNotEmpty()) {
                                    val oldItems = prefs.getStringSet("album_items_$name", emptySet()) ?: emptySet()
                                    prefs.edit().putStringSet("album_items_$name", oldItems + selected).apply()
                                    selecting = false
                                    selected = emptySet()
                                }
                            }
                            albumName = ""
                            albumDialog = false
                        }) { Text(if (selected.isNotEmpty()) "Create and add selected" else "Create") }
                    },
                    dismissButton = { TextButton(onClick = { albumDialog = false }) { Text("Cancel") } })
            }
            if (assignAlbumDialog) {
                AlertDialog(onDismissRequest = { assignAlbumDialog = false }, title = { Text("Add selected photos to album") },
                    text = {
                        if (albumNamesState.value.isEmpty()) Text("Create an album first.")
                        else Column {
                            albumNamesState.value.forEach { name ->
                                TextButton(onClick = {
                                    val oldItems = prefs.getStringSet("album_items_$name", emptySet()) ?: emptySet()
                                    prefs.edit().putStringSet("album_items_$name", oldItems + selected).apply()
                                    assignAlbumDialog = false
                                    selecting = false
                                    selected = emptySet()
                                    activeAlbum = name
                                    activeGroup = null
                                }, modifier = Modifier.fillMaxWidth()) { Text(name, modifier = Modifier.fillMaxWidth()) }
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { assignAlbumDialog = false }) { Text("Close") } },
                    dismissButton = { TextButton(onClick = { albumName = ""; albumDialog = true; assignAlbumDialog = false }) { Text("New album") } })
            }
            if (showAlbumEditDialog) {
                val currentAlbum = editingAlbum
                val availableMedia = media.filterNot { trashPaths.contains(it.file.absolutePath) }
                AlertDialog(
                    onDismissRequest = { showAlbumEditDialog = false },
                    title = { Text("Edit album") },
                    text = {
                        Column(Modifier.heightIn(max = 440.dp)) {
                            OutlinedTextField(
                                value = editingAlbumName,
                                onValueChange = { editingAlbumName = it },
                                label = { Text("Album name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(10.dp))
                            Text("Photos and videos in this album", color = muted)
                            if (availableMedia.isEmpty()) Text("No media available.")
                            Column(Modifier.weight(1f, fill = false).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                                availableMedia.forEach { item ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(
                                            checked = item.file.absolutePath in albumEditSelectionState.value,
                                            onCheckedChange = { checked ->
                                                albumEditSelectionState.value = if (checked) {
                                                    albumEditSelectionState.value + item.file.absolutePath
                                                } else {
                                                    albumEditSelectionState.value - item.file.absolutePath
                                                }
                                            }
                                        )
                                        AsyncImage(
                                            model = item.uri,
                                            contentDescription = item.name,
                                            modifier = Modifier.size(42.dp).clip(RoundedCornerShape(7.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                        Spacer(Modifier.width(9.dp))
                                        Text(item.name, maxLines = 1)
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            val oldName = currentAlbum
                            val newName = editingAlbumName.trim()
                            if (oldName != null && newName.isNotBlank() &&
                                (newName == oldName || newName !in albumNamesState.value)
                            ) {
                                val updatedNames = (albumNamesState.value - oldName + newName).sorted()
                                val editor = prefs.edit()
                                    .putStringSet("albums", updatedNames.toSet())
                                    .putStringSet("album_items_$newName", albumEditSelectionState.value)
                                if (newName != oldName) {
                                    editor.remove("album_items_$oldName")
                                    groupNamesState.value.forEach { group ->
                                        val members = (prefs.getStringSet("group_albums_$group", emptySet()) ?: emptySet()).toMutableSet()
                                        if (members.remove(oldName)) {
                                            members.add(newName)
                                            editor.putStringSet("group_albums_$group", members)
                                        }
                                    }
                                }
                                editor.apply()
                                albumNamesState.value = updatedNames
                                activeAlbum = newName
                                notice = "Album saved"
                                showAlbumEditDialog = false
                            } else {
                                notice = if (newName.isBlank()) "Enter an album name" else "An album with that name already exists"
                            }
                        }) { Text("Save changes") }
                    },
                    dismissButton = { TextButton(onClick = { showAlbumEditDialog = false }) { Text("Cancel") } }
                )
            }
            if (showGroupEditDialog) {
                val currentGroup = editingGroup
                AlertDialog(
                    onDismissRequest = { showGroupEditDialog = false },
                    title = { Text("Edit album group") },
                    text = {
                        Column(Modifier.heightIn(max = 440.dp)) {
                            OutlinedTextField(
                                value = editingGroupName,
                                onValueChange = { editingGroupName = it },
                                label = { Text("Group name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(10.dp))
                            Text("Albums in this group", color = muted)
                            if (albumNamesState.value.isEmpty()) Text("Create albums first.")
                            Column(Modifier.weight(1f, fill = false).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                                albumNamesState.value.forEach { name ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(
                                            checked = name in groupEditSelectionState.value,
                                            onCheckedChange = { checked ->
                                                groupEditSelectionState.value = if (checked) {
                                                    groupEditSelectionState.value + name
                                                } else {
                                                    groupEditSelectionState.value - name
                                                }
                                            }
                                        )
                                        Text(name)
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            val oldName = currentGroup
                            val newName = editingGroupName.trim()
                            if (oldName != null && newName.isNotBlank() &&
                                (newName == oldName || newName !in groupNamesState.value)
                            ) {
                                val updatedNames = (groupNamesState.value - oldName + newName).sorted()
                                val editor = prefs.edit()
                                    .putStringSet("album_groups", updatedNames.toSet())
                                    .putStringSet("group_albums_$newName", groupEditSelectionState.value)
                                if (newName != oldName) editor.remove("group_albums_$oldName")
                                editor.apply()
                                groupNamesState.value = updatedNames
                                activeGroup = newName
                                notice = "Group saved"
                                showGroupEditDialog = false
                            } else {
                                notice = if (newName.isBlank()) "Enter a group name" else "A group with that name already exists"
                            }
                        }) { Text("Save changes") }
                    },
                    dismissButton = { TextButton(onClick = { showGroupEditDialog = false }) { Text("Cancel") } }
                )
            }
            if (groupDialog) {
                AlertDialog(onDismissRequest = { groupDialog = false }, title = { Text("Create album group") },
                    text = {
                        Column {
                            OutlinedTextField(value = groupName, onValueChange = { groupName = it }, label = { Text("Group name") }, singleLine = true)
                            Spacer(Modifier.height(8.dp))
                            Text("Choose albums for this group", color = muted)
                            if (albumNamesState.value.isEmpty()) Text("Create albums first.")
                            albumNamesState.value.forEach { name ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = name in groupAlbumSelectionState.value, onCheckedChange = { checked ->
                                        groupAlbumSelectionState.value = if (checked) groupAlbumSelectionState.value + name else groupAlbumSelectionState.value - name
                                    })
                                    Text(name)
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            val name = groupName.trim()
                            if (name.isNotBlank() && name !in groupNamesState.value) {
                                groupNamesState.value = (groupNamesState.value + name).sorted()
                                prefs.edit().putStringSet("album_groups", groupNamesState.value.toSet())
                                    .putStringSet("group_albums_$name", groupAlbumSelectionState.value).apply()
                            }
                            groupName = ""
                            groupAlbumSelectionState.value = emptySet()
                            groupDialog = false
                        }) { Text("Create group") }
                    },
                    dismissButton = { TextButton(onClick = { groupDialog = false }) { Text("Cancel") } })
            }
            if (notice.isNotBlank()) {
                LaunchedEffect(notice) { delay(1900); notice = "" }
                Surface(Modifier.align(Alignment.BottomCenter).padding(bottom = 86.dp), color = Color(0xEE22252C), shape = RoundedCornerShape(24.dp)) {
                    Text(notice, Modifier.padding(horizontal = 18.dp, vertical = 10.dp), color = Color.White, fontSize = 12.sp)
                }
            }
        }
    }
}
