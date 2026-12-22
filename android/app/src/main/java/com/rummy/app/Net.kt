package com.rummy.app

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

data class PlayerV(
    val id: String,
    val name: String,
    val score: Int,
    val cards: Int,
    val status: String,
    val connected: Boolean,
    val roundPts: Int
)

data class ResultV(
    val id: String,
    val name: String,
    val pts: Int,
    val total: Int,
    val status: String
)

data class RoomState(
    val code: String,
    val you: String,
    val phase: String,
    val host: String,
    val round: Int,
    val rounds: Int,
    val max: Int,
    val players: List<PlayerV>,
    val hand: List<Int>,
    val stock: Int,
    val discardTop: Int,
    val wild: Int,
    val turn: String?,
    val turnPhase: String,
    val turnLeft: Int,
    val declarer: String?,
    val showLeft: Int,
    val results: List<ResultV>,
    val receivedAt: Long
)

data class ChatMsg(val id: String, val name: String, val text: String, val ts: Long)

data class OnlineV(val id: String, val name: String, val status: String)

data class InviteV(val id: String, val from: String)

/** Talks to the game server and holds everything the screens show. */
object GameClient {
    private val http = OkHttpClient.Builder().pingInterval(20, TimeUnit.SECONDS).build()
    private val main = Handler(Looper.getMainLooper())
    private lateinit var prefs: SharedPreferences
    private var ws: WebSocket? = null
    private var pending: JSONObject? = null
    private var pid = ""

    var connection by mutableStateOf("idle") // idle, connecting, open
    var error by mutableStateOf("")
    var state by mutableStateOf<RoomState?>(null)
    var name by mutableStateOf("")
    var serverUrl by mutableStateOf("")
    var lastCode by mutableStateOf("")
    var unread by mutableIntStateOf(0)
    var chatOpen = false
    var leaveDialog by mutableStateOf(false)
    var wantOnline by mutableStateOf(false)
    var registered by mutableStateOf(false)

    val online = mutableStateListOf<OnlineV>()
    val invites = mutableStateListOf<InviteV>()

