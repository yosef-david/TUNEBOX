package com.magniv.tunebox

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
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
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewClientCompat
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private val ComponentActivity.dataStore by preferencesDataStore(name = "tunebox_settings")
private val VIDEOS_KEY = stringPreferencesKey("approved_videos")

data class ApprovedVideo(val name: String, val url: String, val videoId: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TuneBoxApp(
                loadVideos = { dataStore.data.map { decodeVideos(it[VIDEOS_KEY] ?: "[]") } },
                saveVideos = { videos -> dataStore.edit { it[VIDEOS_KEY] = encodeVideos(videos) } }
            )
        }
    }
}

private fun encodeVideos(videos: List<ApprovedVideo>): String {
    val arr = JSONArray()
    videos.forEach { arr.put(JSONObject().put("name", it.name).put("url", it.url).put("videoId", it.videoId)) }
    return arr.toString()
}

private fun decodeVideos(raw: String): List<ApprovedVideo> = try {
    val arr = JSONArray(raw)
    (0 until arr.length()).mapNotNull { i ->
        val o = arr.getJSONObject(i)
        val name = o.optString("name").trim()
        val url = o.optString("url").trim()
        val id = o.optString("videoId").trim()
        if (name.isNotBlank() && isValidVideoId(id) && isYouTubeVideoUrl(url)) ApprovedVideo(name, url, id) else null
    }
} catch (_: Exception) { emptyList() }

private fun isValidVideoId(id: String): Boolean = id.matches(Regex("[A-Za-z0-9_-]{11}"))

private fun isYouTubeVideoUrl(value: String): Boolean = extractVideoId(value) != null

private fun extractVideoId(value: String): String? = try {
    val uri = Uri.parse(value.trim())
    val host = (uri.host ?: "").lowercase()
    if (uri.scheme != "https") {
        null
    } else {
        val id = when {
            host == "youtu.be" -> uri.lastPathSegment
            host == "youtube.com" || host.endsWith(".youtube.com") -> when {
                uri.path == "/watch" -> uri.getQueryParameter("v")
                uri.pathSegments.firstOrNull()?.let { it in listOf("embed", "shorts", "live") } == true -> uri.pathSegments.getOrNull(1)
                else -> null
            }
            else -> null
        }
        id?.takeIf { isValidVideoId(it) }
    }
} catch (_: Exception) { null }

