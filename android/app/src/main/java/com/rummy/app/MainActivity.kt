@file:OptIn(ExperimentalMaterial3Api::class)

package com.rummy.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        GameClient.init(this)
        setContent { RummyTheme { Root() } }
    }
}

@Composable
private fun Root() {
    val s = GameClient.state
    BackHandler(enabled = s != null) { GameClient.leaveDialog = true }

    when {
        s == null -> HomeScreen()
        s.phase == "lobby" -> LobbyScreen(s)
        else -> TableScreen(s)
    }

    val inv = GameClient.invites.firstOrNull()
    if (inv != null && s == null) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Game invitation") },
            text = { Text("${inv.from} invited you to play Indian Classic Rummy.") },
            confirmButton = {
                Button(onClick = { GameClient.replyInvite(inv.id, true) }) { Text("Accept") }
            },
            dismissButton = {
                TextButton(onClick = { GameClient.replyInvite(inv.id, false) }) { Text("Decline") }
            }
        )
    }

    if (GameClient.leaveDialog && s != null) {
        AlertDialog(
            onDismissRequest = { GameClient.leaveDialog = false },
            title = { Text("Leave the game?") },
            text = { Text("If a game is running you will be dropped from it.") },
            confirmButton = {
                Button(onClick = {
                    GameClient.leaveDialog = false
                    GameClient.leave()
                }) { Text("Leave") }
            },
            dismissButton = { TextButton(onClick = { GameClient.leaveDialog = false }) { Text("Stay") } }
        )
    }
}
