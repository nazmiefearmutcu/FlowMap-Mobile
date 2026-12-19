package com.nazmiefearmutcu.flowmap.mobile.ui.screens.assistant

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.nazmiefearmutcu.flowmap.mobile.assistant.Access
import com.nazmiefearmutcu.flowmap.mobile.assistant.Bridge
import com.nazmiefearmutcu.flowmap.mobile.assistant.Chat
import com.nazmiefearmutcu.flowmap.mobile.assistant.ClaudeModel
import com.nazmiefearmutcu.flowmap.mobile.assistant.Msg
import com.nazmiefearmutcu.flowmap.mobile.assistant.Phone
import com.nazmiefearmutcu.flowmap.mobile.core.L
import com.nazmiefearmutcu.flowmap.mobile.core.openUrl
import com.nazmiefearmutcu.flowmap.mobile.core.tr
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.FmSheet
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.Fm
import kotlinx.coroutines.launch

/** The button that opens the assistant, where the logo used to be. */
@Composable
fun AssistantButton(onClick: () -> Unit) {
    Box(Modifier.size(46.dp).clip(RoundedCornerShape(50)).background(Fm.cyan).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(Icons.Default.AutoAwesome, tr("AI assistant", "Yapay zeka asistanı"), tint = Fm.bg, modifier = Modifier.size(24.dp))
    }
}

/** The chat with the assistant, over the whole app. */
@Composable
fun AssistantScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current
    remember { Chat.init(ctx) }
    val scope = rememberCoroutineScope()
    val msgs by Chat.messages.collectAsState()
    val busy by Chat.busy.collectAsState()
    val connected by Chat.connected.collectAsState()
    val model by Chat.model.collectAsState()
    var input by rememberSaveable { mutableStateOf("") }
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }
    var resumed by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { resumed++; onPauseOrDispose { } }
    val missing = remember(resumed, sheet, msgs.size) { Phone.accesses(ctx).take(4).any { !it.granted(ctx) } }
    val ears = remember { Ears(ctx, onText = { input = it }, onDone = { input = ""; Chat.send(ctx, it, spoken = true) }) }
    DisposableEffect(Unit) { onDispose { ears.close() } }
    fun send(t: String) { if (!busy && t.isNotBlank()) { input = ""; Chat.send(ctx, t) } }
    BackHandler(onBack = onClose)

    Column(Modifier.fillMaxSize().background(Fm.bg).clickable(enabled = false) { }.windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Round(Icons.AutoMirrored.Filled.ArrowBack, tr("Close", "Kapat"), onClose)
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text(tr("Assistant", "Asistan"), color = Fm.text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(if (connected) model.label else tr("Built-in · runs on this phone", "Yerleşik · bu telefonda çalışır"), color = Fm.textDim, fontSize = 12.sp)
            }
            if (msgs.isNotEmpty()) Round(Icons.Default.DeleteOutline, tr("Clear chat", "Sohbeti temizle")) { Chat.clear() }
            Box {
                Round(Icons.Default.Security, tr("Permissions", "İzinler")) { sheet = "access" }
                if (missing) Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(8.dp).clip(RoundedCornerShape(50)).background(Fm.yellow))
            }
            Round(Icons.Default.Tune, tr("Assistant settings", "Asistan ayarları")) { sheet = "connect" }
        }
        // A new message always comes into view; a growing answer stays in view unless the user scrolled up.
        val list = rememberLazyListState()
        LaunchedEffect(msgs.size) { if (msgs.isNotEmpty()) list.scrollToItem(0) }
        LaunchedEffect(msgs.lastOrNull()?.text?.length, msgs.lastOrNull()?.actions?.size) { if (list.firstVisibleItemIndex <= 1) list.scrollToItem(0) }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (msgs.isEmpty()) Welcome { input = it }
            else LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), state = list, reverseLayout = true, verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.Bottom)) {
                items(msgs.asReversed(), key = { it.id }) { m -> Line(m, busy && m === msgs.last()) { a -> if (a.type == "access" || a.type == "connect") sheet = a.type else Chat.press(ctx, m, a) } }
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(tr("Market brief", "Piyasa özeti"), tr("My alarms", "Alarmlarım"), tr("Top gainers", "En çok yükselenler"), "BTC RSI", tr("Bitcoin news", "Bitcoin haberleri"), tr("What can you do?", "Neler yapabilirsin?")).forEach { q -> Chip(q) { send(q) } }
        }
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.Bottom) {
            Box(Modifier.weight(1f).heightIn(min = 50.dp).clip(RoundedCornerShape(25.dp)).background(Fm.surfaceHigh).padding(horizontal = 18.dp, vertical = 14.dp), contentAlignment = Alignment.CenterStart) {
                if (input.isEmpty()) Text(if (ears.listening) tr("Listening…", "Dinliyorum…") else tr("Tell me when BTC hits 70k", "BTC 70 bin olunca haber ver"), color = Fm.textDim, fontSize = 16.sp, maxLines = 1)
                BasicTextField(
                    // Enter on a hardware keyboard sends too.
                    input, { if (it.endsWith('\n') && it.length == input.length + 1) send(input) else input = it }, Modifier.fillMaxWidth(), textStyle = TextStyle(color = Fm.text, fontSize = 16.sp), cursorBrush = SolidColor(Fm.cyan), maxLines = 5,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { send(input) }),
                )
            }
            Spacer(Modifier.size(8.dp))
            val (icon, label) = when {
                busy -> Icons.Default.Stop to tr("Stop", "Durdur")
                ears.listening -> Icons.Default.Stop to tr("Stop listening", "Dinlemeyi bitir")
                input.isBlank() && ears.available -> Icons.Default.Mic to tr("Speak", "Konuş")
                else -> Icons.AutoMirrored.Filled.Send to tr("Send", "Gönder")
            }
            Box(
                Modifier.size(50.dp).clip(RoundedCornerShape(50)).background(Fm.cyan).clickable {
                    when {
                        busy -> Chat.stop()
                        ears.listening -> ears.finish()
                        input.isBlank() && ears.available -> scope.launch { if (Bridge.ensure(ctx, Manifest.permission.RECORD_AUDIO)) ears.start() }
                        else -> send(input)
                    }
                },
                contentAlignment = Alignment.Center,
            ) { Icon(icon, label, tint = Fm.bg) }
        }
    }
    when (sheet) {
        "access" -> AccessSheet(resumed) { sheet = null }
        "connect" -> ConnectSheet { sheet = null }
    }
}

