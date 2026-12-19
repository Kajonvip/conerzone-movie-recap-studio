package com.kajon.conerzone

import android.content.Context
import android.content.Intent
import android.content.ContentValues
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.MediaStore
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.Effects
import androidx.media3.effect.Crop
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.ScaleAndRotateTransformation
import android.media.MediaMetadataRetriever
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Background = Color(0xFF0B0D12)
private val Surface = Color(0xFF151923)
private val Accent = Color(0xFF8B7CFF)
private val Muted = Color(0xFF9299AA)

data class MovieProject(
    val id: String,
    val name: String,
    val videoPath: String,
    val audioPath: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val transcriptText: String? = null,
    val recapText: String? = null,
    val narrationPath: String? = null,
    val subtitlePath: String? = null,
    val renderedPath: String? = null
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Background,
                surface = Surface, onBackground = Color.White, onSurface = Color.White)) {
                ConerZoneApp(ProjectStore(this), ApiKeyVault(this), ::copyMovie)
            }
        }
    }

    private fun copyMovie(uri: Uri): MovieProject {
        val displayName = contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && index >= 0) cursor.getString(index) else null
        } ?: "movie_${System.currentTimeMillis()}.mp4"
        val folder = File(filesDir, "movies").apply { mkdirs() }
        val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val destination = File(folder, "${System.currentTimeMillis()}_$safeName")
        contentResolver.openInputStream(uri)?.use { input ->
            destination.outputStream().use { output -> input.copyTo(output) }
        } ?: error("ရွေးထားတဲ့ Video ဖိုင်ကို ဖတ်လို့မရပါ။")
        return MovieProject(destination.name + destination.lastModified(), displayName, destination.absolutePath)
    }
}

