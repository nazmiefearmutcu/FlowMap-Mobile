package com.nazmiefearmutcu.flowmap.mobile.assistant

import android.content.Context
import android.speech.tts.TextToSpeech
import com.nazmiefearmutcu.flowmap.mobile.core.L
import com.nazmiefearmutcu.flowmap.mobile.core.tr
import com.nazmiefearmutcu.flowmap.mobile.data.AppGraph
import com.nazmiefearmutcu.flowmap.mobile.data.userMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

/** One chat line. [done] are results of things the assistant did, shown as cards above [text]. */
data class Msg(val id: Long, val me: Boolean, val text: String, val done: List<String> = emptyList(), val actions: List<Action> = emptyList())

/** The conversation. It lives outside the screen, so an answer keeps coming while the user looks at a chart. */
object Chat {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var app: Context
    private lateinit var vault: KeyVault
    private val file get() = File(app.filesDir, "assistant_chat.json")

    val messages = MutableStateFlow<List<Msg>>(emptyList())
    val busy = MutableStateFlow(false)
    val connected = MutableStateFlow(false)
    val model = MutableStateFlow(ClaudeModel.OPUS)
    /** Reads answers to spoken questions aloud. */
    val speak = MutableStateFlow(true)

    private var key: String? = null
    private var claude: ClaudeBrain? = null
    private var local = LocalBrain()
    private var job: Job? = null
    private var tts: TextToSpeech? = null

    @Synchronized
    fun init(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext
        AppGraph.init(app)
        vault = KeyVault(app)
        key = vault.load()
        connected.value = key != null
        val p = AppGraph.settings.prefs
        model.value = ClaudeModel.entries.getOrElse(p.getInt("ai_model", 0)) { ClaudeModel.OPUS }
        speak.value = p.getBoolean("ai_speak", true)
        messages.value = runCatching { decode(file.readText()) }.getOrDefault(emptyList())
    }

    fun send(ctx: Context, text: String, spoken: Boolean = false) {
        val q = text.trim()
        if (q.isEmpty() || busy.value) return
        busy.value = true
        val earlier = messages.value.takeLast(12).joinToString("\n") { m -> (if (m.me) "User: " else "Assistant: ") + (m.done + m.text).filter { it.isNotEmpty() }.joinToString("\n") }
        val id = System.currentTimeMillis()
        messages.update { (it + Msg(id, true, q) + Msg(id + 1, false, "")).takeLast(200) }
        job = scope.launch {
            try {
                answer(ctx, q, id + 1, earlier)
            } catch (e: CancellationException) {
                claude = null
                edit(id + 1) { it.copy(text = (it.text + "\n" + tr("(stopped)", "(durduruldu)")).trim()) }
                throw e
            } catch (e: Exception) {
                edit(id + 1) { it.copy(text = e.userMessage()) }
            } finally {
                save()
                busy.value = false
            }
            if (spoken && speak.value) messages.value.lastOrNull { it.id == id + 1 }?.let { say((it.done + it.text).joinToString(". ")) }
        }
    }