@Composable
private fun Round(icon: ImageVector, label: String, onClick: () -> Unit) = IconButton(onClick) { Icon(icon, label, tint = Fm.text) }

@Composable
private fun Chip(label: String, strong: Boolean = false, onClick: () -> Unit) {
    Text(
        label, color = if (strong) Fm.cyan else Fm.text, fontSize = 14.sp, fontWeight = if (strong) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(Fm.surfaceHigh).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

@Composable
private fun Welcome(onPick: (String) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(tr("What should I do?", "Ne yapayım?"), color = Fm.text, fontWeight = FontWeight.Bold, fontSize = 26.sp)
        Text(tr("Tap an example to edit and send it, or just write or speak.", "Düzenleyip göndermek için bir örneğe dokun ya da doğrudan yaz, konuş."), color = Fm.textDim, fontSize = 14.sp)
        Spacer(Modifier.size(8.dp))
        listOf(
            tr("Tell me when BTC drops below 60k", "BTC 60 binin altına düşerse haber ver"),
            tr("Ring an alarm if NVDA rises 5%", "NVDA %5 yükselirse alarm çal"),
            tr("Wake me at 7:30 tomorrow", "Yarın 7 buçukta uyandır"),
            tr("Remind me in 20 minutes to check ETH", "20 dakika sonra ETH'ye bakmamı hatırlat"),
            tr("Send me a brief every morning at 9", "Her sabah 9'da piyasa özeti gönder"),
            tr("Open the BTC 15m chart and add RSI", "BTC 15 dakikalık grafiği aç, RSI ekle"),
        ).forEach { q ->
            Text(q, color = Fm.text, fontSize = 16.sp, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onPick(q) }.padding(vertical = 13.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Line(m: Msg, waiting: Boolean, onAction: (com.nazmiefearmutcu.flowmap.mobile.assistant.Action) -> Unit) {
    if (m.me) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Text(m.text, color = Fm.text, fontSize = 16.sp, modifier = Modifier.widthIn(max = 320.dp).clip(RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp)).background(Fm.surfaceTop).padding(horizontal = 16.dp, vertical = 11.dp))
        }
        return
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        m.done.forEach { Text(it, color = Fm.text, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Fm.surface).padding(14.dp)) }
        if (m.text.isNotEmpty()) SelectionContainer { Text(m.text, color = Fm.text, fontSize = 16.sp, lineHeight = 23.sp) }
        else if (waiting) Text(tr("Working…", "Bakıyorum…"), color = Fm.textDim, fontSize = 16.sp)
        if (!waiting && m.actions.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            m.actions.distinctBy { it.type + it.arg }.forEach { a -> Chip(a.label, strong = true) { onAction(a) } }
        }
    }
}

/** Everything the assistant may use, with one button that asks for all of it. */
@Composable
private fun AccessSheet(resumed: Int, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    val list = remember(resumed, tick) { Phone.accesses(ctx).map { it to it.granted(ctx) } }
    suspend fun grant(a: Access) {
        if (a.request.isEmpty() || !Bridge.ensure(ctx, *a.request.toTypedArray())) {
            // Settings pages, and permissions Android no longer asks about after two refusals.
            val i = a.settings ?: Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}"))
            runCatching { ctx.startActivity(i) }
        }
        tick++
    }
    FmSheet(onDismiss, tr("Permissions", "İzinler")) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            if (list.any { !it.second }) TextButton(onClick = {
                scope.launch {
                    val ask = list.filter { !it.second }.flatMap { it.first.request }
                    if (ask.isNotEmpty()) Bridge.ensure(ctx, *ask.toTypedArray())
                    tick++
                    // Android opens the remaining ones one page at a time; tapping again continues.
                    if (ask.isEmpty()) list.firstOrNull { !it.second }?.let { grant(it.first) }
                }
            }) { Text(tr("Allow everything", "Hepsine izin ver"), color = Fm.cyan, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
            list.forEach { (a, ok) ->
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(enabled = !ok) { scope.launch { grant(a) } }, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                        Text(a.title, color = Fm.text, fontWeight = FontWeight.SemiBold)
                        Text(a.why, color = Fm.textDim, fontSize = 12.sp)
                    }
                    if (ok) Icon(Icons.Default.CheckCircle, tr("Allowed", "Açık"), tint = Fm.green) else Text(tr("Allow", "İzin ver"), color = Fm.cyan, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** Connects the user's own Claude API key and picks the model. */
@Composable
private fun ConnectSheet(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val connected by Chat.connected.collectAsState()
    val model by Chat.model.collectAsState()
    val speak by Chat.speak.collectAsState()
    var key by remember { mutableStateOf("") }
    var note by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    FmSheet(onDismiss, tr("Assistant settings", "Asistan ayarları")) {
        Column(Modifier.verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                tr("The built-in assistant understands commands and needs nothing else. With your own Claude API key it can also chat freely, combine several steps and explain data. Your questions then go from this phone to Anthropic, which bills your account for use.", "Yerleşik asistan komutları anlar, başka bir şey gerekmez. Kendi Claude API anahtarını bağlarsan serbestçe sohbet eder, birkaç adımı birleştirir ve verileri açıklar. O zaman soruların bu telefondan Anthropic'e gider ve kullanım kendi hesabına ücretlendirilir."),
                color = Fm.textDim, fontSize = 13.sp, lineHeight = 18.sp,
            )
            if (connected) Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CheckCircle, null, tint = Fm.green)
                Text(tr("Claude is connected", "Claude bağlı"), color = Fm.text, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(start = 8.dp))
                TextButton(onClick = { scope.launch { Chat.connect(null) } }) { Text(tr("Remove key", "Anahtarı sil"), color = Fm.red) }
            } else {
                OutlinedTextField(
                    key, { key = it; note = null }, Modifier.fillMaxWidth(), label = { Text("Claude API key (sk-ant-…)") }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Fm.text, unfocusedTextColor = Fm.text, focusedBorderColor = Fm.cyan, unfocusedBorderColor = Fm.outline, focusedLabelColor = Fm.cyan, unfocusedLabelColor = Fm.textDim, cursorColor = Fm.cyan),
                )
                Row {
                    TextButton(enabled = key.isNotBlank() && !checking, onClick = { checking = true; scope.launch { note = Chat.connect(key); if (note == null) key = ""; checking = false } }) {
                        Text(if (checking) tr("Checking…", "Deneniyor…") else tr("Connect", "Bağla"), color = if (key.isBlank()) Fm.textDim else Fm.cyan, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { ctx.openUrl("https://platform.claude.com/settings/keys") }) { Text(tr("Get a key", "Anahtar al"), color = Fm.cyan) }
                }
                Text(tr("The key is encrypted on this phone and left out of backups.", "Anahtar bu telefonda şifreli saklanır, yedeklere girmez."), color = Fm.textDim, fontSize = 12.sp)
            }
            note?.let { Text(it, color = Fm.yellow, fontSize = 13.sp) }
            ClaudeModel.entries.forEach { m ->
                Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).clickable { Chat.setModel(m) }, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(m.label, color = Fm.text, fontWeight = FontWeight.SemiBold)
                        Text(m.detail, color = Fm.textDim, fontSize = 12.sp)
                    }
                    if (m == model) Icon(Icons.Default.CheckCircle, tr("Selected", "Seçili"), tint = Fm.cyan)
                }
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { Chat.setSpeak(!speak) }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Read answers aloud", "Yanıtları sesli oku"), color = Fm.text, fontWeight = FontWeight.SemiBold)
                    Text(tr("When you asked by voice", "Sesle sorduğunda"), color = Fm.textDim, fontSize = 12.sp)
                }
                Switch(speak, Chat::setSpeak, colors = SwitchDefaults.colors(checkedTrackColor = Fm.cyan, checkedThumbColor = Fm.bg))
            }
        }
    }
}

