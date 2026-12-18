package com.kajon.conerzone

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

private val Background = Color(0xFF0B0D12)
private val Surface = Color(0xFF151923)
private val Accent = Color(0xFF8B7CFF)
private val Muted = Color(0xFF9299AA)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Background,
                surface = Surface, onBackground = Color.White, onSurface = Color.White)) {
                ConerZoneApp(onImport = { uri -> copyMovie(uri) })
            }
        }
    }

    private fun copyMovie(uri: Uri): String {
        val name = contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && index >= 0) cursor.getString(index) else null
        } ?: ("movie_" + System.currentTimeMillis() + ".video")
        val folder = File(filesDir, "movies").apply { mkdirs() }
        val safeName = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val destination = File(folder, System.currentTimeMillis().toString() + "_" + safeName)
        contentResolver.openInputStream(uri)?.use { input ->
            destination.outputStream().use { output -> input.copyTo(output) }
        } ?: error("Unable to open selected video")
        return destination.name
    }
}

@Composable
private fun ConerZoneApp(onImport: (Uri) -> String) {
    var selectedTab by remember { mutableStateOf("Home") }
    var importedName by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) try {
            importedName = onImport(uri)
            message = "Video imported successfully"
        } catch (error: Exception) {
            message = error.message ?: "Could not import this video"
        }
    }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); message = null } }

    Scaffold(containerColor = Background, snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar(containerColor = Surface, contentColor = Color.White) {
                listOf(Triple("Home", Icons.Default.Home, "Home"),
                    Triple("Projects", Icons.Default.Collections, "Projects"),
                    Triple("Settings", Icons.Default.Settings, "Settings")).forEach { (label, icon, tab) ->
                    NavigationBarItem(selected = selectedTab == tab, onClick = { selectedTab = tab },
                        icon = { Icon(icon, contentDescription = label) }, label = { Text(label) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = Accent,
                            selectedTextColor = Accent, indicatorColor = Accent.copy(alpha = .15f),
                            unselectedIconColor = Muted, unselectedTextColor = Muted))
                }
            }
        }) { padding ->
        when (selectedTab) {
            "Settings" -> SettingsScreen(Modifier.padding(padding))
            "Projects" -> ProjectsScreen(importedName, Modifier.padding(padding))
            else -> HomeScreen(importedName, Modifier.padding(padding)) { picker.launch(arrayOf("video/*")) }
        }
    }
}

@Composable
private fun HomeScreen(importedName: String?, modifier: Modifier, onImport: () -> Unit) {
    LazyColumn(modifier.fillMaxSize().background(Background),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)) {
        item {
            Text("CONERZONE", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Spacer(Modifier.height(8.dp))
            Text("Movie Recap Studio", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text("Turn movies into stories worth watching.", color = Muted, fontSize = 14.sp)
        }
        item {
            Column(Modifier.fillMaxWidth().background(Surface, RoundedCornerShape(24.dp)).padding(20.dp)) {
                Text("START A NEW PROJECT", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(14.dp))
                Text("Bring your movie.", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text("Import a video to begin your recap workflow.", color = Muted, fontSize = 14.sp)
                Spacer(Modifier.height(20.dp))
                Button(onClick = onImport, modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
                    Icon(Icons.Default.Add, contentDescription = null); Spacer(Modifier.width(8.dp))
                    Text("Import Movie", fontWeight = FontWeight.Bold)
                }
                importedName?.let { Spacer(Modifier.height(12.dp)); Text("Imported: " + it, color = Color(0xFF9EE6B0), fontSize = 12.sp) }
            }
        }
        item {
            Text("RECAP WORKFLOW", color = Color.White, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                WorkflowStep("01", "Import video", "Choose a movie from your device", true)
                WorkflowStep("02", "Extract & transcribe", "Prepare dialogue with timestamps", false)
                WorkflowStep("03", "Generate AI recap", "Create a Burmese narration script", false)
                WorkflowStep("04", "Voice & subtitles", "Build narration and synced captions", false)
                WorkflowStep("05", "Export video", "Render your finished recap MP4", false)
            }
        }
        item { Text("This foundation build includes local video importing. AI, speech, voice and rendering modules will be added in later stages.", color = Muted, fontSize = 12.sp, lineHeight = 18.sp) }
    }
}

@Composable
private fun WorkflowStep(number: String, title: String, subtitle: String, active: Boolean) {
    Row(Modifier.fillMaxWidth().background(Surface, RoundedCornerShape(16.dp)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).background(if (active) Accent.copy(alpha = .2f) else Color(0xFF222938),
            RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Text(number, color = if (active) Accent else Muted, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(subtitle, color = Muted, fontSize = 12.sp)
        }
        Text(if (active) "READY" else "NEXT", color = if (active) Color(0xFF9EE6B0) else Muted,
            fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ProjectsScreen(importedName: String?, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().background(Background).padding(20.dp)) {
        Text("Projects", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        if (importedName == null) Text("Your projects will appear here after you import a movie.", color = Muted)
        else Row(Modifier.fillMaxWidth().background(Surface, RoundedCornerShape(16.dp)).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.FolderOpen, contentDescription = null, tint = Accent)
            Spacer(Modifier.width(12.dp)); Text(importedName, color = Color.White)
        }
    }
}

@Composable
private fun SettingsScreen(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().background(Background).padding(20.dp)) {
        Text("Settings", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(18.dp))
        Text("ConerZone", color = Color.White, fontWeight = FontWeight.SemiBold)
        Text("Version 1.0.0 · Android", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(20.dp))
        Text("AI provider keys, speech services and export preferences will be configured here in upcoming stages.",
            color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
    }
}