@Composable
private fun ConerZoneApp(store: ProjectStore, vault: ApiKeyVault, importMovie: (Uri) -> MovieProject) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val projects = remember { mutableStateListOf<MovieProject>() }
    var selectedTab by remember { mutableStateOf("Home") }
    var selectedProject by remember { mutableStateOf<MovieProject?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var taskStatus by remember { mutableStateOf("") }
    var autoEditReport by remember { mutableStateOf<String?>(null) }
    var originalityReview by remember { mutableStateOf<String?>(null) }
    var zoomScale by remember { mutableFloatStateOf(1.0f) }
    var flipHorizontal by remember { mutableStateOf(false) }
    var autoCenterX by remember { mutableFloatStateOf(0.5f) }
    var autoCenterY by remember { mutableFloatStateOf(0.5f) }
    var autoCameraPath by remember { mutableStateOf<List<CameraCenter>>(emptyList()) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { projects.addAll(withContext(Dispatchers.IO) { store.load() }) }
    LaunchedEffect(selectedProject?.id) {
        autoEditReport = null
        originalityReview = null
        autoCameraPath = emptyList()
        autoCenterX = 0.5f
        autoCenterY = 0.5f
    }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); message = null } }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !busy) scope.launch {
            busy = true
            try {
                val project = withContext(Dispatchers.IO) { importMovie(uri) }
                withContext(Dispatchers.IO) { store.save(project) }
                projects.removeAll { it.id == project.id }
                projects.add(0, project)
                selectedProject = project
                message = "Video ကို Project ထဲ သိမ်းပြီးပါပြီ။"
            } catch (e: Exception) {
                message = e.message ?: "Video Import မအောင်မြင်ပါ။"
            } finally { busy = false }
        }
    }

    Scaffold(containerColor = Background, snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar(containerColor = Surface) {
                listOf(Triple("Home", Icons.Default.Home, "Home"),
                    Triple("Projects", Icons.Default.Collections, "Projects"),
                    Triple("Settings", Icons.Default.Settings, "Settings")).forEach { (label, icon, tab) ->
                    NavigationBarItem(selected = selectedTab == tab && selectedProject == null,
                        onClick = { selectedTab = tab; selectedProject = null },
                        icon = { Icon(icon, label) }, label = { Text(label) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = Accent,
                            selectedTextColor = Accent, indicatorColor = Accent.copy(alpha = .15f),
                            unselectedIconColor = Muted, unselectedTextColor = Muted))
                }
            }
        }) { padding ->
        val current = selectedProject
        if (current != null) {
            ProjectDetailScreen(current, Modifier.padding(padding), busy, taskStatus, zoomScale, flipHorizontal,
                autoCenterX, autoCenterY, autoCameraPath.size, originalityReview, { zoomScale = it }, { flipHorizontal = it }, { selectedProject = null }, {
                if (!busy) scope.launch {
                    busy = true
                    try {
                        taskStatus = "Media3 ဖြင့် Audio ကို AAC ပြောင်းနေသည်..."
                        val audio = extractAudioAsAac(context, current.videoPath)
                        val updated = current.copy(audioPath = audio)
                        withContext(Dispatchers.IO) { store.save(updated) }
                        val index = projects.indexOfFirst { it.id == updated.id }
                        if (index >= 0) projects[index] = updated
                        selectedProject = updated
                        message = "Audio ကို AAC/M4A ဖိုင်အဖြစ် ပြောင်းထုတ်ပြီးပါပြီ။"
                    } catch (e: Exception) { message = e.message ?: "Audio ထုတ်ယူမရပါ။" }
                    finally { busy = false; taskStatus = "" }
                }
            }, onTranscribe = {
                val key = vault.assemblyAiKey()
                if (key.isBlank()) message = "Settings ထဲမှာ AssemblyAI API Key ထည့်ပါ။"
                else if (!busy && current.audioPath != null) scope.launch {
                    busy = true; taskStatus = "AssemblyAI Transcription လုပ်နေသည်..."
                    try {
                        val transcript = withContext(Dispatchers.IO) {
                            AiServices.transcribe(File(current.audioPath), key) { status ->
                                scope.launch { taskStatus = status }
                            }
                        }
                        val updated = current.copy(transcriptText = transcript, recapText = null, narrationPath = null, subtitlePath = null, renderedPath = null)
                        withContext(Dispatchers.IO) { store.save(updated) }
                        val index = projects.indexOfFirst { it.id == updated.id }
                        if (index >= 0) projects[index] = updated
                        selectedProject = updated
                        message = "Transcript ရရှိပါပြီ။"
                    } catch (e: Exception) { message = e.message ?: "Transcription မအောင်မြင်ပါ။" }
                    finally { busy = false; taskStatus = "" }
                }
            }, onGenerateRecap = {
                val key = vault.geminiKey()
                if (key.isBlank()) message = "Settings ထဲမှာ Gemini API Key ထည့်ပါ။"
                else if (!busy && !current.transcriptText.isNullOrBlank()) scope.launch {
                    busy = true; taskStatus = "Gemini မြန်မာ Recap ရေးသားနေသည်..."
                    try {
                        val recap = withContext(Dispatchers.IO) {
                            AiServices.generateMyanmarRecap(current.transcriptText, key) { status ->
                                scope.launch { taskStatus = status }
                            }
                        }
                        val updated = current.copy(recapText = recap, narrationPath = null, subtitlePath = null, renderedPath = null)
                        originalityReview = null
                        withContext(Dispatchers.IO) { store.save(updated) }
                        val index = projects.indexOfFirst { it.id == updated.id }
                        if (index >= 0) projects[index] = updated
                        selectedProject = updated
                        message = "မြန်မာ Movie Recap ရေးသားပြီးပါပြီ။"
                    } catch (e: Exception) { message = e.message ?: "Gemini Recap မအောင်မြင်ပါ။" }
                    finally { busy = false; taskStatus = "" }
                }
            }, onReviewOriginality = {
                val key = vault.geminiKey()
                val script = current.recapText.orEmpty()
                if (key.isBlank()) message = "Settings ထဲမှာ Gemini API Key ထည့်ပါ။"
                else if (script.isBlank()) message = "အရင်ဆုံး Recap Script ရေးသားပါ။"
                else if (!busy) scope.launch {
                    busy = true
                    taskStatus = "Originality Review လုပ်နေသည်..."
                    try {
                        val review = withContext(Dispatchers.IO) {
                            AiServices.reviewRecapOriginality(script, key) { status ->
                                scope.launch { taskStatus = status }
                            }
                        }
                        originalityReview = review
                        message = "Recap Originality Review ပြီးပါပြီ။"
                    } catch (e: Exception) {
                        message = e.message ?: "Originality Review မအောင်မြင်ပါ။"
                    } finally { busy = false; taskStatus = "" }
                }
            }, onGenerateVoiceSubtitle = {
                val script = current.recapText.orEmpty()
                if (script.isBlank()) message = "အရင်ဆုံး မြန်မာ Recap ရေးသားပါ။"
                else if (!busy) scope.launch {
                    busy = true
                    taskStatus = "မြန်မာအသံနှင့် Subtitle ဖန်တီးနေသည်..."
                    try {
                        val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
                        val base = current.id.replace(Regex("[^A-Za-z0-9_-]"), "_")
                        val voiceFile = File(exportDir, "${base}_myanmar_voice.wav")
                        val subtitleFile = File(exportDir, "${base}_myanmar.srt")
                        var narrationPath = current.narrationPath
                        var voiceError: String? = null
                        taskStatus = "မြန်မာအသံဖိုင် ဖန်တီးနေသည်..."
                        try {
                            narrationPath = VoiceSubtitleService.createMyanmarVoice(context, script, voiceFile)
                        } catch (voiceException: Exception) {
                            voiceError = voiceException.message ?: "မြန်မာ TTS အသံမထုတ်နိုင်ပါ။"
                        }
                        // Prefer SRT timing scaled to the real generated WAV duration.
                        // Keep an estimated SRT fallback when this device has no Burmese TTS voice.
                        val subtitlePath = withContext(Dispatchers.IO) {
                            val narration = narrationPath?.let(::File)
                            if (narration != null && narration.exists()) {
                                VoiceSubtitleService.createTimedSrt(script, narration, subtitleFile)
                            } else {
                                VoiceSubtitleService.createEstimatedSrt(script, subtitleFile)
                            }
                        }
                        val updated = current.copy(narrationPath = narrationPath, subtitlePath = subtitlePath, renderedPath = null)
                        withContext(Dispatchers.IO) { store.save(updated) }
                        val index = projects.indexOfFirst { it.id == updated.id }
                        if (index >= 0) projects[index] = updated
                        selectedProject = updated
                        message = if (narrationPath != null && voiceError == null) {
                            "မြန်မာအသံဖိုင်နှင့် SRT Subtitle ဖန်တီးပြီးပါပြီ။"
                        } else {
                            "SRT Subtitle ဖန်တီးပြီးပါပြီ။ Voice မရပါ - ${voiceError ?: "မြန်မာ TTS မရနိုင်ပါ။"}"
                        }
                    } catch (e: Exception) {
                        message = e.message ?: "Voice / Subtitle ဖန်တီးမရပါ။"
                    } finally { busy = false; taskStatus = "" }
                }
            }, onExportMp4 = {
                val narration = current.narrationPath?.let(::File)
                if (narration == null || !narration.exists()) {
                    message = "အရင်ဆုံး Burmese Voice ဖန်တီးပါ။"
                } else if (!busy) scope.launch {
                    busy = true
                    taskStatus = "Video နှင့် မြန်မာ Voice ကို MP4 အဖြစ် ပေါင်းနေသည်..."
                    try {
                        val output = withContext(Dispatchers.IO) {
                            renderRecapMp4(context, current.videoPath, narration.absolutePath, current.subtitlePath, current.id, zoomScale, flipHorizontal, autoCenterX, autoCenterY, autoCameraPath)
                        }
                        val updated = current.copy(renderedPath = output)
                        withContext(Dispatchers.IO) { store.save(updated) }
                        val index = projects.indexOfFirst { it.id == updated.id }
                        if (index >= 0) projects[index] = updated
                        selectedProject = updated
                        message = "MP4 Export ပြီးပါပြီ။ SRT စာတန်းကို MP4 ထဲတွင် ထည့်ထားပြီး SRT ဖိုင်ကိုလည်း သီးခြားအသုံးပြုနိုင်ပါတယ်။"
                    } catch (e: Exception) {
                        message = e.message ?: "MP4 Export မအောင်မြင်ပါ။"
                    } finally { busy = false; taskStatus = "" }
                }
            }, onSaveShareMp4 = {
                val rendered = current.renderedPath
                if (rendered.isNullOrBlank() || !File(rendered).exists()) {
                    message = "အရင်ဆုံး MP4 Export လုပ်ပါ။"
                } else {
                    try {
                        message = saveAndShareMp4(context, rendered)
                    } catch (e: Exception) {
                        message = e.message ?: "MP4 ကို Save/Share မလုပ်နိုင်ပါ။"
                    }
                }
            }, autoEditReport = autoEditReport, onAnalyzeAutoEdit = {
                if (!busy) scope.launch {
                    busy = true
                    autoEditReport = null
                    autoCameraPath = emptyList()
                    autoCenterX = 0.5f
                    autoCenterY = 0.5f
                    taskStatus = "Video frames များကို AI က စစ်ဆေးနေသည်..."
                    try {
                        val analysis = withContext(Dispatchers.IO) {
                            AutoEditService.analyzeCharacterTracking(current.videoPath) { status ->
                                scope.launch { taskStatus = status }
                            }
                        }
                        autoEditReport = analysis.report
                        autoCameraPath = DynamicCameraPath.smooth(analysis.selectedPath)
                        if (autoCameraPath.isNotEmpty()) {
                            val finalCenter = autoCameraPath.last()
                            autoCenterX = finalCenter.x
                            autoCenterY = finalCenter.y
                        }
                        message = "AI tracking ရလဒ်အရ Export framing ကို သတ်မှတ်ပြီးပါပြီ။"
                    } catch (e: Exception) {
                        message = e.message ?: "AI tracking analysis မအောင်မြင်ပါ။"
                    } finally { busy = false; taskStatus = "" }
                }
            })
        } else when (selectedTab) {
            "Settings" -> SettingsScreen(Modifier.padding(padding), vault)
            "Projects" -> ProjectsScreen(projects, Modifier.padding(padding)) { selectedProject = it }
            else -> HomeScreen(projects, Modifier.padding(padding), busy,
                { picker.launch(arrayOf("video/*")) }, { selectedProject = it })
        }
    }
}