@Composable
fun TuneBoxApp(
    loadVideos: () -> kotlinx.coroutines.flow.Flow<List<ApprovedVideo>>,
    saveVideos: suspend (List<ApprovedVideo>) -> Unit
) {
    val scope = rememberCoroutineScope()
    val videos by loadVideos().collectAsState(initial = emptyList())
    var showAdd by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var selectedVideo by remember { mutableStateOf<ApprovedVideo?>(null) }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Color(0xFFB6F36B), secondary = Color(0xFFB6F36B),
        background = Color(0xFF10110F), surface = Color(0xFF1B1D19)
    )) {
        if (selectedVideo != null) {
            Column(Modifier.fillMaxSize().background(Color(0xFF10110F)).padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { selectedVideo = null }) {
                        Icon(Icons.Default.ArrowBack, "חזרה לספרייה", tint = Color.White)
                    }
                    Text("נגן TUNEBOX", color = Color(0xFFB6F36B), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
                Spacer(Modifier.height(14.dp))
                Text(selectedVideo!!.name, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("נגן YouTube הרשמי", color = Color.LightGray, fontSize = 13.sp)
                Spacer(Modifier.height(18.dp))
                YouTubePlayer(videoId = selectedVideo!!.videoId)
                Spacer(Modifier.height(14.dp))
                Text("ההפעלה מתבצעת בנגן הרשמי. הסרטון נשאר חלק מהנגן ואינו מורד למכשיר.", color = Color.Gray, fontSize = 12.sp)
            }
        } else {
            Scaffold(
                containerColor = Color(0xFF10110F),
                floatingActionButton = {
                    FloatingActionButton(onClick = { showAdd = true }, containerColor = Color(0xFFB6F36B), contentColor = Color(0xFF10110F)) {
                        Icon(Icons.Default.Add, "הוספת שיר")
                    }
                }
            ) { padding ->
                Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp)) {
                    Spacer(Modifier.height(26.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text("TUNEBOX", color = Color(0xFFB6F36B), fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                            Text("המוזיקה שלך.", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                            Text("רק קטעים וערוצים שבחרת.", color = Color.LightGray, fontSize = 14.sp)
                        }
                        IconButton(onClick = { showInfo = true }) {
                            Icon(Icons.Default.Settings, "מידע והגדרות", tint = Color(0xFFB6F36B))
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("הספרייה שלי", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Text("${videos.size} פריטים", color = Color(0xFFB6F36B), fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(12.dp))
                    if (videos.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.MusicNote, null, tint = Color(0xFFB6F36B), modifier = Modifier.size(52.dp))
                                Spacer(Modifier.height(12.dp))
                                Text("הספרייה עדיין ריקה", color = Color.White, fontWeight = FontWeight.Bold)
                                Text("הוסף קישור לסרטון מערוץ שאישרת.", color = Color.LightGray, fontSize = 13.sp)
                                Spacer(Modifier.height(16.dp))
                                Button(onClick = { showAdd = true }) { Text("הוספת שיר ראשון") }
                            }
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 90.dp)) {
                            items(videos, key = { it.videoId }) { video ->
                                Row(
                                    Modifier.fillMaxWidth().background(Color(0xFF1B1D19), RoundedCornerShape(18.dp)).padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(Modifier.size(46.dp).background(Color(0xFF30382A), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.MusicNote, null, tint = Color(0xFFB6F36B))
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(video.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                                        Text("נוסף ידנית לספרייה", color = Color(0xFFB6F36B), fontSize = 12.sp)
                                    }
                                    IconButton(onClick = { selectedVideo = video }) {
                                        Icon(Icons.Default.PlayArrow, "ניגון בתוך TUNEBOX", tint = Color(0xFFB6F36B))
                                    }
                                    IconButton(onClick = { scope.launch { saveVideos(videos.filterNot { it.videoId == video.videoId }) } }) {
                                        Icon(Icons.Default.Delete, "הסרה", tint = Color.LightGray)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showInfo) {
            AlertDialog(
                onDismissRequest = { showInfo = false },
                title = { Text("מידע על ההפעלה") },
                text = { Text("TUNEBOX משתמש בנגן YouTube הרשמי בתוך האפליקציה. אין הורדת סרטונים או חילוץ אודיו. הסרטון נשאר גלוי בנגן; מצב אודיו בלבד והפעלה ברקע אינם מובטחים על ידי הנגן המוטמע.") },
                confirmButton = { TextButton(onClick = { showInfo = false }) { Text("סגירה") } }
            )
        }

        if (showAdd) {
            AlertDialog(
                onDismissRequest = { showAdd = false; error = "" },
                title = { Text("הוספת סרטון מערוץ מאושר") },
                text = {
                    Column {
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("שם האמן או הערוץ") }, singleLine = true)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("קישור לסרטון YouTube") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                        Text("הדבק קישור לסרטון ספציפי מערוץ שכבר בדקת ואישרת.", color = Color.Gray, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val cleanName = name.trim()
                        val cleanUrl = url.trim()
                        val id = extractVideoId(cleanUrl)
                        when {
                            cleanName.isBlank() -> error = "יש להזין שם אמן או ערוץ."
                            id == null -> error = "יש להזין קישור HTTPS תקין לסרטון YouTube."
                            videos.any { it.videoId == id } -> error = "הסרטון כבר נמצא בספרייה."
                            else -> {
                                scope.launch { saveVideos(videos + ApprovedVideo(cleanName, cleanUrl, id)) }
                                name = ""; url = ""; error = ""; showAdd = false
                            }
                        }
                    }) { Text("הוספה") }
                },
                dismissButton = { TextButton(onClick = { showAdd = false; error = "" }) { Text("ביטול") } }
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun YouTubePlayer(videoId: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    AndroidView(
        modifier = Modifier.fillMaxWidth().height(230.dp),
        factory = { ctx ->
            val assetLoader = WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(ctx))
                .build()
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = true
                settings.javaScriptCanOpenWindowsAutomatically = false
                webChromeClient = WebChromeClient()
                webViewClient = object : WebViewClientCompat() {
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) =
                        assetLoader.shouldInterceptRequest(request.url)
                }
                loadUrl("https://appassets.androidplatform.net/assets/player.html?videoId=${Uri.encode(videoId)}")
            }
        }
    )
}
