package com.pokevault.scanner.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pokevault.core.duel.Clan
import com.pokevault.core.duel.OrbState
import com.pokevault.core.towers.TowersGame

private val titles = listOf("Tira dos torres", "¿Atacar o defender?", "Quién gana a quién", "Tres comodines", "Envía y espera")

/** Cómo se juega, en cinco páginas con dibujos. [onClose] recibe true si quiere practicar ya. */
@Composable
internal fun TowersTutorial(start: Int = 0, onClose: (practice: Boolean) -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(start) }
    val time = rememberSeconds()
    val last = page == titles.lastIndex
    // El fondo se queda los toques, para que no se pulse nada de detrás.
    Box(Modifier.fillMaxSize().background(Color(0xB0301050)).clickable(remember { MutableInteractionSource() }, null) {}, contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(16.dp).fillMaxWidth().candySurface(Color(0xFFFFFBF2), Color(0xFFB07BFF), 28.dp).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 20.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GameTitle(titles[page], 28.sp, color = Yellow, align = TextAlign.Center)
            Column(Modifier.fillMaxWidth().heightIn(min = 270.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
                when (page) {
                    0 -> Goal(time)
                    1 -> Choice(time)
                    2 -> Clans(time)
                    3 -> Tricks()
                    else -> Waiting(time)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                titles.indices.forEach { Box(Modifier.size(if (it == page) 14.dp else 10.dp).clip(CircleShape).background(if (it == page) Pink else Color(0xFFD8C2FF))) }
            }
            if (last) CandyButton("¡Practicar ahora!", Pink, Modifier.fillMaxWidth(), fontSize = 21.sp) { onClose(true) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (page > 0) CandyButton("Atrás", Purple, Modifier.weight(1f)) { page-- } else CandyButton("Saltar", Purple, Modifier.weight(1f)) { onClose(false) }
                CandyButton(if (last) "¡Entendido!" else "Siguiente", Green, Modifier.weight(1.4f)) { if (last) onClose(false) else page++ }
            }
        }
    }
}

@Composable
private fun Words(text: String) = Text(text, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)

@Composable
private fun MiniTower(color: Color, life: Float, size: Dp, time: State<Float>) = Canvas(Modifier.size(size * .84f, size)) { drawTower(color, life, time.value) }

@Composable
private fun Goal(time: State<Float>) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(0f, .6f, 0f).forEach { MiniTower(RivalTower, it, 84.dp, time) } }
    Words("Las torres rojas son de tu rival.")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(1f, .3f, 1f).forEach { MiniTower(MyTower, it, 84.dp, time) } }
    Words("Las azules son tuyas. ¡Tira dos rojas antes de que caigan dos azules!")
}

@Composable
private fun Choice(time: State<Float>) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Spark(Clan.SOL, 72.dp, time = time)
        Text("⚔️ 27", color = PokeRed.darker(.25f), fontSize = 26.sp, fontWeight = FontWeight.Black)
        Text("👉", fontSize = 28.sp)
        MiniTower(RivalTower, .6f, 84.dp, time)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Spark(Clan.MAR, 72.dp, time = time)
        Text("🛡️ 21", color = Blue.darker(.35f), fontSize = 26.sp, fontWeight = FontWeight.Black)
        Text("👉", fontSize = 28.sp)
        MiniTower(MyTower, 1f, 84.dp, time)
    }
    Words("Toca una carta y luego una torre: roja para atacarla, azul para defenderla. Cada carta hace una sola cosa por turno.")
}

@Composable
private fun Clans(time: State<Float>) {
    listOf(Clan.SOL to Clan.BOSQUE, Clan.BOSQUE to Clan.MAR, Clan.MAR to Clan.SOL).forEach { (a, b) ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Spark(a, 58.dp, time = time)
            Text("${a.label} gana a ${b.label}", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Black)
            Box(Modifier.graphicsLayer { alpha = .55f }) { Spark(b, 48.dp, OrbState.INCOMING, time) }
        }
    }
    Words("Si defiendes con el que gana, ¡el ataque rebota!")
}

@Composable
private fun Tricks() {
    listOf("🔨" to "Reparar cura ${TowersGame.REPAIR} a una torre tuya.", "⚡" to "Furia hace que un ataque pegue mucho más.", "🎭" to "Disfraz esconde qué carta ataca.").forEach { (icon, text) ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            Text(icon, fontSize = 40.sp)
            Text(text, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
    }
    Words("Cada uno vale una sola vez por partida. ¡Guárdalos para un buen momento!")
}

@Composable
private fun Waiting(time: State<Float>) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        MiniTower(MyTower, 1f, 96.dp, time)
        Text("💌", fontSize = 44.sp, modifier = Modifier.graphicsLayer { translationX = kotlin.math.sin(time.value * 2f) * 10.dp.toPx() })
        MiniTower(RivalTower, 1f, 96.dp, time)
    }
    Words("Envía tu turno y cierra la app si quieres. La partida espera a tu rival, aunque tarde días.")
    Words("Una mano 👇 te ayudará en los primeros turnos.")
}