@Composable
private fun HomeScreen(projects: List<MovieProject>, modifier: Modifier, busy: Boolean,
    onImport: () -> Unit, onOpen: (MovieProject) -> Unit) {
    LazyColumn(modifier.fillMaxSize().background(Background),
        contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item {
            Text("CONERZONE", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Spacer(Modifier.height(7.dp))
            Text("Movie Recap Studio", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
            Text("Turn movies into stories worth watching.", color = Muted, fontSize = 14.sp)
        }
        item {
            Column(Modifier.fillMaxWidth().background(Surface, RoundedCornerShape(22.dp)).padding(20.dp)) {
                Text("START A NEW PROJECT", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Text("Bring your movie.", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text("Import a video and preview it inside ConerZone.", color = Muted, fontSize = 13.sp)
                Spacer(Modifier.height(18.dp))
                Button(onClick = onImport, enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(15.dp), colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
                    if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                    else { Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Import Movie") }
                }
            }
        }
        item { Text("YOUR RECENT PROJECTS", color = Color.White, fontWeight = FontWeight.Bold) }
        if (projects.isEmpty()) item { Text("Movie Import လုပ်ပြီးရင် Project တွေ ဒီနေရာမှာ ပေါ်လာပါမယ်။", color = Muted) }
        else items(projects.take(3), key = { it.id }) { ProjectRow(it, Modifier.clickable { onOpen(it) }) }
        item {
            Text("RECAP WORKFLOW", color = Color.White, fontWeight = FontWeight.Bold)
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                WorkflowStep("01", "Import & preview video", "Video ကို App ထဲမှာ ကြည့်ရန်", true)
                WorkflowStep("02", "Extract audio", "AAC အသံကို M4A အဖြစ် ထုတ်ရန်", true)
                WorkflowStep("03", "Transcribe & AI recap", "Speech-to-text နှင့် မြန်မာ Recap", false)
                WorkflowStep("04", "Voice & subtitles", "မြန်မာအသံနှင့် စာတန်းထိုး", false)
                WorkflowStep("05", "Export video", "နောက်ဆုံး MP4 ဖိုင်ထုတ်ရန်", false)
            }
        }
        item { Text("လက်ရှိအဆင့်တွင် Video Preview၊ Project History နှင့် Media3 Audio Conversion ကို ထည့်သွင်းထားသည်။", color = Muted, fontSize = 11.sp) }
    }
}

@Composable
private fun ProjectRow(project: MovieProject, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().background(Surface, RoundedCornerShape(15.dp)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.FolderOpen, null, tint = Accent, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(project.name, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(if (project.audioPath == null) "Video imported · Audio not extracted" else "Video + Audio ready",
                color = Muted, fontSize = 11.sp)
        }
        Icon(Icons.Default.PlayArrow, null, tint = Accent)
    }
}

@Composable
private fun ProjectDetailScreen(project: MovieProject, modifier: Modifier, busy: Boolean, taskStatus: String,
    zoomScale: Float, flipHorizontal: Boolean, autoCenterX: Float, autoCenterY: Float,
    trackingPointCount: Int, originalityReview: String?, onZoomChange: (Float) -> Unit, onFlipChange: (Boolean) -> Unit,
    onBack: () -> Unit, onExtract: () -> Unit, onTranscribe: () -> Unit, onGenerateRecap: () -> Unit,
    onReviewOriginality: () -> Unit, onGenerateVoiceSubtitle: () -> Unit, onExportMp4: () -> Unit,
    onSaveShareMp4: () -> Unit, autoEditReport: String?, onAnalyzeAutoEdit: () -> Unit) {
    Column(modifier.fillMaxSize().background(Background).verticalScroll(rememberScrollState()).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back", tint = Color.White) }
            Text("Project Preview", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(10.dp))
        VideoPreview(project.videoPath)
        Spacer(Modifier.height(14.dp))
        Text(project.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
        Text("Imported ${SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(project.createdAt))}",
            color = Muted, fontSize = 11.sp)
        Spacer(Modifier.height(18.dp))
        Text("AI AUTO EDIT ANALYSIS", color = Color.White, fontWeight = FontWeight.Bold)
        Text("AI က video frame များကို စစ်ဆေးပြီး tracking ရနိုင်သော object များနှင့် framing အကြံပြုချက် ထုတ်ပေးမည်။",
            color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(9.dp))
        Button(onClick = onAnalyzeAutoEdit, enabled = !busy,
            modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
            Text("Analyze Objects & Camera Tracking")
        }
        autoEditReport?.let { report ->
            Spacer(Modifier.height(10.dp))
            Text(report, color = Color.White, fontSize = 12.sp, lineHeight = 18.sp)
        }
        Spacer(Modifier.height(18.dp))
        Text("VIDEO EFFECTS", color = Color.White, fontWeight = FontWeight.Bold)
        Text("Export လုပ်ချိန်တွင် Zoom၊ Flip နှင့် AI Tracking မှရသော framing center ကို အသုံးပြုမည်။", color = Muted, fontSize = 12.sp)
        Text("AI framing center: X " + String.format(Locale.US, "%.2f", autoCenterX) + " · Y " + String.format(Locale.US, "%.2f", autoCenterY), color = Muted, fontSize = 11.sp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Zoom ${String.format(Locale.US, "%.2f", zoomScale)}x", color = Color.White, modifier = Modifier.weight(1f))
            TextButton(onClick = { onZoomChange(1.0f) }) { Text("Reset") }
        }
        Slider(value = zoomScale, onValueChange = onZoomChange, valueRange = 1.0f..1.6f)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Horizontal Flip (Mirror)", color = Color.White, modifier = Modifier.weight(1f))
            Switch(checked = flipHorizontal, onCheckedChange = onFlipChange)
        }
        Text(if (trackingPointCount > 1) "Dynamic camera path: $trackingPointCount tracking points · Export တစ်လျှောက် framing ကို အပိုင်းလိုက် ပြောင်းလဲမည်။"
            else "Tracking point မလုံလောက်ပါက Export တွင် သတ်မှတ်ထားသော static framing ကို အသုံးပြုမည်။",
            color = Muted, fontSize = 11.sp)
        Spacer(Modifier.height(18.dp))
        Text("AUDIO EXTRACTION", color = Color.White, fontWeight = FontWeight.Bold)
        Text(if (project.audioPath == null) "Video ထဲက Audio ကို AAC/M4A အဖြစ် ပြောင်းထုတ်ပါ။"
            else "Extracted: ${File(project.audioPath).name}", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(12.dp))
        Button(onClick = onExtract, enabled = !busy && project.audioPath == null,
            modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
            if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
            else Text(if (project.audioPath == null) "Convert Audio to M4A" else "Audio Extracted")
        }
        Spacer(Modifier.height(12.dp))
        Text("Media3 Transformer က ဖတ်နိုင်သော Audio Codec များကို AAC အဖြစ် ပြောင်းပေးသည်။ Device Codec ပံ့ပိုးမှုအပေါ် မူတည်သည်။",
            color = Muted, fontSize = 11.sp)
        Spacer(Modifier.height(22.dp))
        Text("03 · TRANSCRIPTION", color = Color.White, fontWeight = FontWeight.Bold)
        Text(if (project.transcriptText.isNullOrBlank()) "Audio ကို စာသားအဖြစ် ပြောင်းပါ။" else "Transcript ရရှိပြီးပါပြီ။",
            color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(9.dp))
        Button(onClick = onTranscribe, enabled = !busy && project.audioPath != null,
            modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
            Text(if (project.transcriptText.isNullOrBlank()) "Transcribe with AssemblyAI" else "Transcribe Again")
        }
        if (!project.transcriptText.isNullOrBlank()) {
            Text("TRANSCRIPT PREVIEW", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(project.transcriptText.take(1800), color = Color.White, fontSize = 12.sp, lineHeight = 18.sp)
        }
        Spacer(Modifier.height(18.dp))
        Text("04 · GEMINI MYANMAR RECAP", color = Color.White, fontWeight = FontWeight.Bold)
        Button(onClick = onGenerateRecap, enabled = !busy && !project.transcriptText.isNullOrBlank(),
            modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
            Text(if (project.recapText.isNullOrBlank()) "Generate Myanmar Recap" else "Regenerate Recap")
        }
        if (!project.recapText.isNullOrBlank()) {
            Spacer(Modifier.height(12.dp))
            Text("ORIGINALITY & RESPONSIBLE EDITING", color = Color.White, fontWeight = FontWeight.Bold)
            Text("Gemini က Recap စာသားထဲရှိ ကိုယ်ပိုင်ရှင်းလင်းချက်၊ ဝေဖန်သုံးသပ်ချက်နှင့် ထပ်တူ/ဇာတ်လမ်းပြန်ပြောမှု အန္တရာယ်များကို အယ်ဒီတာအမြင်ဖြင့် သုံးသပ်ပေးမည်။ Copyright ကင်းရှင်းကြောင်း အတည်ပြုခြင်း သို့မဟုတ် Platform detection ကို ရှောင်ကွင်းခြင်း မဟုတ်ပါ။",
                color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onReviewOriginality, enabled = !busy,
                modifier = Modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(14.dp)) {
                Text("Review Recap Originality")
            }
            originalityReview?.let { review ->
                Spacer(Modifier.height(10.dp))
                Text(review, color = Color.White, fontSize = 12.sp, lineHeight = 18.sp)
            }
            Spacer(Modifier.height(14.dp))
            Text("MYANMAR RECAP SCRIPT", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(project.recapText, color = Color.White, fontSize = 13.sp, lineHeight = 20.sp)
            Spacer(Modifier.height(18.dp))
            Text("05 · MYANMAR VOICE & SUBTITLES", color = Color.White, fontWeight = FontWeight.Bold)
            Text(
                listOfNotNull(
                    project.narrationPath?.let { "Voice: ${File(it).name}" },
                    project.subtitlePath?.let { "Subtitle: ${File(it).name}" }
                ).plus(listOfNotNull(project.renderedPath?.let { "MP4: ${File(it).name}" }))
                    .joinToString(" · ").ifBlank {
                        "ဖုန်းရဲ့ မြန်မာ TTS Engine ကိုသုံးပြီး WAV အသံဖိုင်နဲ့ ခန့်မှန်းချိန် SRT ဖိုင် ထုတ်ပါ။"
                    },
                color = Muted, fontSize = 12.sp
            )
            Spacer(Modifier.height(10.dp))
            Button(onClick = onGenerateVoiceSubtitle, enabled = !busy,
                modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
                Text(if (project.narrationPath == null) "Generate Burmese Voice + SRT" else "Regenerate Voice + SRT")
            }
            Text("မှတ်ချက် - SRT အချိန်များကို ဖန်တီးထားသော Voice ကြာချိန်နှင့် စာကြောင်းအရှည်အလိုက် ချိန်ညှိထားသည် (စကားလုံးတစ်လုံးချင်း timestamp မဟုတ်သေးပါ)။ SRT ဖိုင်ရှိပါက MP4 ထဲသို့ စာတန်းကို တစ်ပါတည်း burn-in လုပ်ပေးမည်။ မူရင်း Video အသံကို ဖယ်ပြီး မြန်မာ Voice ကို ထည့်ထားသည်။",
                color = Muted, fontSize = 11.sp)
            Spacer(Modifier.height(10.dp))
            Button(onClick = onExportMp4, enabled = !busy && project.narrationPath?.let { File(it).exists() } == true,
                modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
                Text(if (project.renderedPath == null) "Export Recap MP4" else "Regenerate Recap MP4")
            }
            if (!project.renderedPath.isNullOrBlank() && File(project.renderedPath).exists()) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onSaveShareMp4, enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Default.Share, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Save to Movies / Share MP4")
                }
            }
        }
        if (busy && taskStatus.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), color = Accent, strokeWidth = 2.dp)
                Spacer(Modifier.width(9.dp))
                Text(taskStatus, color = Muted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun VideoPreview(path: String) {
    val context = LocalContext.current
    val player = remember(path) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path))))
            prepare()
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    AndroidView(factory = { ctx -> PlayerView(ctx).apply { this.player = player; useController = true } },
        update = { it.player = player },
        modifier = Modifier.fillMaxWidth().height(220.dp).background(Color.Black, RoundedCornerShape(16.dp)))
}

@Composable
private fun ProjectsScreen(projects: List<MovieProject>, modifier: Modifier, onOpen: (MovieProject) -> Unit) {
    Column(modifier.fillMaxSize().background(Background).padding(20.dp)) {
        Text("Projects", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        if (projects.isEmpty()) Text("သိမ်းထားတဲ့ Project မရှိသေးပါ။", color = Muted)
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(projects, key = { it.id }) { ProjectRow(it, Modifier.clickable { onOpen(it) }) }
        }
    }
}

@Composable
private fun WorkflowStep(number: String, title: String, subtitle: String, active: Boolean) {
    Row(Modifier.fillMaxWidth().background(Surface, RoundedCornerShape(15.dp)).padding(13.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).background(if (active) Accent.copy(alpha = .2f) else Color(0xFF222938),
            RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) {
            Text(number, color = if (active) Accent else Muted, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Text(subtitle, color = Muted, fontSize = 11.sp)
        }
        Text(if (active) "READY" else "NEXT", color = if (active) Color(0xFF9EE6B0) else Muted,
            fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SettingsScreen(modifier: Modifier = Modifier, vault: ApiKeyVault) {
    var assemblyKey by remember { mutableStateOf(vault.assemblyAiKey()) }
    var geminiKey by remember { mutableStateOf(vault.geminiKey()) }
    var saved by remember { mutableStateOf(false) }
    Column(modifier.fillMaxSize().background(Background).verticalScroll(rememberScrollState()).padding(20.dp)) {
        Text("Settings", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(18.dp))
        Text("ConerZone", color = Color.White, fontWeight = FontWeight.SemiBold)
        Text("Version 1.2.0 · Android", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(22.dp))
        Text("AI SERVICE KEYS", color = Color.White, fontWeight = FontWeight.Bold)
        Text("API Key များကို Android Keystore ဖြင့် encrypt လုပ်ပြီး ဖုန်းထဲတွင် သိမ်းဆည်းပါသည်။", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(14.dp))
        Text("AssemblyAI API Key", color = Color.White, fontSize = 13.sp)
        OutlinedTextField(value = assemblyKey, onValueChange = { assemblyKey = it; saved = false },
            modifier = Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("Enter AssemblyAI key") },
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                focusedBorderColor = Accent, unfocusedBorderColor = Muted))
        Spacer(Modifier.height(12.dp))
        Text("Gemini API Key", color = Color.White, fontSize = 13.sp)
        OutlinedTextField(value = geminiKey, onValueChange = { geminiKey = it; saved = false },
            modifier = Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("Enter Gemini key") },
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                focusedBorderColor = Accent, unfocusedBorderColor = Muted))
        Spacer(Modifier.height(14.dp))
        Button(onClick = {
            vault.saveAssemblyAiKey(assemblyKey.trim())
            vault.saveGeminiKey(geminiKey.trim())
            saved = true
        }, modifier = Modifier.fillMaxWidth().height(48.dp), colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
            Text("Save API Keys")
        }
        if (saved) Text("API Keys ကို လုံခြုံစွာ သိမ်းဆည်းပြီးပါပြီ။", color = Color(0xFF9EE6B0), fontSize = 12.sp)
        Spacer(Modifier.height(18.dp))
        Text("မှတ်ချက် - API အသုံးပြုမှုအတွက် AssemblyAI နှင့် Google Gemini တို့၏ account / billing / quota သတ်မှတ်ချက်များ ရှိနိုင်ပါသည်။", color = Muted, fontSize = 11.sp)
    }
}


private fun saveAndShareMp4(context: Context, filePath: String): String {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        throw IllegalStateException("Movies ထဲသို့ တိုက်ရိုက် Save လုပ်ခြင်းသည် Android 10 နှင့်အထက် လိုအပ်ပါသည်။")
    }
    val source = File(filePath)
    require(source.exists() && source.length() > 0L) { "Export MP4 ဖိုင်ကို ရှာမတွေ့ပါ။" }
    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, "ConerZone_${System.currentTimeMillis()}.mp4")
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        put(MediaStore.Video.Media.RELATIVE_PATH, "${android.os.Environment.DIRECTORY_MOVIES}/ConerZone")
        put(MediaStore.Video.Media.IS_PENDING, 1)
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
        ?: throw IllegalStateException("Gallery ထဲမှာ MP4 ဖိုင်အသစ် မဖန်တီးနိုင်ပါ။")
    try {
        resolver.openOutputStream(uri)?.use { output ->
            source.inputStream().use { input -> input.copyTo(output) }
        } ?: throw IllegalStateException("Gallery ထဲသို့ MP4 ကူးယူမရပါ။")
        val ready = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
        resolver.update(uri, ready, null, null)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = android.content.ClipData.newUri(resolver, "ConerZone Recap", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share ConerZone Recap"))
        return "Movies/ConerZone ထဲသို့ Save လုပ်ပြီး Share menu ဖွင့်ပေးထားပါပြီ။"
    } catch (error: Exception) {
        resolver.delete(uri, null, null)
        throw error
    }
}


private class ProjectStore(context: Context) {
    private val prefs = context.getSharedPreferences("conerzone_projects", Context.MODE_PRIVATE)
    fun load(): List<MovieProject> {
        val array = JSONArray(prefs.getString("items", "[]") ?: "[]")
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val path = item.optString("videoPath")
                if (path.isBlank() || !File(path).exists()) continue
                val audio = item.optString("audioPath").takeIf { it.isNotBlank() && File(it).exists() }
                add(MovieProject(item.optString("id"), item.optString("name"), path, audio, item.optLong("createdAt"),
                item.optString("transcriptText").takeIf { it.isNotBlank() }, item.optString("recapText").takeIf { it.isNotBlank() },
                item.optString("narrationPath").takeIf { it.isNotBlank() && File(it).exists() },
                item.optString("subtitlePath").takeIf { it.isNotBlank() && File(it).exists() },
                item.optString("renderedPath").takeIf { it.isNotBlank() && File(it).exists() }))
            }
        }.sortedByDescending { it.createdAt }
    }
    fun save(project: MovieProject) {
        val all = (load().filterNot { it.id == project.id } + project).sortedByDescending { it.createdAt }
        val array = JSONArray()
        all.forEach { p -> array.put(JSONObject().apply {
            put("id", p.id); put("name", p.name); put("videoPath", p.videoPath)
            put("audioPath", p.audioPath ?: ""); put("createdAt", p.createdAt)
            put("transcriptText", p.transcriptText ?: ""); put("recapText", p.recapText ?: "")
            put("narrationPath", p.narrationPath ?: ""); put("subtitlePath", p.subtitlePath ?: "")
            put("renderedPath", p.renderedPath ?: "")
        }) }
        prefs.edit().putString("items", array.toString()).apply()
    }
}

