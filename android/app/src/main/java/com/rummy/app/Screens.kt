@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.rummy.app

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ------------------------------------------------------------------ Branding

@Composable
fun TitleHero(compact: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(if (compact) 28.dp else 40.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            Modifier.padding(if (compact) 16.dp else 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (!compact) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("\u2660", fontSize = 30.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text("\u2665", fontSize = 30.sp, color = androidx.compose.ui.graphics.Color(0xFFD32F2F))
                    Text("\u2666", fontSize = 30.sp, color = androidx.compose.ui.graphics.Color(0xFFD32F2F))
                    Text("\u2663", fontSize = 30.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            Text(
                "Indian Classic Rummy",
                style = if (compact) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                "Made by Kaladharan",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

// ------------------------------------------------------------------ Online players

@Composable
fun OnlinePlayers(onlyAvailable: Boolean) {
    val list = GameClient.online.filter { !onlyAvailable || it.status == "available" }
    if (list.isEmpty()) {
        Text(
            if (onlyAvailable) "Nobody else is free right now."
            else "Nobody else is online yet. Ask a friend to open the app and go online.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (u in list) {
            val free = u.status == "available"
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    Avatar(u.name)
                    Box(
                        Modifier
                            .size(12.dp)
                            .align(Alignment.BottomEnd)
                            .clip(CircleShape)
                            .background(if (free) androidx.compose.ui.graphics.Color(0xFF2E7D32) else androidx.compose.ui.graphics.Color(0xFFF9A825))
                    )
                }
                Spacer(Modifier.size(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(u.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (free) "Online" else "In a game",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(onClick = { GameClient.invite(u.id) }, enabled = free) { Text("Invite") }
            }
        }
    }
}

// ------------------------------------------------------------------ Home

@Composable
fun HomeScreen() {
    var name by remember { mutableStateOf(GameClient.name) }
    var server by remember { mutableStateOf(GameClient.serverUrl) }
    val onlineNow = GameClient.wantOnline

    Scaffold { pad ->
        Column(
            Modifier
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            TitleHero()
            Text(
                "13 cards. Up to 4 players. Invite friends who are online.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            ElevatedCard(shape = RoundedCornerShape(36.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("You", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = name, onValueChange = { name = it.take(16) },
                        label = { Text("Your name") }, singleLine = true, enabled = !onlineNow,
                        shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = server, onValueChange = { server = it },
                        label = { Text("Server address") },
                        placeholder = { Text("wss://your-rummy-server.onrender.com") },
                        singleLine = true, enabled = !onlineNow,
                        shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()
                    )
                    if (!onlineNow) {
                        Button(
                            onClick = {
                                if (name.isBlank()) GameClient.error = "Enter your name first."
                                else GameClient.goOnline(name, server)
                            },
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                        ) { Text("Go online", style = MaterialTheme.typography.titleMedium) }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (!GameClient.registered) LoadingIndicator(Modifier.size(44.dp))
                            Text(
                                if (GameClient.registered) "You are online as ${GameClient.name}"
                                else "Connecting... a sleeping server can take about a minute.",
                                color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedButton(onClick = { GameClient.goOffline() }, modifier = Modifier.fillMaxWidth()) {
                            Text("Go offline")
                        }
                    }
                    if (GameClient.lastCode.isNotEmpty()) {
                        FilledTonalButton(onClick = { GameClient.rejoin() }, modifier = Modifier.fillMaxWidth()) {
                            Text("Rejoin your game")
                        }
                    }
                }
            }

            if (onlineNow && GameClient.registered) {
                ElevatedCard(shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Players online", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            "Tap Invite to ask someone to play. They get a pop-up and can accept or decline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OnlinePlayers(onlyAvailable = false)
                    }
                }
            }

            if (GameClient.error.isNotEmpty()) {
                Text(GameClient.error, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

// ------------------------------------------------------------------ Lobby

@Composable
fun LobbyScreen(s: RoomState) {
    var showChat by remember { mutableStateOf(false) }
    val isHost = s.host == s.you

    Scaffold { pad ->
        Column(
            Modifier
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            TitleHero(compact = true)
            Text("Waiting room", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)

            Text("Players (${s.players.size}/${s.max})", style = MaterialTheme.typography.titleMedium)
            for (p in s.players) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Avatar(p.name)
                    Spacer(Modifier.size(12.dp))
                    Text(
                        p.name + if (p.id == s.you) " (you)" else "",
                        modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium
                    )
                    if (p.id == s.host) Text("Host", color = MaterialTheme.colorScheme.primary)
                    else if (!p.connected) Text("offline", color = MaterialTheme.colorScheme.error)
                }
            }

            if (isHost) {
                ElevatedCard(shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Deals per game", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (n in listOf(1, 2, 3, 5)) {
                                FilterChip(selected = s.rounds == n, onClick = { GameClient.setRounds(n) }, label = { Text("$n") })
                            }
                        }
                    }
                }
                if (s.players.size < s.max) {
                    ElevatedCard(shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Invite more players", style = MaterialTheme.typography.titleMedium)
                            OnlinePlayers(onlyAvailable = true)
                        }
                    }
                }
            } else {
                Text(
                    "${s.rounds} deal${if (s.rounds > 1) "s" else ""}. Waiting for the host to start...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (GameClient.error.isNotEmpty()) Text(GameClient.error, color = MaterialTheme.colorScheme.error)

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(onClick = {
                    GameClient.unread = 0
                    showChat = true
                }, modifier = Modifier.height(56.dp)) {
                    Text(if (GameClient.unread > 0) "Chat (${GameClient.unread})" else "Chat")
                }
                if (isHost) {
                    Button(
                        onClick = { GameClient.start() },
                        enabled = s.players.size >= 2,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                    ) { Text("Start game", style = MaterialTheme.typography.titleMedium) }
                }
            }
            TextButton(onClick = { GameClient.leaveDialog = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Leave")
            }
        }
    }
    if (showChat) ChatSheet { showChat = false }
}

@Composable
fun Avatar(name: String, size: Int = 40) {
    Box(
        Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Text(
            name.take(1).uppercase(), fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}

// ------------------------------------------------------------------ Chat

private val QUICK = listOf("Nice!", "Good game", "Hurry up", "Oops", "Thanks", "Wow!")

@Composable
fun ChatSheet(onClose: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val msgs = GameClient.chat
    val me = GameClient.state?.you ?: ""

    DisposableEffect(Unit) {
        GameClient.chatOpen = true
        GameClient.unread = 0
        onDispose { GameClient.chatOpen = false }
    }
    LaunchedEffect(msgs.size) {
        if (msgs.isNotEmpty()) listState.animateScrollToItem(msgs.size - 1)
    }

    ModalBottomSheet(onDismissRequest = onClose) {
        Column(
            Modifier
                .fillMaxWidth()
                .height(420.dp)
                .imePadding()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Table chat", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            LazyColumn(Modifier.weight(1f), state = listState, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(msgs.size) { i ->
                    val m = msgs[i]
                    if (m.id == "sys") {
                        Text(
                            m.text, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center
                        )
                    } else {
                        val mine = m.id == me
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                            Column(
                                Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(
                                        if (mine) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                if (!mine) Text(m.name, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                Text(m.text)
                            }
                        }
                    }
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(QUICK) { q ->
                    FilterChip(selected = false, onClick = { GameClient.sendChat(q) }, label = { Text(q) })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text, onValueChange = { text = it.take(200) },
                    placeholder = { Text("Message") }, singleLine = true,
                    shape = RoundedCornerShape(20.dp), modifier = Modifier.weight(1f)
                )
                Button(onClick = {
                    if (text.isNotBlank()) {
                        GameClient.sendChat(text.trim())
                        text = ""
                    }
                }) { Text("Send") }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
