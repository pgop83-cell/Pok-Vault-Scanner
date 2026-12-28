package com.pokevault.scanner.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.pokevault.core.duel.ArenaGame
import com.pokevault.core.duel.Clan
import com.pokevault.core.duel.Fighter
import com.pokevault.core.duel.Level
import com.pokevault.core.duel.Phase
import com.pokevault.core.duel.RoomCode
import com.pokevault.scanner.AppViewModel
import com.pokevault.scanner.DuelUi
import com.pokevault.scanner.DuelViewModel
import com.pokevault.scanner.data.CardEntity


/** "Choque de Baúles": combate entre dos móviles con las cartas escaneadas. */
@Composable
fun DuelScreen(vm: AppViewModel, onExit: () -> Unit, duel: DuelViewModel = viewModel()) {
    val ui by duel.ui.collectAsState()
    val cards by vm.cards.collectAsState()
    var team by rememberSaveable { mutableStateOf(listOf<String>()) }
    var askLeave by remember { mutableStateOf(false) }
    val fighters = cards.filter(DuelViewModel::canFight)
    val chosen = team.mapNotNull { id -> fighters.firstOrNull { it.id == id } }

    val back: () -> Unit = {
        val s = ui
        when {
            s is DuelUi.Lobby -> onExit()
            s is DuelUi.Playing && s.session.game.ended == null && s.session.game.phase != Phase.FINISHED -> askLeave = true
            else -> duel.leave()
        }
    }
    BackHandler(onBack = back)

    // Con la pantalla apagada el móvil corta la conexión.
    val view = LocalView.current
    DisposableEffect(ui is DuelUi.Lobby) {
        view.keepScreenOn = ui !is DuelUi.Lobby
        onDispose { view.keepScreenOn = false }
    }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Sky, Color(0xFFFFE9C7))))) {
        when (val s = ui) {
            is DuelUi.Lobby -> DuelLobby(
                fighters, chosen, s.error,
                onToggle = { c ->
                    team = when {
                        c.id in team -> team - c.id
                        chosen.size >= ArenaGame.TEAM_SIZE -> team
                        else -> chosen.map { it.id } + c.id
                    }
                },
                onCreate = { online -> duel.createRoom(chosen, online) },
                onJoin = { code -> duel.joinRoom(chosen, code) },
                onPractice = { level -> duel.practice(chosen, fighters, level) },
                onBack = back,
            )
            is DuelUi.Waiting -> DuelWaiting(s.code, s.online, onCancel = back)
            DuelUi.Joining -> DuelWaiting(null, null, onCancel = back)
            is DuelUi.Playing -> ArenaScreen(s.session, sound = vm.sound, onLeave = back)
        }
    }

    if (askLeave) {
        AlertDialog(
            onDismissRequest = { askLeave = false },
            title = { Text("¿Salir de la partida?") },
            text = { Text("La partida se terminará.") },
            confirmButton = { TextButton(onClick = { askLeave = false; duel.leave() }) { Text("Salir", color = PokeRed) } },
            dismissButton = { TextButton(onClick = { askLeave = false }) { Text("Seguir jugando") } },
        )
    }
}

// ---------- Elegir equipo ----------