/** Speech to text with the phone's own recogniser. */
private class Ears(private val ctx: Context, private val onText: (String) -> Unit, private val onDone: (String) -> Unit) : RecognitionListener {
    val available = SpeechRecognizer.isRecognitionAvailable(ctx)
    var listening by mutableStateOf(false)
        private set
    private var rec: SpeechRecognizer? = null

    fun start() {
        Chat.stop()
        val r = rec ?: SpeechRecognizer.createSpeechRecognizer(ctx).also { it.setRecognitionListener(this); rec = it }
        listening = true
        r.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (L.turkish) "tr-TR" else "en-US").putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true),
        )
    }

    fun finish() { rec?.stopListening() }
    fun close() { rec?.destroy(); rec = null; listening = false }

    private fun best(b: Bundle?) = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
    override fun onPartialResults(b: Bundle?) { best(b).let { if (it.isNotEmpty()) onText(it) } }
    override fun onResults(b: Bundle?) { listening = false; best(b).let { if (it.isNotEmpty()) onDone(it) } }
    override fun onError(error: Int) {
        listening = false
        val why = when (error) {
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> tr("I did not hear anything.", "Bir şey duyamadım.")
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> tr("Speech recognition needs a connection.", "Ses tanıma için bağlantı gerekli.")
            else -> tr("Speech recognition is not available right now.", "Ses tanıma şu an kullanılamıyor.")
        }
        android.widget.Toast.makeText(ctx, why, android.widget.Toast.LENGTH_SHORT).show()
    }
    override fun onReadyForSpeech(b: Bundle?) = Unit
    override fun onBeginningOfSpeech() = Unit
    override fun onRmsChanged(v: Float) = Unit
    override fun onBufferReceived(b: ByteArray?) = Unit
    override fun onEndOfSpeech() = Unit
    override fun onEvent(t: Int, b: Bundle?) = Unit
}
