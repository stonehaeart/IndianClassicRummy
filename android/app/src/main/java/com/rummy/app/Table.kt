@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class
)

package com.rummy.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val FELT = Color(0xFF0B3D2E)
private val AMBER = Color(0xFFFFB300)

@Composable
fun TableScreen(s: RoomState) {
    val me = s.players.firstOrNull { it.id == s.you }
    val myStatus = me?.status ?: "active"
    val myTurn = s.phase == "playing" && s.turn == s.you
    val drawPhase = myTurn && s.turnPhase == "draw"
    val discardPhase = myTurn && s.turnPhase == "discard"
    val wild = s.wild
    val sel = GameClient.selected
    var showChat by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf("") }

    val now by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            delay(500)
            value = System.currentTimeMillis()
        }
    }
    val elapsed = ((now - s.receivedAt) / 1000).toInt()
    val turnLeft = (s.turnLeft - elapsed).coerceAtLeast(0)
    val showLeft = (s.showLeft - elapsed).coerceAtLeast(0)
    val declarerName = s.players.firstOrNull { it.id == s.declarer }?.name ?: ""
    val mustShow = s.phase == "showdown" && myStatus == "active" && s.declarer != s.you

    // If you do not tap Show in time, your current arrangement is sent for you.
    LaunchedEffect(s.phase, myStatus, s.receivedAt) {
        if (mustShow) {
            delay(((s.showLeft - 4).coerceAtLeast(0)) * 1000L)
            GameClient.showCurrent()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(FELT)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // ---- top bar
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Indian Classic Rummy", color = Color.White, fontWeight = FontWeight.Black)
                    Text("Deal ${s.round} of ${s.rounds}  \u00B7  Made by Kaladharan", color = Color(0xFFB0BEC5), fontSize = 12.sp)
                }
                FilledTonalButton(onClick = {
                    GameClient.unread = 0
                    showChat = true
                }) { Text(if (GameClient.unread > 0) "Chat (${GameClient.unread})" else "Chat") }
                Spacer(Modifier.width(6.dp))
                TextButton(onClick = { GameClient.leaveDialog = true }) { Text("Leave", color = Color(0xFFFFCDD2)) }
            }
            if (GameClient.connection != "open") {
                Text("Reconnecting...", color = AMBER, fontSize = 12.sp)
            }

            // ---- opponents
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (p in s.players.filter { it.id != s.you }) {
                    OpponentChip(p, s.turn == p.id && s.phase == "playing", turnLeft, Modifier.weight(1f))
                }
            }

            // ---- piles
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Top
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CardBack("${s.stock}", 56.dp, glow = drawPhase) { if (drawPhase) GameClient.draw("stock") }
                    Text("Draw pile", color = Color.White, fontSize = 11.sp)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (s.discardTop >= 0) {
                        CardView(s.discardTop, wild, width = 56.dp, onClick = {
                            if (drawPhase) GameClient.draw("discard")
                        })
                    } else {
                        Box(Modifier.size(56.dp, 78.dp).border(2.dp, Color(0x66FFFFFF), RoundedCornerShape(8.dp)))
                    }
                    Text("Discard", color = Color.White, fontSize = 11.sp)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier
                            .size(56.dp, 78.dp)
                            .background(Color(0xFF6A1B9A), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("\u2605", color = Color.White, fontSize = 18.sp)
                            Text(if (wild >= 1) rankLabel(wild) else "-", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text("Wild joker", color = Color.White, fontSize = 11.sp)
                }
            }

            // ---- status line
            val status = when {
                s.phase == "showdown" && s.declarer == s.you -> "You declared! Waiting for the others to show."
                mustShow -> "$declarerName declared! Arrange your cards and tap Show (${showLeft}s)."
                s.phase == "showdown" -> "$declarerName declared. Waiting for the others..."
                drawPhase -> "Your turn: tap the draw pile or the discard pile (${turnLeft}s)"
                discardPhase -> "Tap a card, then Discard. Or select your finish card and Declare (${turnLeft}s)"
                s.phase == "playing" ->
                    "${s.players.firstOrNull { it.id == s.turn }?.name ?: ""}'s turn (${turnLeft}s)"
                else -> ""
            }
            Text(
                status, color = if (myTurn || mustShow) AMBER else Color.White,
                fontWeight = FontWeight.Bold, fontSize = 14.sp,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center
            )
            if (GameClient.error.isNotEmpty()) {
                Text(GameClient.error, color = Color(0xFFFFCDD2), fontSize = 12.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            }

            // ---- your hand
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (g in GameClient.groups) GroupBox(g, wild)
                }
            }

            // ---- actions
            if (mustShow) {
                Button(
                    onClick = { GameClient.showCurrent() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) { Text("Show my cards") }
            } else if (myStatus == "active" && s.phase == "playing") {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallBtn("Group", sel.size >= 2, Modifier.weight(1f)) { GameClient.groupSelected() }
                    SmallBtn("Split", sel.isNotEmpty(), Modifier.weight(1f)) { GameClient.splitSelected() }
                    SmallBtn("Sort", true, Modifier.weight(1f)) { GameClient.sortHand() }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallBtn("Discard", discardPhase && sel.size == 1, Modifier.weight(1f)) {
                        GameClient.discard(sel[0])
                    }
                    SmallBtn("Declare", discardPhase && sel.size == 1, Modifier.weight(1f)) { confirm = "declare" }
                    SmallBtn("Drop", drawPhase, Modifier.weight(1f)) { confirm = "drop" }
                }
            } else if (myStatus != "active" && s.phase == "playing") {
                Text(
                    "You are out of this deal. Watch the others and chat.",
                    color = Color.White, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center
                )
            }
        }
    }

    if (confirm == "drop") {
        AlertDialog(
            onDismissRequest = { confirm = "" },
            title = { Text("Drop this deal?") },
            text = { Text("You get 20 points if you drop before drawing, 40 points after your first draw.") },
            confirmButton = { Button(onClick = { GameClient.drop(); confirm = "" }) { Text("Drop") } },
            dismissButton = { TextButton(onClick = { confirm = "" }) { Text("Cancel") } }
        )
    }
    if (confirm == "declare" && sel.size == 1) {
        val ok = GameClient.declareOk(sel[0])
        AlertDialog(
            onDismissRequest = { confirm = "" },
            title = { Text(if (ok) "Declare now?" else "Your cards are not valid") },
            text = {
                Text(
                    if (ok) "Your groups look valid. The selected card is your finish card."
                    else "You need at least two sequences, one of them pure (no joker), and every group must be valid. A wrong declaration costs 80 points."
                )
            },
            confirmButton = {
                Button(onClick = { GameClient.declare(sel[0]); confirm = "" }) {
                    Text(if (ok) "Declare" else "Declare anyway")
                }
            },
            dismissButton = { TextButton(onClick = { confirm = "" }) { Text("Keep playing") } }
        )
    }
    if (s.phase == "roundEnd" || s.phase == "gameEnd") ResultsDialog(s)
    if (showChat) ChatSheet { showChat = false }
}