private suspend fun extractAudioAsAac(context: Context, videoPath: String): String =
    suspendCancellableCoroutine { continuation ->
        val source = File(videoPath)
        if (!source.exists()) {
            continuation.resumeWithException(IllegalStateException("မူရင်း Video ဖိုင်ကို ရှာမတွေ့ပါ။"))
            return@suspendCancellableCoroutine
        }
        val output = File(source.parentFile, source.nameWithoutExtension + "_audio.m4a")
        if (output.exists()) output.delete()
        try {
            val input = MediaItem.fromUri(Uri.fromFile(source))
            val audioOnly = EditedMediaItem.Builder(input).setRemoveVideo(true).build()
            val transformer = Transformer.Builder(context)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (!continuation.isActive) return
                        if (output.exists() && output.length() > 0L) {
                            continuation.resume(output.absolutePath)
                        } else {
                            continuation.resumeWithException(
                                IllegalStateException("Audio ဖိုင်ထုတ်ယူမှု မအောင်မြင်ပါ။")
                            )
                        }
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        if (continuation.isActive) {
                            continuation.resumeWithException(
                                IllegalStateException("Audio ပြောင်းလဲမှု မအောင်မြင်ပါ: ${exportException.message}", exportException)
                            )
                        }
                    }
                })
                .build()
            transformer.start(audioOnly, output.absolutePath)
        } catch (error: Exception) {
            output.delete()
            if (continuation.isActive) continuation.resumeWithException(error)
        }
    }


