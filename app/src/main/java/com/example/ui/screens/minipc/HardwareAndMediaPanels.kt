package com.example.ui.screens.minipc

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.engine.files.WorkspaceFileManager
import com.example.engine.hardware.GpsSnapshot
import com.example.engine.security.CheckStatus
import com.example.ui.ToolkitViewModel
import com.example.ui.components.CyberCard
import com.example.ui.components.CyberSectionHeader
import com.example.ui.components.KeyValueRow
import com.example.ui.components.StatusBadge
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HardwarePanel(viewModel: ToolkitViewModel) {
    val context = LocalContext.current
    val battery by viewModel.batteryTelemetry.collectAsStateWithLifecycle()
    val sensors by viewModel.container.hardware.observeLiveSensors().collectAsStateWithLifecycle(initialValue = emptyList())

    var gpsActive by remember { mutableStateOf(false) }
    var gpsSnapshot by remember { mutableStateOf<GpsSnapshot?>(null) }
    var gpsError by remember { mutableStateOf<String?>(null) }

    var pendingPhotoFile by remember { mutableStateOf<File?>(null) }
    var lastPhotoPath by remember { mutableStateOf<String?>(null) }

    var isRecording by remember { mutableStateOf(false) }
    var recElapsedSec by remember { mutableIntStateOf(0) }
    var recAmplitude by remember { mutableIntStateOf(0) }
    var lastAudioPath by remember { mutableStateOf<String?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val file = pendingPhotoFile
        if (success && file != null && file.exists()) {
            lastPhotoPath = file.absolutePath
            viewModel.refreshGallery()
            viewModel.emitToast("Foto disimpan: ${file.name}")
        } else {
            viewModel.emitToast("Pengambilan foto dibatalkan.")
        }
    }

    val camPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            runCatching {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val file = File(viewModel.container.fileManager.mediaPhotosDir, "photo_$stamp.jpg")
                pendingPhotoFile = file
                val uri = viewModel.container.fileManager.getUriForFile(file)
                cameraLauncher.launch(uri)
            }.onFailure {
                viewModel.emitToast("Kamera error: ${it.message}")
            }
        } else {
            viewModel.emitToast("Izin CAMERA ditolak oleh pengguna.")
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            viewModel.container.hardware.startAudioRecording(viewModel.container.fileManager.mediaAudioDir)
                .onSuccess {
                    isRecording = true
                    recElapsedSec = 0
                    viewModel.emitToast("Merekam suara ke ${it.name}...")
                }
                .onFailure { viewModel.emitToast("Gagal rekam mic: ${it.message}") }
        } else {
            viewModel.emitToast("Izin RECORD_AUDIO ditolak oleh pengguna.")
        }
    }

    val gpsPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            gpsActive = true
            gpsError = null
        } else {
            gpsError = "Izin lokasi ditolak."
            viewModel.emitToast("Izin GPS ditolak oleh pengguna.")
        }
    }

    LaunchedEffect(gpsActive) {
        if (gpsActive) {
            viewModel.container.hardware.observeGpsLocation().collect { res ->
                res.onSuccess {
                    gpsSnapshot = it
                    gpsError = null
                }.onFailure {
                    gpsError = it.message
                }
            }
        }
    }

    LaunchedEffect(isRecording) {
        while (isRecording) {
            delay(500)
            recAmplitude = viewModel.container.hardware.currentMaxAmplitude()
            delay(500)
            recElapsedSec++
            recAmplitude = viewModel.container.hardware.currentMaxAmplitude()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (isRecording) {
                viewModel.container.hardware.stopAudioRecording()
            }
        }
    }

    val cpuExtra = remember { viewModel.container.hardware.readCpuInfoSummary() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Camera
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "Kamera Asli",
                    subtitle = "Foto disimpan ke linux_env/media/photos/ dan tampil di Galeri",
                    icon = Icons.Rounded.CameraAlt,
                    trailing = {
                        Button(
                            onClick = {
                                val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                                    PackageManager.PERMISSION_GRANTED
                                if (hasPerm) {
                                    runCatching {
                                        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                                        val file = File(viewModel.container.fileManager.mediaPhotosDir, "photo_$stamp.jpg")
                                        pendingPhotoFile = file
                                        cameraLauncher.launch(viewModel.container.fileManager.getUriForFile(file))
                                    }.onFailure { viewModel.emitToast("Kamera error: ${it.message}") }
                                } else {
                                    camPermLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            modifier = Modifier.testTag("hw_camera_button")
                        ) { Text("Ambil Foto") }
                    }
                )
                lastPhotoPath?.let { p ->
                    Spacer(Modifier.height(8.dp))
                    AsyncImage(
                        model = File(p),
                        contentDescription = "Foto kamera terbaru",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                    )
                    Text(p, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // Microphone
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "Mikrofon Asli (MediaRecorder)",
                    subtitle = "Rekam audio AAC (.m4a) ke folder media/audio/",
                    icon = Icons.Rounded.Mic
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!isRecording) {
                        Button(
                            onClick = {
                                val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                                    PackageManager.PERMISSION_GRANTED
                                if (hasPerm) {
                                    viewModel.container.hardware.startAudioRecording(viewModel.container.fileManager.mediaAudioDir)
                                        .onSuccess {
                                            isRecording = true
                                            recElapsedSec = 0
                                        }
                                        .onFailure { viewModel.emitToast("Gagal rekam: ${it.message}") }
                                } else {
                                    micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            modifier = Modifier.testTag("hw_mic_start_button")
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Mulai Rekam")
                        }
                    } else {
                        Button(
                            onClick = {
                                isRecording = false
                                viewModel.container.hardware.stopAudioRecording()
                                    .onSuccess { f ->
                                        lastAudioPath = f?.absolutePath
                                        viewModel.refreshMediaFiles()
                                        viewModel.emitToast("Rekaman disimpan: ${f?.name}")
                                    }
                            }
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Stop (${recElapsedSec}s)")
                        }
                    }
                }
                if (isRecording) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { (recAmplitude / 32767f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Level mic: $recAmplitude", style = MaterialTheme.typography.labelSmall)
                }
                lastAudioPath?.let { p ->
                    Spacer(Modifier.height(6.dp))
                    Text("Terakhir: $p", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        // GPS Location
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "GPS Asli (LocationManager)",
                    subtitle = "Koordinat satelit/jaringan nyata dari perangkat",
                    icon = Icons.Rounded.LocationOn,
                    trailing = {
                        Button(
                            onClick = {
                                if (gpsActive) {
                                    gpsActive = false
                                } else {
                                    gpsPermLauncher.launch(
                                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                                    )
                                }
                            },
                            modifier = Modifier.testTag("hw_gps_button")
                        ) { Text(if (gpsActive) "Stop" else "Aktifkan") }
                    }
                )
                gpsError?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                gpsSnapshot?.let { g ->
                    Spacer(Modifier.height(6.dp))
                    KeyValueRow("Latitude", "%.6f".format(Locale.US, g.latitude), true)
                    KeyValueRow("Longitude", "%.6f".format(Locale.US, g.longitude), true)
                    KeyValueRow("Altitude", "%.1f m".format(Locale.US, g.altitudeMeters), true)
                    KeyValueRow("Akurasi", "±%.1f m".format(Locale.US, g.accuracyMeters), true)
                    KeyValueRow("Kecepatan", "%.2f m/s".format(Locale.US, g.speedMps), true)
                    KeyValueRow("Provider", g.provider, true)
                }
            }
        }

        // Battery & CPU
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "Baterai & CPU Asli",
                    icon = Icons.Rounded.BatteryChargingFull,
                    trailing = {
                        IconButton(onClick = { viewModel.refreshBattery() }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh battery")
                        }
                    }
                )
                battery?.let { b ->
                    KeyValueRow("Level", "${b.levelPercent}% (${b.status})", true)
                    KeyValueRow("Sumber Daya", b.pluggedSource, true)
                    KeyValueRow("Suhu", "${b.temperatureCelsius} °C", true)
                    KeyValueRow("Tegangan", "${b.voltageMv} mV", true)
                    KeyValueRow("Kesehatan / Tech", "${b.health} / ${b.technology}", true)
                }
                cpuExtra.forEach { (k, v) ->
                    KeyValueRow(k, v, true)
                }
            }
        }

        // Live Sensors
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "Sensor Gerak & Cahaya Asli",
                    subtitle = "SensorManager hardware telemetry real-time",
                    icon = Icons.Rounded.Sensors
                )
            }
        }
        items(sensors, key = { it.sensorType }) { s ->
            CyberCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.sensorType, style = MaterialTheme.typography.titleSmall)
                    StatusBadge(
                        label = if (s.available) "AKTIF" else "TIDAK ADA",
                        status = if (s.available) CheckStatus.PASS else CheckStatus.INFO
                    )
                }
                Text(s.sensorName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (s.values.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = s.values.joinToString("  |  ") { "%.2f".format(Locale.US, it) } + " ${s.unit}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
fun MediaPlayerPanel(viewModel: ToolkitViewModel) {
    val files by viewModel.mediaFiles.collectAsStateWithLifecycle()
    val pendingPath by viewModel.pendingMediaPath.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var activePath by remember { mutableStateOf<String?>(null) }
    var isVideo by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var durationMs by remember { mutableIntStateOf(0) }
    var positionMs by remember { mutableIntStateOf(0) }
    var playerError by remember { mutableStateOf<String?>(null) }

    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importFileFromUri(uri)
    }

    fun stopAndRelease() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        isPlaying = false
        positionMs = 0
        durationMs = 0
    }

    fun playFile(path: String) {
        stopAndRelease()
        playerError = null
        activePath = path
        val ext = path.substringAfterLast('.', "").lowercase()
        isVideo = ext in WorkspaceFileManager.VIDEO_EXTENSIONS
        if (!isVideo) {
            runCatching {
                val mp = MediaPlayer().apply {
                    setDataSource(path)
                    setOnErrorListener { _, what, extra ->
                        playerError = "MediaPlayer error ($what, $extra)"
                        isPlaying = false
                        true
                    }
                    setOnCompletionListener {
                        isPlaying = false
                        positionMs = 0
                    }
                    prepare()
                    start()
                }
                mediaPlayer = mp
                durationMs = mp.duration
                isPlaying = true
            }.onFailure {
                playerError = "Gagal putar audio: ${it.message}"
            }
        }
    }

    LaunchedEffect(pendingPath) {
        val p = viewModel.consumeMediaPath()
        if (!p.isNullOrBlank()) playFile(p)
    }

    LaunchedEffect(isPlaying, mediaPlayer) {
        while (isPlaying && mediaPlayer != null) {
            positionMs = runCatching { mediaPlayer?.currentPosition ?: 0 }.getOrDefault(0)
            delay(350)
        }
    }

    DisposableEffect(Unit) {
        onDispose { stopAndRelease() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "Media Player Asli (Audio & Video)",
                    subtitle = "Memutar file nyata dari workspace & Download menggunakan MediaPlayer/VideoView",
                    icon = Icons.Rounded.MusicNote,
                    trailing = {
                        IconButton(onClick = { viewModel.refreshMediaFiles() }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                        }
                    }
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { importLauncher.launch(arrayOf("audio/*", "video/*")) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Impor Audio / Video ke Workspace") }
            }
        }

        activePath?.let { path ->
            item {
                CyberCard {
                    Text(File(path).name, style = MaterialTheme.typography.titleMedium)
                    playerError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    if (isVideo) {
                        Spacer(Modifier.height(8.dp))
                        AndroidView(
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    setVideoURI(Uri.fromFile(File(path)))
                                    setMediaController(MediaController(ctx).also { it.setAnchorView(this) })
                                    setOnErrorListener { _, w, e ->
                                        playerError = "VideoView error ($w, $e)"
                                        true
                                    }
                                    start()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = { activePath = null }) { Text("Tutup Video") }
                    } else {
                        Spacer(Modifier.height(8.dp))
                        if (durationMs > 0) {
                            Slider(
                                value = positionMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                                onValueChange = {
                                    positionMs = it.toInt()
                                    mediaPlayer?.seekTo(positionMs)
                                },
                                valueRange = 0f..durationMs.toFloat()
                            )
                            Text(
                                "${positionMs / 1000}s / ${durationMs / 1000}s",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                val mp = mediaPlayer
                                if (mp != null) {
                                    if (isPlaying) {
                                        mp.pause()
                                        isPlaying = false
                                    } else {
                                        mp.start()
                                        isPlaying = true
                                    }
                                }
                            }) {
                                Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text(if (isPlaying) "Pause" else "Play")
                            }
                            OutlinedButton(onClick = {
                                stopAndRelease()
                                activePath = null
                            }) {
                                Icon(Icons.Rounded.Stop, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Stop")
                            }
                        }
                    }
                }
            }
        }

        if (files.isEmpty()) {
            item {
                CyberCard {
                    Text(
                        "Belum ada file audio/video di folder aplikasi atau Download. Rekam lewat tab Cam/GPS/Sensor atau impor file.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        } else {
            items(files, key = { it.path }) { item ->
                val isVid = item.name.substringAfterLast('.', "").lowercase() in WorkspaceFileManager.VIDEO_EXTENSIONS
                CyberCard(onClick = { playFile(item.path) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (isVid) Icons.Rounded.Videocam else Icons.Rounded.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.titleSmall)
                            Text("${item.sizeBytes / 1024} KB • ${item.path}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Play")
                    }
                }
            }
        }
    }
}

@Composable
fun GalleryPanel(viewModel: ToolkitViewModel) {
    val images by viewModel.galleryImages.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var selectedImage by remember { mutableStateOf<File?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.importFileFromUri(uri)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "Galeri Asli",
                    subtitle = "${images.size} gambar ditemukan di workspace & Download",
                    icon = Icons.Rounded.PhotoLibrary,
                    trailing = {
                        IconButton(onClick = { viewModel.refreshGallery() }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh gallery")
                        }
                    }
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        picker.launch(
                            androidx.activity.result.PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Tambah Gambar (Photo Picker)") }
            }
        }

        if (images.isEmpty()) {
            item {
                CyberCard {
                    Text(
                        "Belum ada gambar. Ambil foto dari tab Cam/GPS/Sensor atau pilih gambar lewat Photo Picker.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        } else {
            items(images.chunked(2)) { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { img ->
                        val file = File(img.path)
                        Surface(
                            onClick = { selectedImage = file },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column {
                                AsyncImage(
                                    model = file,
                                    contentDescription = img.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                )
                                Text(
                                    img.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }

    selectedImage?.let { file ->
        var scale by remember { mutableFloatStateOf(1f) }
        var offsetX by remember { mutableFloatStateOf(0f) }
        var offsetY by remember { mutableFloatStateOf(0f) }
        Dialog(
            onDismissRequest = { selectedImage = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AsyncImage(
                        model = file,
                        contentDescription = file.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    scale = (scale * zoom).coerceIn(1f, 5f)
                                    if (scale > 1f) {
                                        offsetX += pan.x
                                        offsetY += pan.y
                                    } else {
                                        offsetX = 0f
                                        offsetY = 0f
                                    }
                                }
                            }
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offsetX,
                                translationY = offsetY
                            )
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(onClick = {
                            runCatching {
                                val uri = viewModel.container.fileManager.getUriForFile(file)
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "image/*"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(send, "Share ${file.name}"))
                            }
                        }) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share image", tint = Color.White)
                        }
                        IconButton(onClick = {
                            viewModel.deleteFileItem(file.absolutePath)
                            selectedImage = null
                        }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete image", tint = Color.White)
                        }
                        IconButton(onClick = { selectedImage = null }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close viewer", tint = Color.White)
                        }
                    }
                    Text(
                        text = "${file.name} (${file.length() / 1024} KB) • Pinch untuk zoom",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(16.dp)
                    )
                }
            }
        }
    }
}