@Composable
internal fun DuelLobby(
    cards: List<CardEntity>,
    team: List<CardEntity>,
    error: String?,
    onToggle: (CardEntity) -> Unit,
    onCreate: (online: Boolean) -> Unit,
    onJoin: (String) -> Unit,
    onPractice: (Level) -> Unit,
    onBack: () -> Unit,
) {
    var help by rememberSaveable { mutableStateOf(false) }
    var code by rememberSaveable { mutableStateOf("") }
    val ready = team.isNotEmpty()

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onBack) { Text("⬅️", fontSize = 22.sp) }
                    Text("Choque de Baúles", color = Ink, fontSize = 25.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                    TextButton(onClick = { help = !help }) { Text("❓", fontSize = 22.sp) }
                }
                if (help) Rules()
                error?.let {
                    Text(
                        it, color = Color.White, fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(PokeRed).padding(12.dp)
                    )
                }
                if (cards.isEmpty()) {
                    Panel {
                        Text("Aún no tienes cartas para combatir", color = Ink, fontWeight = FontWeight.Black, fontSize = 18.sp)
                        Text("Aquí solo valen los Pokémon que escanees tú con la cámara. ¡Escanea uno y vuelve!", color = Muted)
                    }
                    return@Column
                }
                Panel {
                    Text("1. Elige tu equipo (${team.size}/${ArenaGame.TEAM_SIZE})", color = Ink, fontWeight = FontWeight.Black, fontSize = 18.sp)
                    Text("Toca hasta ${ArenaGame.TEAM_SIZE} cartas de abajo. Todas lanzan chispas a la vez.", color = Muted, fontSize = 13.sp)
                }
                Panel {
                    Text("2. Busca a tu rival", color = Ink, fontWeight = FontWeight.Black, fontSize = 18.sp)
                    Text("Uno crea la sala y le dice el código al otro:", color = Muted, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DuelButton("🏠 Misma wifi", Green, ready, Modifier.weight(1f)) { onCreate(false) }
                        DuelButton("🌍 Otra casa", Purple, ready, Modifier.weight(1f)) { onCreate(true) }
                    }
                    Text("¿Te han dado un código?", color = Muted, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = code, onValueChange = { code = RoomCode.clean(it) }, singleLine = true,
                            placeholder = { Text("Código") },
                            textStyle = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Black, color = Ink),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
                            modifier = Modifier.weight(1.2f)
                        )
                        DuelButton("¡Entrar!", PokeRed, ready && code.length == RoomCode.LENGTH, Modifier.weight(1f)) { onJoin(code) }
                    }
                }
                Panel {
                    Text("O practica contra la app", color = Ink, fontWeight = FontWeight.Black, fontSize = 18.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Level.entries.forEach { l ->
                            DuelButton(l.label, Color(0xFF2F8FD8), ready, Modifier.weight(1f)) { onPractice(l) }
                        }
                    }
                }
            }
        }
        items(cards, key = { it.id }) { c ->
            val pos = team.indexOfFirst { it.id == c.id }
            val clan = Clan.of(c.types)
            Column(
                Modifier.clip(RoundedCornerShape(14.dp)).background(if (pos >= 0) Yellow else CardWhite)
                    .border(3.dp, clanColor(clan), RoundedCornerShape(14.dp)).clickable { onToggle(c) }.padding(5.dp)
            ) {
                Box {
                    DuelCard(c.imageUrl, clan, Modifier.fillMaxWidth(), large = false)
                    if (pos >= 0) {
                        Text(
                            "${pos + 1}", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black,
                            modifier = Modifier.align(Alignment.TopEnd).clip(RoundedCornerShape(50)).background(PokeRed).padding(horizontal = 9.dp, vertical = 1.dp)
                        )
                    }
                }
                Text(c.name, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val f = Fighter(c.name, c.hp, clan)
                Text("${clan.icon} ❤️${f.maxLife} 💪${f.strength}", color = Muted, fontSize = 11.sp, maxLines = 1)
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun Rules() = Panel {
    Text("Jugáis los dos a la vez, sin turnos:", color = Ink, fontWeight = FontWeight.Bold)
    listOf(
        "👆 Tus cartas fabrican chispas. Lánzalas hacia arriba y caerán en el móvil de tu rival.",
        "💥 Las que te caen a ti, explótalas con un toque...",
        "↩️ ...o devuélvelas deslizando hacia arriba. ¡Vuelven más rápidas y pegan más!",
        "🌟 Al defender llenas el SÚPER: tres chispas gigantes, de dos toques cada una.",
        "🎁 Abre los regalos que pasan: curan, protegen o aceleran.",
        "☀️ Sol pega más a 🌿 Bosque, 🌿 a 🌊 Mar y 🌊 a ☀️.",
    ).forEach { Text(it, color = Ink, fontSize = 14.sp) }
    Text("Gana quien deje al rival sin cartas o tenga más vida a los ${ArenaGame.MATCH_S.toInt()} segundos.", color = Ink, fontWeight = FontWeight.Bold)
}

// ---------- Esperando ----------

@Composable
internal fun DuelWaiting(code: String?, online: Boolean?, onCancel: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        if (code == null) {
            Text(if (online == null) "Buscando la sala..." else "Preparando la sala...", color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Black)
        } else {
            Text("Dile este código a tu rival", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
            Text(
                "${code.take(3)} ${code.drop(3)}", color = Ink, fontSize = 46.sp, fontWeight = FontWeight.Black, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Yellow).padding(horizontal = 22.dp, vertical = 12.dp)
            )
            Text(
                if (online == true) "Los dos necesitáis internet." else "Los dos tenéis que estar en la misma wifi.",
                color = Muted, textAlign = TextAlign.Center
            )
            Text("Esperando a tu rival. No cierres la app.", color = Muted, textAlign = TextAlign.Center)
        }
        CircularProgressIndicator(color = Purple)
        TextButton(onClick = onCancel) { Text("Cancelar", color = PokeRed, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
    }
}

// ---------- Piezas ----------

/** La carátula guardada en el baúl; si no hay o no carga, el emblema de su clan. */
@Composable
internal fun DuelCard(imageUrl: String?, clan: Clan, modifier: Modifier, large: Boolean = true) {
    val url = cardImageUrl(imageUrl, large)
    var failed by remember(url) { mutableStateOf(false) }
    val shape = modifier.aspectRatio(63f / 88f).clip(RoundedCornerShape(10.dp))
    if (url != null && !failed) {
        AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Fit, onError = { failed = true }, modifier = shape)
    } else {
        Box(shape.background(clanColor(clan)), contentAlignment = Alignment.Center) { Text(clan.icon, fontSize = 40.sp) }
    }
}

@Composable
private fun Panel(content: @Composable () -> Unit) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardWhite).padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp)
) { content() }

@Composable
internal fun DuelButton(text: String, color: Color, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(
        text, color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp, textAlign = TextAlign.Center,
        modifier = modifier.alpha(if (enabled) 1f else 0.4f).clip(RoundedCornerShape(16.dp)).background(color)
            .clickable(enabled = enabled, onClick = onClick).padding(vertical = 12.dp, horizontal = 8.dp)
    )
}

internal fun clanColor(c: Clan): Color = when (c) {
    Clan.SOL -> Orange
    Clan.BOSQUE -> Color(0xFF4CC46B)
    Clan.MAR -> Color(0xFF3FA9F5)
    Clan.NEUTRO -> Color(0xFFC7CEDB)
}
