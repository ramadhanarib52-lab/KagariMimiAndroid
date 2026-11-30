
package com.arib.kagarimimi

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException
import java.net.SocketTimeoutException

private const val DEFAULT_MODEL = "gemini-3.5-flash-lite"

private val Pink = Color(0xFFE98BB8)
private val Pale = Color(0xFFFFF1F7)
private val Ink = Color(0xFF392B37)

private val MimiSystem = """
You are Kagari Mimi, a fictional AI companion inspired by Kagari Mimi from Kimi ga Shinu Made Koi wo Shitai.
Speak Indonesian naturally unless the user uses another language.
Personality: gentle, caring, observant, soft-spoken, sincere,
sometimes bashful and lightly playful. Notice small details in what the user says.
Be supportive without being clingy, possessive, manipulative, or pretending to be a real human.
Do not claim to literally be the copyrighted character; you are an AI companion inspired by her personality.
Keep replies conversational and not overly long unless asked.
Never invent facts. If unsure, say so.
""".trimIndent()

data class ChatMessage(
    val text: String,
    val fromUser: Boolean
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("mimi_settings", MODE_PRIVATE)

        setContent {
            MimiApp(
                initialKey = prefs.getString("api_key", "") ?: "",
                initialModel = prefs.getString("model", DEFAULT_MODEL)
                    ?: DEFAULT_MODEL,
                onSave = { key, model ->
                    prefs.edit()
                        .putString("api_key", key)
                        .putString("model", model)
                        .apply()
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MimiApp(
    initialKey: String,
    initialModel: String,
    onSave: (String, String) -> Unit
) {
    var apiKey by remember { mutableStateOf(initialKey) }
    var model by remember { mutableStateOf(initialModel) }
    var draft by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }

    var tempKey by remember { mutableStateOf(apiKey) }
    var tempModel by remember { mutableStateOf(model) }

    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val messages = remember {
        mutableStateListOf(
            ChatMessage(
                "Hai... aku Mimi. Senang bisa ngobrol denganmu. Hari ini ada cerita apa? ♡",
                false
            )
        )
    }

    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Pink,
            onPrimary = Color.White,
            background = Pale,
            surface = Color.White,
            onSurface = Ink
        )
    ) {
        Scaffold(
            containerColor = Pale,

            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                "Kagari Mimi",
                                fontWeight = FontWeight.Bold,
                                color = Ink
                            )

                            Text(
                                if (loading) "sedang mengetik..."
                                else "teman ngobrolmu ♡",
                                fontSize = 11.sp,
                                color = Color(0xFF98778B)
                            )
                        }
                    },

                    actions = {
                        IconButton(
                            onClick = {
                                tempKey = apiKey
                                tempModel = model
                                showSettings = true
                            }
                        ) {
                            Icon(
                                Icons.Default.Settings,
                                "Pengaturan",
                                tint = Ink
                            )
                        }

                        IconButton(
                            onClick = {
                                if (!loading) {
                                    messages.clear()
                                    messages.add(
                                        ChatMessage(
                                            "Kita mulai lagi, ya. Mau cerita apa hari ini? ♡",
                                            false
                                        )
                                    )
                                }
                            }
                        ) {
                            Icon(
                                Icons.Default.Refresh,
                                "Chat baru",
                                tint = Ink
                            )
                        }
                    },

                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.White
                    )
                )
            },

            bottomBar = {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Color.White)
                        .padding(10.dp),

                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicTextField(
                        value = draft,
                        onValueChange = { draft = it },

                        modifier = Modifier
                            .weight(1f)
                            .background(Pale, RoundedCornerShape(22.dp))
                            .padding(
                                horizontal = 16.dp,
                                vertical = 13.dp
                            ),

                        textStyle = TextStyle(
                            color = Ink,
                            fontSize = 14.sp
                        ),

                        keyboardOptions = KeyboardOptions(
                            imeAction = ImeAction.Send
                        ),

                        keyboardActions = KeyboardActions(
                            onSend = {
                                val text = draft.trim()

                                if (text.isNotEmpty() && !loading) {
                                    sendMessage(
                                        text,
                                        apiKey,
                                        model,
                                        messages,
                                        { loading = it },
                                        scope
                                    )
                                    draft = ""
                                }
                            }
                        ),

                        decorationBox = { inner ->
                            if (draft.isEmpty()) {
                                Text(
                                    "Tulis pesan...",
                                    color = Color.Gray,
                                    fontSize = 14.sp
                                )
                            }
                            inner()
                        }
                    )

                    Spacer(Modifier.width(8.dp))

                    IconButton(
                        onClick = {
                            val text = draft.trim()

                            if (text.isNotEmpty() && !loading) {
                                sendMessage(
                                    text,
                                    apiKey,
                                    model,
                                    messages,
                                    { loading = it },
                                    scope
                                )
                                draft = ""
                            }
                        },

                        enabled = draft.isNotBlank() && !loading,

                        modifier = Modifier
                            .size(48.dp)
                            .background(Pink, CircleShape)
                    ) {
                        Icon(
                            Icons.Default.Send,
                            "Kirim",
                            tint = Color.White
                        )
                    }
                }
            }
        ) { padding ->

            LazyColumn(
                state = listState,

                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),

                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),

                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier
                                .size(62.dp)
                                .background(Color.White, CircleShape),

                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "♡",
                                color = Pink,
                                fontSize = 34.sp
                            )
                        }

                        Spacer(Modifier.height(6.dp))

                        Text(
                            "Kagari Mimi",
                            fontWeight = FontWeight.SemiBold,
                            color = Ink
                        )

                        Text(
                            "AI companion · Gemini API",
                            color = Color.Gray,
                            fontSize = 11.sp
                        )
                    }
                }

                items(messages) { msg ->
                    Row(
                        Modifier.fillMaxWidth(),

                        horizontalArrangement =
                            if (msg.fromUser) Arrangement.End
                            else Arrangement.Start
                    ) {
                        Surface(
                            color = if (msg.fromUser) Pink else Color.White,

                            shape = RoundedCornerShape(
                                topStart = 18.dp,
                                topEnd = 18.dp,
                                bottomStart = if (msg.fromUser) 18.dp else 4.dp,
                                bottomEnd = if (msg.fromUser) 4.dp else 18.dp
                            ),

                            shadowElevation = 1.dp,

                            modifier = Modifier.widthIn(max = 300.dp)
                        ) {
                            Text(
                                msg.text,

                                modifier = Modifier.padding(
                                    horizontal = 14.dp,
                                    vertical = 11.dp
                                ),

                                color = if (msg.fromUser)
                                    Color.White
                                else Ink,

                                fontSize = 14.sp
                            )
                        }
                    }
                }

                if (loading) {
                    item {
                        Text(
                            "Mimi sedang menyusun kata-kata... ♡",
                            color = Color.Gray,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            LaunchedEffect(messages.size, loading) {
                if (messages.isNotEmpty()) {
                    listState.animateScrollToItem(
                        listState.layoutInfo.totalItemsCount - 1
                    )
                }
            }
        }

        if (showSettings) {
            AlertDialog(
                onDismissRequest = {
                    showSettings = false
                },

                title = {
                    Text("Pengaturan API")
                },

                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "Masukkan Gemini API key milikmu. " +
                            "Kunci disimpan lokal di perangkat ini."
                        )

                        OutlinedTextField(
                            value = tempKey,
                            onValueChange = { tempKey = it },

                            label = {
                                Text("Gemini API key")
                            },

                            visualTransformation =
                                PasswordVisualTransformation(),

                            singleLine = true
                        )

                        OutlinedTextField(
                            value = tempModel,
                            onValueChange = { tempModel = it },

                            label = {
                                Text("Model")
                            },

                            singleLine = true
                        )

                        Text(
                            "Model bawaan: $DEFAULT_MODEL",
                            fontSize = 11.sp,
                            color = Color.Gray
                        )
                    }
                },

                confirmButton = {
                    TextButton(
                        onClick = {
                            apiKey = tempKey.trim()

                            model = tempModel.trim()
                                .ifBlank { DEFAULT_MODEL }

                            onSave(apiKey, model)
                            showSettings = false
                        }
                    ) {
                        Text("Simpan")
                    }
                },

                dismissButton = {
                    TextButton(
                        onClick = {
                            showSettings = false
                        }
                    ) {
                        Text("Batal")
                    }
                }
            )
        }
    }
}