@androidx.media3.common.util.UnstableApi
private suspend fun renderRecapMp4(
    context: Context,
    videoPath: String,
    narrationPath: String,
    subtitlePath: String?,
    projectId: String,
    zoomScale: Float,
    flipHorizontal: Boolean,
    autoCenterX: Float,
    autoCenterY: Float,
    autoCameraPath: List<CameraCenter>
): String = suspendCancellableCoroutine { continuation ->
    val video = File(videoPath)
    val narration = File(narrationPath)
    if (!video.exists() || !narration.exists()) {
        continuation.resumeWithException(IllegalStateException("Video သို့မဟုတ် Voice ဖိုင်ကို ရှာမတွေ့ပါ။"))
        return@suspendCancellableCoroutine
    }
    val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
    val safeId = projectId.replace(Regex("[^A-Za-z0-9_-]"), "_")
    val output = File(exportDir, "${safeId}_recap.mp4")
    if (output.exists()) output.delete()
    try {
        val subtitleCues = subtitlePath?.let { path ->
            val subtitleFile = File(path)
            if (subtitleFile.exists()) SrtSubtitleOverlay.readSrt(subtitleFile) else emptyList()
        }.orEmpty()
        val retriever = MediaMetadataRetriever()
        val (sourceHeight, durationMs) = try {
            retriever.setDataSource(video.absolutePath)
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull()?.coerceAtLeast(1) ?: 1080
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(1L)
                ?: throw IllegalStateException("Video ကြာချိန်ကို မဖတ်နိုင်ပါ။")
            height to duration
        } finally {
            retriever.release()
        }

        // Export the full source video in at most 240 consecutive clips.
        // Longer movies use wider segments rather than silently truncating after 240 seconds.
        val segmentMs = maxOf(1_000L, (durationMs + 239L) / 240L)
        val segmentCount = ((durationMs + segmentMs - 1L) / segmentMs).coerceAtMost(240L).toInt()
        val videoItems = (0 until segmentCount).map { index ->
            val startMs = index * segmentMs
            val endMs = minOf(startMs + segmentMs, durationMs)
            val center = if (autoCameraPath.size >= 2) {
                DynamicCameraPath.centerAt(autoCameraPath, startMs + (endMs - startMs) / 2L)
            } else {
                CameraCenter(startMs, autoCenterX, autoCenterY)
            }
            val bounds = DynamicCameraPath.cropBounds(center.x, center.y, zoomScale)
            val effects = mutableListOf<androidx.media3.common.Effect>()
            effects.add(Crop(bounds[0], bounds[1], bounds[2], bounds[3]))
            if (flipHorizontal) {
                effects.add(ScaleAndRotateTransformation.Builder().setScale(-1f, 1f).build())
            }
            effects.add(Presentation.createForHeight(sourceHeight))
            if (subtitleCues.isNotEmpty()) {
                val segmentCues = subtitleCues.mapNotNull { cue ->
                    val clippedStart = maxOf(cue.startMs, startMs)
                    val clippedEnd = minOf(cue.endMs, endMs)
                    if (clippedEnd <= clippedStart) null
                    else cue.copy(startMs = clippedStart - startMs, endMs = clippedEnd - startMs)
                }
                if (segmentCues.isNotEmpty()) {
                    effects.add(OverlayEffect(listOf(SrtSubtitleOverlay(segmentCues))))
                }
            }
            val clippedItem = MediaItem.Builder()
                .setUri(Uri.fromFile(video))
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(startMs)
                        .setEndPositionMs(endMs)
                        .build()
                )
                .build()
            EditedMediaItem.Builder(clippedItem)
                .setRemoveAudio(true)
                .setEffects(Effects(emptyList(), effects))
                .build()
        }
        val voiceItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(narration)))
            .setRemoveVideo(true).build()
        val videoSequence = EditedMediaItemSequence.Builder(videoItems).build()
        val audioSequence = EditedMediaItemSequence.Builder(listOf(voiceItem)).build()
        val composition = Composition.Builder(videoSequence, audioSequence).build()
        val transformer = Transformer.Builder(context)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    if (!continuation.isActive) return
                    if (output.exists() && output.length() > 0L) continuation.resume(output.absolutePath)
                    else continuation.resumeWithException(IllegalStateException("MP4 ဖိုင် မထုတ်နိုင်ပါ။"))
                }
                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    if (continuation.isActive) continuation.resumeWithException(
                        IllegalStateException("MP4 Rendering မအောင်မြင်ပါ: ${exportException.message}", exportException)
                    )
                }
            }).build()
        transformer.start(composition, output.absolutePath)
        continuation.invokeOnCancellation { transformer.cancel(); output.delete() }
    } catch (error: Exception) {
        output.delete()
        if (continuation.isActive) continuation.resumeWithException(error)
    }
}
