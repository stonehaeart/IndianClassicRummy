package com.rummy.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val SUIT_SYMBOLS = listOf("\u2660", "\u2665", "\u2666", "\u2663")

fun rankLabel(r: Int): String = when (r) {
    1 -> "A"
    11 -> "J"
    12 -> "Q"
    13 -> "K"
    else -> r.toString()
}

@Composable
fun CardView(
    id: Int,
    wild: Int,
    selected: Boolean = false,
    width: Dp = 44.dp,
    onClick: (() -> Unit)? = null
) {
    val r = Rules.rank(id)
    val s = Rules.suit(id)
    val printedJoker = r == 0
    val isWild = !printedJoker && r == wild
    val ink = when {
        printedJoker -> Color(0xFF6A1B9A)
        s == 1 || s == 2 -> Color(0xFFD32F2F)
        else -> Color(0xFF212121)
    }
    val shape = RoundedCornerShape(8.dp)
    var m = Modifier
        .offset(y = if (selected) (-10).dp else 0.dp)
        .size(width, width * 1.4f)
        .shadow(2.dp, shape)
        .clip(shape)
        .background(Color.White)
    if (selected) m = m.border(2.dp, Color(0xFFFFB300), shape)
    if (onClick != null) m = m.clickable { onClick() }
    Box(m) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            if (printedJoker) {
                Text("\u2605", color = ink, fontSize = 20.sp)
                Text("JOKER", color = ink, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            } else {
                Text(rankLabel(r), color = ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(SUIT_SYMBOLS[s], color = ink, fontSize = 17.sp)
            }
        }
        if (isWild) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(2.dp)
                    .background(Color(0xFF6A1B9A), RoundedCornerShape(4.dp))
                    .padding(horizontal = 3.dp)
            ) {
                Text("W", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun CardBack(label: String, width: Dp = 52.dp, glow: Boolean = false, onClick: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(8.dp)
    var m = Modifier
        .size(width, width * 1.4f)
        .shadow(2.dp, shape)
        .clip(shape)
        .background(Color(0xFF1A237E))
        .border(if (glow) 3.dp else 2.dp, if (glow) Color(0xFFFFB300) else Color.White, shape)
    if (onClick != null) m = m.clickable { onClick() }
    Box(m, contentAlignment = Alignment.Center) {
        Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}