    private suspend fun answer(ctx: Context, q: String, id: Long, earlier: String) {
        val k = key ?: return run(ctx, local.think(q), id)
        val brain = claude?.takeIf { !it.full } ?: ClaudeBrain(k, model.value).also { claude = it }
        var acted = false
        try {
            val text = brain.ask(ctx, q, earlier, onText = { t -> edit(id) { it.copy(text = t) } }) { out ->
                acted = true
                // Only results with buttons are worth a card; Claude puts the rest into words.
                if (out.actions.isNotEmpty()) edit(id) { it.copy(done = if (out.actions.any { a -> a.type != "chart" }) it.done + out.say else it.done, actions = it.actions + out.actions) }
            }
            edit(id) { it.copy(text = text) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            claude = null
            val why = if (e is ClaudeBrain.ApiError) e.message.orEmpty() else tr("Claude could not be reached.", "Claude'a ulaşılamadı.")
            // An alarm must not depend on a server: the built-in brain takes over when nothing has been done yet.
            val turn = if (acted) null else local.think(q)
            edit(id) { it.copy(text = "") }
            if (turn == null || turn.unknown) edit(id) { it.copy(text = why) } else {
                run(ctx, turn, id)
                edit(id) { it.copy(text = (it.text + "\n\n" + why + tr(" The built-in assistant answered.", " Yerleşik asistan yanıtladı.")).trim()) }
            }
        }
    }

    /** Runs what the built-in brain decided. */
    private suspend fun run(ctx: Context, t: Turn, id: Long) {
        t.say?.let { s -> edit(id) { it.copy(text = s, actions = if (t.unknown && key == null) listOf(Action(tr("Connect Claude for free chat", "Serbest sohbet için Claude'u bağla"), "connect", "")) else emptyList()) } }
        for (c in t.calls) {
            val out = if (c.tool == "list_alerts") ToolOut(Tools.list(ids = false)) else Tools.run(ctx, c.tool, c.args)
            edit(id) { it.copy(text = (it.text + "\n\n" + out.say).trim(), actions = (it.actions + out.actions).distinctBy { a -> a.type + a.arg }) }
        }
    }

    private fun edit(id: Long, f: (Msg) -> Msg) = messages.update { l -> l.map { if (it.id == id) f(it) else it } }

    fun stop() { job?.cancel(); tts?.stop() }

    fun clear() {
        stop()
        claude = null
        local = LocalBrain()
        messages.value = emptyList()
        scope.launch { file.delete() }
    }

    /** Runs an answer's button; undo also marks the message. The screen handles "access" and "connect". */
    fun press(ctx: Context, m: Msg, a: Action) {
        when (a.type) {
            "chart" -> Bridge.nav.tryEmit(Nav.Chart(a.arg))
            "undo_alert" -> AppGraph.alerts.remove(a.arg.toLong())
            "undo_reminder" -> AppGraph.reminders.remove(ctx, a.arg.toLong())
            "call" -> scope.launch { Phone.call(ctx, a.arg) }
            "message" -> Phone.message(ctx, a.arg.substringBefore('\n'), a.arg.substringAfter('\n'))
        }
        if (a.type.startsWith("undo")) {
            edit(m.id) { it.copy(text = (it.text + "\n" + tr("↩ Undone.", "↩ Geri alındı.")).trim(), actions = it.actions - a) }
            scope.launch { save() }
        }
    }

    /** Checks and stores a Claude API key, or removes it with null. Returns the problem, if any. */
    suspend fun connect(newKey: String?): String? {
        val k = newKey?.trim()?.takeIf { it.isNotEmpty() }
        if (k != null) ClaudeBrain(k, model.value).check()?.let { return it }
        vault.save(k)
        key = k
        claude = null
        connected.value = k != null
        return null
    }

    fun setModel(m: ClaudeModel) { model.value = m; claude = null; AppGraph.settings.prefs.edit().putInt("ai_model", m.ordinal).apply() }
    fun setSpeak(b: Boolean) { speak.value = b; AppGraph.settings.prefs.edit().putBoolean("ai_speak", b).apply(); if (!b) tts?.stop() }

    private fun say(text: String) {
        // Emoji and symbols would be read out by name.
        val clean = text.replace(Regex("[^\\p{L}\\p{N}\\p{P}\\s%+$]"), " ").take(600)
        fun go(t: TextToSpeech) { t.language = if (L.turkish) Locale.forLanguageTag("tr-TR") else Locale.US; t.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "answer") }
        tts?.let { return go(it) }
        tts = TextToSpeech(app) { if (it == TextToSpeech.SUCCESS) tts?.let(::go) else tts = null }
    }

    @Synchronized
    private fun save() { runCatching { file.writeText(encode(messages.value.takeLast(100))) } }

    fun encode(l: List<Msg>): String = JSONArray(l.map { m ->
        JSONObject().put("i", m.id).put("m", m.me).put("t", m.text).put("d", JSONArray(m.done))
            .put("a", JSONArray(m.actions.map { JSONObject().put("l", it.label).put("t", it.type).put("a", it.arg) }))
    }).toString()

    fun decode(s: String): List<Msg> = JSONArray(s).let { l ->
        List(l.length()) { i ->
            val o = l.getJSONObject(i)
            val d = o.getJSONArray("d")
            val a = o.getJSONArray("a")
            Msg(o.getLong("i"), o.getBoolean("m"), o.getString("t"), List(d.length()) { d.getString(it) }, List(a.length()) { k -> a.getJSONObject(k).let { Action(it.getString("l"), it.getString("t"), it.getString("a")) } })
        }
    }
}
