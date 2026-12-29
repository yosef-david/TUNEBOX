package com.magniv.tunebox

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private val ComponentActivity.dataStore by preferencesDataStore(name = "tunebox_settings")
private val CHANNELS_KEY = stringPreferencesKey("approved_channels")
private val PLAYBACK_MODE_KEY = stringPreferencesKey("playback_mode")

data class ApprovedChannel(val name: String, val url: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TuneBoxApp(
                loadChannels = { dataStore.data.map { decodeChannels(it[CHANNELS_KEY] ?: "[]") } },
                saveChannels = { channels -> dataStore.edit { it[CHANNELS_KEY] = encodeChannels(channels) } },
                loadMode = { dataStore.data.map { it[PLAYBACK_MODE_KEY] ?: "video" } },
                saveMode = { mode -> dataStore.edit { it[PLAYBACK_MODE_KEY] = mode } },
                openChannel = { url, mode ->
                    val original = Uri.parse(url)
                    val target = if (mode == "music") original.buildUpon().authority("music.youtube.com").build() else original
                    startActivity(Intent(Intent.ACTION_VIEW, target))
                }
            )
        }
    }
}

private fun encodeChannels(channels: List<ApprovedChannel>): String {
    val arr = JSONArray()
    channels.forEach { arr.put(JSONObject().put("name", it.name).put("url", it.url)) }
    return arr.toString()
}
private fun decodeChannels(raw: String): List<ApprovedChannel> = try {
    val arr = JSONArray(raw)
    (0 until arr.length()).mapNotNull { i ->
        val o = arr.getJSONObject(i)
        val name = o.optString("name").trim()
        val url = o.optString("url").trim()
        if (name.isNotBlank() && isYouTubeUrl(url)) ApprovedChannel(name, url) else null
    }
} catch (_: Exception) { emptyList() }

private fun isYouTubeUrl(value: String): Boolean = try {
    val uri = Uri.parse(value)
    val host = (uri.host ?: "").lowercase()
    uri.scheme == "https" && (
        host == "youtube.com" || host.endsWith(".youtube.com") ||
        host == "youtu.be" || host.endsWith(".youtu.be")
    )
} catch (_: Exception) { false }

@Composable
fun TuneBoxApp(
    loadChannels: () -> kotlinx.coroutines.flow.Flow<List<ApprovedChannel>>,
    saveChannels: suspend (List<ApprovedChannel>) -> Unit,
    loadMode: () -> kotlinx.coroutines.flow.Flow<String>,
    saveMode: suspend (String) -> Unit,
    openChannel: (String, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val channels by loadChannels().collectAsState(initial = emptyList())
    var query by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    val playbackMode by loadMode().collectAsState(initial = "video")
    val filtered = channels.filter { it.name.contains(query, ignoreCase = true) }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Color(0xFFB6F36B), secondary = Color(0xFFB6F36B),
        background = Color(0xFF10110F), surface = Color(0xFF1B1D19)
    )) {
        Scaffold(containerColor = Color(0xFF10110F), bottomBar = {
            NavigationBar(containerColor = Color(0xFF191B17)) {
                NavigationBarItem(selected = true, onClick = {}, icon = { Icon(Icons.Default.MusicNote, null) }, label = { Text("הספרייה") })
                NavigationBarItem(selected = false, onClick = { showAdd = true }, icon = { Icon(Icons.Default.Add, null) }, label = { Text("הוספת ערוץ") })
            }
        }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(24.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("TUNEBOX", color = Color(0xFFB6F36B), fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                        Text("המוזיקה שלך.", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                        Text("רק הערוצים שאישרת.", color = Color.LightGray, fontSize = 14.sp)
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Default.Settings, "הגדרות", tint = Color(0xFFB6F36B))
                    }
                }
                Spacer(Modifier.height(22.dp))
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("חיפוש בערוצים המאושרים") },
                    leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFFB6F36B), unfocusedBorderColor = Color.DarkGray,
                        focusedTextColor = Color.White, unfocusedTextColor = Color.White
                    )
                )
                Spacer(Modifier.height(20.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("הערוצים שלי", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text("${channels.size} מאושרים", color = Color(0xFFB6F36B), fontSize = 12.sp)
                }
                Spacer(Modifier.height(12.dp))
                if (channels.isEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.MusicNote, null, tint = Color(0xFFB6F36B), modifier = Modifier.size(48.dp))
                            Spacer(Modifier.height(12.dp))
                            Text("עדיין אין ערוצים בספרייה", color = Color.White, fontWeight = FontWeight.Bold)
                            Text("הוסף קישור לערוץ YouTube שאישרת", color = Color.LightGray, fontSize = 13.sp)
                            Spacer(Modifier.height(16.dp))
                            Button(onClick = { showAdd = true }) { Text("הוספת ערוץ ראשון") }
                        }
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
                        items(filtered, key = { it.url }) { channel ->
                            Row(
                                Modifier.fillMaxWidth().background(Color(0xFF1B1D19), RoundedCornerShape(18.dp)).padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(Modifier.size(44.dp).background(Color(0xFF30382A), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.MusicNote, null, tint = Color(0xFFB6F36B))
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(channel.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                                    Text("ערוץ מאושר", color = Color(0xFFB6F36B), fontSize = 12.sp)
                                }
                                IconButton(onClick = { openChannel(channel.url, playbackMode) }) {
                                    Icon(Icons.Default.OpenInNew, "פתיחת הערוץ ב-YouTube", tint = Color(0xFFB6F36B))
                                }
                                IconButton(onClick = { scope.launch { saveChannels(channels.filterNot { it.url == channel.url }) } }) {
                                    Icon(Icons.Default.Delete, "הסרת הערוץ", tint = Color.LightGray)
                                }
                            }
                        }
                    }
                }
                Text("ההפעלה מתבצעת ב-YouTube הרשמי. האפליקציה אינה מורידה מוזיקה.", color = Color.Gray, fontSize = 11.sp, modifier = Modifier.padding(bottom = 10.dp))
            }
        }
        