@Composable
private fun SmallBtn(text: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick, enabled = enabled, modifier = modifier,
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
    ) { Text(text, fontSize = 13.sp) }
}

@Composable
private fun GroupBox(g: List<Int>, wild: Int) {
    val kind = Rules.classify(g, wild)
    val label = when (kind) {
        "pure" -> "Pure sequence"
        "seq" -> "Sequence"
        "set" -> "Set"
        else -> if (g.size >= 3) "Invalid" else ""
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier
                .background(Color(0x26FFFFFF), RoundedCornerShape(10.dp))
                .padding(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            for (id in g) {
                CardView(id, wild, selected = id in GameClient.selected, width = 40.dp, onClick = { GameClient.toggle(id) })
            }
        }
        if (label.isNotEmpty()) {
            Text(
                label, fontSize = 10.sp,
                color = if (kind != null) Color(0xFFA5D6A7) else Color(0xFFEF9A9A)
            )
        }
    }
}

@Composable
private fun OpponentChip(p: PlayerV, isTurn: Boolean, turnLeft: Int, modifier: Modifier) {
    val info = when (p.status) {
        "active" -> "${p.cards} cards"
        "dropped" -> "Dropped"
        "wrong" -> "Invalid"
        "shown" -> "Shown"
        "winner" -> "Declared"
        "timeout" -> "Timed out"
        else -> "Out"
    }
    var m = modifier
        .background(Color(0x26FFFFFF), RoundedCornerShape(16.dp))
    if (isTurn) m = m.border(2.dp, AMBER, RoundedCornerShape(16.dp))
    Column(m.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Avatar(p.name, 34)
        Text(p.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
        Text(
            if (!p.connected) "offline" else info,
            color = if (!p.connected) Color(0xFFFFCDD2) else Color(0xFFB0BEC5), fontSize = 11.sp
        )
        Text("Total ${p.score}", color = Color(0xFFB0BEC5), fontSize = 11.sp)
        if (isTurn) Text("${turnLeft}s", color = AMBER, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

private fun statusLabel(st: String): String = when (st) {
    "winner" -> "Declared"
    "shown" -> "Showed cards"
    "dropped" -> "Dropped"
    "wrong" -> "Invalid declaration"
    "timeout" -> "Ran out of time"
    else -> "Left"
}

@Composable
private fun ResultsDialog(s: RoomState) {
    val end = s.phase == "gameEnd"
    val isHost = s.host == s.you
    AlertDialog(
        onDismissRequest = {},
        title = { Text(if (end) "Game over" else "Deal ${s.round} of ${s.rounds}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (end) {
                    val best = s.results.minByOrNull { it.total }
                    if (best != null) {
                        Text(
                            "${best.name} wins with ${best.total} points!",
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold
                        )
                    }
                }
                for (r in s.results.sortedBy { it.total }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                r.name + if (r.id == s.you) " (you)" else "",
                                fontWeight = if (r.status == "winner") FontWeight.Bold else FontWeight.Normal
                            )
                            Text(
                                statusLabel(r.status), fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text("+${r.pts}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(14.dp))
                        Text("${r.total}", fontWeight = FontWeight.Bold)
                    }
                }
                Text("Lowest total wins.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            if (!end) {
                Button(onClick = { GameClient.next() }) { Text("Next deal") }
            } else if (isHost) {
                Button(onClick = { GameClient.again() }) { Text("Play again") }
            }
        },
        dismissButton = {
            if (end) TextButton(onClick = { GameClient.leave() }) { Text("Leave") }
        }
    )
}