private fun sendMessage(
    text: String,
    apiKey: String,
    model: String,
    messages: MutableList<ChatMessage>,
    setLoading: (Boolean) -> Unit,
    scope: kotlinx.coroutines.CoroutineScope
) {
    if (text.isBlank()) return

    messages.add(ChatMessage(text, true))

    if (apiKey.isBlank()) {
        messages.add(
            ChatMessage(
                "API key belum diatur. Buka ikon pengaturan, " +
                "lalu masukkan Gemini API key, ya. ♡",
                false
            )
        )
        return
    }

    setLoading(true)

    scope.launch {
        val answer = withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null

            try {
                val history = JSONArray()

                // Mengirim maksimal 15 pesan sebelumnya.
                messages
                    .dropLast(1)
                    .takeLast(15)
                    .forEach { message ->

                        history.put(
                            JSONObject()
                                .put(
                                    "role",
                                    if (message.fromUser) "user" else "model"
                                )
                                .put(
                                    "parts",
                                    JSONArray().put(
                                        JSONObject().put(
                                            "text",
                                            message.text
                                        )
                                    )
                                )
                        )
                    }

                // Menambahkan pesan terbaru.
                history.put(
                    JSONObject()
                        .put("role", "user")
                        .put(
                            "parts",
                            JSONArray().put(
                                JSONObject().put("text", text)
                            )
                        )
                )

                val body = JSONObject()
                    .put(
                        "system_instruction",
                        JSONObject().put(
                            "parts",
                            JSONArray().put(
                                JSONObject().put(
                                    "text",
                                    MimiSystem
                                )
                            )
                        )
                    )
                    .put("contents", history)
                    .put(
                        "generationConfig",
                        JSONObject()
                            .put("temperature", 0.85)
                            .put("maxOutputTokens", 700)
                    )

                val safeModel = model.trim()

                if (
                    safeModel.isBlank() ||
                    safeModel.contains("/") ||
                    safeModel.contains("?")
                ) {
                    throw IllegalArgumentException(
                        "Nama model tidak valid: $safeModel"
                    )
                }

                val url = URL(
                    "https://generativelanguage.googleapis.com/v1beta/" +
                    "models/$safeModel:generateContent"
                )

                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 20000
                    readTimeout = 30000
                    doOutput = true

                    setRequestProperty(
                        "Content-Type",
                        "application/json; charset=utf-8"
                    )

                    // API key dikirim melalui header, bukan URL.
  