if (showSettings) {
            AlertDialog(
                onDismissRequest = { showSettings = false },
                title = { Text("הגדרות הפעלה") },
                text = {
                    Column {
                        Text("בחר באיזו אפליקציית YouTube לפתוח ערוצים:", color = Color.Gray, fontSize = 13.sp)
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = playbackMode == "video", onClick = { scope.launch { saveMode("video") } })
                            Column {
                                Text("מצב וידאו", fontWeight = FontWeight.SemiBold)
                                Text("פתיחה ב-YouTube עם סרטונים", color = Color.Gray, fontSize = 12.sp)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = playbackMode == "music", onClick = { scope.launch { saveMode("music") } })
                            Column {
                                Text("מצב מוזיקה", fontWeight = FontWeight.SemiBold)
                                Text("פתיחה ב-YouTube Music, אם זמין", color = Color.Gray, fontSize = 12.sp)
                            }
                        }
                        Text("המצב נשמר במכשיר. ההפעלה מתבצעת בשירות YouTube הרשמי; הזמינות תלויה באפליקציה ובקישור.", color = Color.Gray, fontSize = 11.sp, modifier = Modifier.padding(top = 10.dp))
                    }
                },
                confirmButton = { TextButton(onClick = { showSettings = false }) { Text("סגירה") } }
            )
        }
        if (showAdd) {
            AlertDialog(
                onDismissRequest = { showAdd = false; error = "" },
                title = { Text("הוספת ערוץ מאושר") },
                text = {
                    Column {
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("שם האמן או הערוץ") }, singleLine = true)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("קישור לערוץ YouTube") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                        Text("הוסף רק ערוץ שבדקת ואישרת בעצמך.", color = Color.Gray, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val cleanName = name.trim()
                        val cleanUrl = url.trim()
                        when {
                            cleanName.isBlank() -> error = "יש להזין שם לערוץ."
                            !isYouTubeUrl(cleanUrl) -> error = "יש להזין קישור HTTPS תקין של YouTube."
                            channels.any { it.url == cleanUrl } -> error = "הערוץ כבר נמצא בספרייה."
                            else -> {
                                scope.launch { saveChannels(channels + ApprovedChannel(cleanName, cleanUrl)) }
                                name = ""; url = ""; error = ""; showAdd = false
                            }
                        }
                    }) { Text("אישור") }
                },
                dismissButton = { TextButton(onClick = { showAdd = false; error = "" }) { Text("ביטול") } }
            )
        }
    }
}