    val chat = mutableStateListOf<ChatMsg>()
    val groups = mutableStateListOf<List<Int>>()
    val selected = mutableStateListOf<Int>()

    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = ctx.applicationContext.getSharedPreferences("rummy", Context.MODE_PRIVATE)
        pid = prefs.getString("pid", "") ?: ""
        if (pid.length < 8) {
            pid = UUID.randomUUID().toString()
            prefs.edit().putString("pid", pid).apply()
        }
        name = prefs.getString("name", "") ?: ""
        serverUrl = prefs.getString("server", "") ?: ""
        lastCode = prefs.getString("code", "") ?: ""
        wantOnline = prefs.getBoolean("online", false) && name.isNotBlank() && serverUrl.isNotBlank()
        if (wantOnline) connect()
    }

    fun goOnline(n: String, server: String) {
        saveSettings(n, server)
        error = ""
        wantOnline = true
        prefs.edit().putBoolean("online", true).apply()
        if (ws != null && connection == "open") {
            // already connected: just announce the (possibly new) name
            ws?.send(JSONObject().put("t", "hello").put("pid", pid).put("name", name).toString())
        } else {
            connect()
        }
    }

    fun goOffline() {
        wantOnline = false
        registered = false
        prefs.edit().putBoolean("online", false).apply()
        online.clear()
        invites.clear()
        ws?.close(1000, null)
        ws = null
        connection = "idle"
    }

    fun saveSettings(n: String, server: String) {
        name = n.trim()
        serverUrl = server.trim()
        prefs.edit().putString("name", name).putString("server", serverUrl).apply()
    }

    private fun clearCode() {
        lastCode = ""
        prefs.edit().putString("code", "").apply()
    }

    // ------------------------------------------------------------ connection

    private fun connect() {
        if (ws != null) return
        val url = serverUrl.trim()
        if (url.isEmpty()) {
            error = "Enter your server address first."
            return
        }
        val req = try {
            Request.Builder().url(url).build()
        } catch (e: IllegalArgumentException) {
            error = "That server address is not valid. It should look like wss://your-server.onrender.com"
            return
        }
        connection = "connecting"
        ws = http.newWebSocket(req, listener)
    }

    private val listener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            main.post {
                if (webSocket !== ws) return@post
                connection = "open"
                error = ""
                webSocket.send(
                    JSONObject().put("t", "hello").put("pid", pid).put("name", name).toString()
                )
                val p = pending
                pending = null
                if (p != null) {
                    webSocket.send(p.toString())
                } else if (state != null && lastCode.isNotEmpty()) {
                    webSocket.send(joinJson(lastCode).toString())
                }
            }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            main.post {
                try {
                    handle(JSONObject(text))
                } catch (e: Exception) {
                    // ignore a malformed message
                }
            }
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            main.post { lost(webSocket, null) }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            main.post { lost(webSocket, t) }
        }
    }

    private fun lost(socket: WebSocket, t: Throwable?) {
        if (socket !== ws) return
        ws = null
        connection = "idle"
        registered = false
        if (wantOnline || state != null) {
            if (t != null && state == null) {
                error = "Could not reach the server. If it was asleep, wait a minute. Trying again..."
            }
            main.postDelayed({
                if ((wantOnline || state != null) && ws == null) connect()
            }, 3000)
        }
    }

    private fun send(o: JSONObject) {
        val w = ws
        if (w != null && connection == "open") {
            w.send(o.toString())
        } else {
            pending = o
            connect()
        }
    }

    private fun joinJson(code: String): JSONObject =
        JSONObject().put("t", "join").put("pid", pid).put("name", name).put("code", code)

    // --------------------------------------------------------------- actions

    fun invite(userId: String) {
        error = ""
        send(JSONObject().put("t", "invite").put("to", userId))
    }

    fun replyInvite(id: String, accept: Boolean) {
        invites.removeAll { it.id == id }
        send(JSONObject().put("t", "inviteReply").put("id", id).put("accept", accept))
    }

    fun setRounds(n: Int) = send(JSONObject().put("t", "config").put("rounds", n))

    fun rejoin() {
        if (lastCode.isEmpty()) return
        error = ""
        wantOnline = true
        send(joinJson(lastCode))
    }

    fun start() = send(JSONObject().put("t", "start"))
    fun draw(from: String) = send(JSONObject().put("t", "draw").put("from", from))
    fun discard(card: Int) = send(JSONObject().put("t", "discard").put("card", card))
    fun drop() = send(JSONObject().put("t", "drop"))
    fun next() = send(JSONObject().put("t", "next"))
    fun again() = send(JSONObject().put("t", "again"))
    fun sendChat(text: String) = send(JSONObject().put("t", "chat").put("text", text))

    fun declare(finish: Int) {
        val gs = groups.map { g -> g.filter { it != finish } }.filter { it.isNotEmpty() }
        send(
            JSONObject().put("t", "declare").put("finish", finish)
                .put("groups", JSONArray(gs.map { JSONArray(it) }))
        )
    }

    fun showCurrent() {
        send(JSONObject().put("t", "show").put("groups", JSONArray(groups.map { JSONArray(it) })))
    }

    fun leave() {
        val w = ws
        if (w != null && connection == "open") w.send(JSONObject().put("t", "leave").toString())
        state = null
        chat.clear()
        groups.clear()
        selected.clear()
        unread = 0
        error = ""
        clearCode()
    }

    // ----------------------------------------------------------- arrangement

    private fun bySuit(ids: List<Int>): List<List<Int>> =
        ids.groupBy { Rules.suit(it) }.toSortedMap().values.map { g -> g.sortedBy { Rules.rank(it) } }

    private fun removeFromGroups(ids: Set<Int>) {
        val next = groups.map { g -> g.filter { it !in ids } }.filter { it.isNotEmpty() }
        groups.clear()
        groups.addAll(next)
    }

    private fun reconcile(hand: List<Int>) {
        val hs = hand.toSet()
        val kept = groups.map { g -> g.filter { it in hs } }.filter { it.isNotEmpty() }
        val present = kept.flatten().toSet()
        val fresh = hand.filter { it !in present }
        groups.clear()
        groups.addAll(kept)
        if (fresh.isNotEmpty()) {
            if (kept.isEmpty()) groups.addAll(bySuit(fresh)) else groups.add(fresh)
        }
        selected.retainAll(hs)
    }

    fun toggle(id: Int) {
        if (id in selected) selected.remove(id) else selected.add(id)
    }

    fun groupSelected() {
        if (selected.isEmpty()) return
        val sel = selected.toList()
        removeFromGroups(sel.toSet())
        groups.add(sel)
        selected.clear()
    }

    fun splitSelected() {
        if (selected.isEmpty()) return
        val sel = selected.toList()
        removeFromGroups(sel.toSet())
        sel.forEach { groups.add(listOf(it)) }
        selected.clear()
    }

    fun sortHand() {
        val all = groups.flatten()
        groups.clear()
        groups.addAll(bySuit(all))
        selected.clear()
    }

    /** True when the current arrangement would be a valid declaration with this finish card. */
    fun declareOk(finish: Int): Boolean {
        val wild = state?.wild ?: -1
        val gs = groups.map { g -> g.filter { it != finish } }.filter { it.isNotEmpty() }
        var pure = 0
        var seqs = 0
        for (g in gs) {
            when (Rules.classify(g, wild)) {
                "pure" -> { pure++; seqs++ }
                "seq" -> seqs++
                "set" -> {}
                else -> return false
            }
        }
        return pure >= 1 && seqs >= 2
    }

    // --------------------------------------------------------------- parsing

    private fun JSONArray.ints(): List<Int> = List(length()) { optInt(it) }

    private fun JSONObject.strOrNull(k: String): String? = if (isNull(k)) null else optString(k)

    private fun parseState(o: JSONObject): RoomState {
        val pa = o.optJSONArray("players") ?: JSONArray()
        val players = List(pa.length()) { i ->
            val p = pa.getJSONObject(i)
            PlayerV(
                p.optString("id"), p.optString("name"), p.optInt("score"), p.optInt("cards"),
                p.optString("status"), p.optBoolean("connected", true), p.optInt("roundPts")
            )
        }
        val ra = o.optJSONArray("results") ?: JSONArray()
        val results = List(ra.length()) { i ->
            val r = ra.getJSONObject(i)
            ResultV(r.optString("id"), r.optString("name"), r.optInt("pts"), r.optInt("total"), r.optString("status"))
        }
        return RoomState(
            code = o.optString("code"),
            you = o.optString("you"),
            phase = o.optString("phase"),
            host = o.optString("host"),
            round = o.optInt("round"),
            rounds = o.optInt("rounds"),
            max = o.optInt("max"),
            players = players,
            hand = (o.optJSONArray("hand") ?: JSONArray()).ints(),
            stock = o.optInt("stock"),
            discardTop = o.optInt("discardTop", -1),
            wild = o.optInt("wild", -1),
            turn = o.strOrNull("turn"),
            turnPhase = o.optString("turnPhase"),
            turnLeft = o.optInt("turnLeft"),
            declarer = o.strOrNull("declarer"),
            showLeft = o.optInt("showLeft"),
            results = results,
            receivedAt = System.currentTimeMillis()
        )
    }

    private fun handle(o: JSONObject) {
        when (o.optString("t")) {
            "state" -> {
                val s = parseState(o)
                state = s
                lastCode = s.code
                prefs.edit().putString("code", s.code).apply()
                reconcile(s.hand)
                error = ""
            }
            "chat" -> {
                val m = ChatMsg(o.optString("id"), o.optString("name"), o.optString("text"), o.optLong("ts"))
                chat.add(m)
                if (chat.size > 100) chat.removeAt(0)
                if (!chatOpen && m.id != "sys" && m.id != pid) unread++
            }
            "chatlog" -> {
                chat.clear()
                val a = o.optJSONArray("msgs") ?: JSONArray()
                for (i in 0 until a.length()) {
                    val m = a.getJSONObject(i)
                    chat.add(ChatMsg(m.optString("id"), m.optString("name"), m.optString("text"), m.optLong("ts")))
                }
            }
            "error" -> {
                error = o.optString("msg")
                if (o.optBoolean("fatal")) {
                    state = null
                    clearCode()
                }
            }
            "left" -> {
                state = null
                clearCode()
            }
            "online" -> {
                registered = true
                val a = o.optJSONArray("users") ?: JSONArray()
                online.clear()
                for (i in 0 until a.length()) {
                    val u = a.getJSONObject(i)
                    online.add(OnlineV(u.optString("id"), u.optString("name"), u.optString("status")))
                }
            }
            "invite" -> {
                val id = o.optString("id")
                if (invites.none { it.id == id }) invites.add(InviteV(id, o.optString("from")))
            }
            "inviteEnd" -> {
                val id = o.optString("id")
                invites.removeAll { it.id == id }
            }
        }
    }
}
