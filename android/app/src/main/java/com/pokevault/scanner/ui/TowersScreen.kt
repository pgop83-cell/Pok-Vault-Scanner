package com.pokevault.scanner.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pokevault.core.duel.Clan
import com.pokevault.core.duel.RoomCode
import com.pokevault.core.towers.Letter
import com.pokevault.core.towers.TowersGame
import com.pokevault.core.towers.Troop
import com.pokevault.scanner.AppViewModel
import com.pokevault.scanner.DuelViewModel
import com.pokevault.scanner.TowersUi
import com.pokevault.scanner.TowersViewModel
import com.pokevault.scanner.data.CardEntity
import com.pokevault.scanner.data.TowersMatch

/** "Guerra de Torres": juego por turnos que espera a que el otro responda. */
@Composable
fun TowersScreen(vm: AppViewModel, onExit: () -> Unit, towers: TowersViewModel = viewModel()) {
    val ui by towers.ui.collectAsState()
    val matches by towers.matches.collectAsState()
    val cards by vm.cards.collectAsState()
    val notice by towers.notice.collectAsState()
    val joining by towers.joining.collectAsState()
    val online by towers.online.collectAsState()

    val back: () -> Unit = { if (ui is TowersUi.List) onExit() else towers.list() }
    BackHandler(onBack = back)

    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { towers.keepLooking() } }

    when (val s = ui) {
        TowersUi.List -> TowersList(
            matches, notice, joining, onNew = { towers.newGame(solo = false) }, onSolo = { towers.newGame(solo = true) },
            onJoin = towers::join, onOpen = towers::open, onBack = back
        )
        is TowersUi.Pick -> TowersPick(cards.filter(DuelViewModel::canFight), onReady = towers::chooseTeam, onBack = back)
        is TowersUi.Board -> {
            val m = matches.firstOrNull { it.code == s.match }
            val game = s.draft ?: m?.letter?.game
            if (game == null) LaunchedEffect(s) { towers.list() }
            else TowersMatchScreen(
                game, m, drafting = s.draft != null, online = online,
                onSend = towers::play, onSeen = { m?.let { towers.markSeen(it.code) } }, onRematch = { m?.let { towers.rematch(it.code) } },
                onFinished = { won -> if (m != null && towers.claimReward(m.code)) vm.duelFinished(won) },
                onRename = { n -> m?.let { towers.rename(it.code, n) } }, onDelete = { m?.let { towers.delete(it.code) } }, onBack = back,
            )
        }
    }
}

// ---------- Lista de partidas ----------

@Composable
internal fun TowersList(
    matches: List<TowersMatch>, notice: String?, joining: Boolean, onNew: () -> Unit, onSolo: () -> Unit, onJoin: (String) -> Unit, onOpen: (String) -> Unit, onBack: () -> Unit,
) {
    var help by rememberSaveable { mutableStateOf(false) }
    var code by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        ScreenHeader("Guerra de Torres", onBack) { CandyButton("?", Orange, Modifier.size(50.dp), fontSize = 24.sp, minHeight = 50.dp) { help = !help } }
        if (help || matches.isEmpty()) TowersRules()
        notice?.let {
            Text(it, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().candySurface(PokeRed, PokeRed.darker(), 16.dp).padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 16.dp))
        }
        matches.sortedWith(compareBy({ !it.news }, { !it.waiting }, { -it.updatedAt })).forEach { MatchRow(it) { onOpen(it.code) } }
        CandyButton("Nueva partida", Pink, Modifier.fillMaxWidth(), fontSize = 24.sp, icon = "towers", minHeight = 72.dp, onClick = onNew)
        CandyPanel {
            Text("¿Te han dado un código?", color = Ink, fontWeight = FontWeight.Black, fontSize = 17.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                OutlinedTextField(
                    value = code, onValueChange = { code = RoomCode.clean(it) }, singleLine = true, placeholder = { Text("Código") }, shape = RoundedCornerShape(18.dp),
                    textStyle = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Black, color = Ink),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false), modifier = Modifier.weight(1.2f)
                )
                CandyButton(if (joining) "Buscando..." else "¡Entrar!", PokeRed, Modifier.weight(1f), enabled = !joining && code.length == RoomCode.LENGTH) { onJoin(code) }
            }
        }
        CandyButton("Practicar contra la app", Blue, Modifier.fillMaxWidth(), onClick = onSolo)
    }
}

@Composable
private fun MatchRow(m: TowersMatch, onClick: () -> Unit) {
    val g = m.letter.game
    val (status, color) = when {
        m.broken == TowersMatch.Broken.LEFT -> "Tu rival ha dejado la partida" to Muted
        m.broken == TowersMatch.Broken.TAKEN -> "Otro jugador entró antes" to Muted
        g.over -> (if (g.winner == m.me) "¡Has ganado!" else "Ha ganado ${m.nick}") to Purple
        m.myTurn -> "¡Te toca!" to PokeRed
        !m.solo && !m.sent -> "Tu turno se enviará cuando haya internet" to Orange
        else -> "Esperando su respuesta" to Muted
    }
    val highlight = m.broken == null && !g.over && m.myTurn || m.news
    Row(
        Modifier.fillMaxWidth().candySurface(if (highlight) Color(0xFFFFF3B8) else Color.White, if (highlight) Orange else Color(0xFFD8C2FF)).clip(RoundedCornerShape(20.dp))
            .clickable { Sfx.play("pop"); onClick() }.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Art("towers", Modifier.size(48.dp))
        Column(Modifier.weight(1f)) {
            Text(if (m.solo) "Práctica contra la app" else "Contra ${m.nick}", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(status, color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("🏰 ${g.standing(m.me)} - ${g.standing(m.me.other)}", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Black)
            Text(ago(m.updatedAt), color = Muted, fontSize = 12.sp)
        }
    }
}

internal fun ago(at: Long, now: Long = System.currentTimeMillis()): String {
    val min = (now - at) / 60_000
    return when {
        min < 2 -> "ahora"
        min < 60 -> "hace $min min"
        min < 120 -> "hace 1 hora"
        min < 24 * 60 -> "hace ${min / 60} horas"
        min < 48 * 60 -> "ayer"
        else -> "hace ${min / 1440} días"
    }
}

@Composable
private fun TowersRules() = CandyPanel {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Derriba dos torres de tu rival antes de que él derribe dos tuyas.", color = Ink, fontWeight = FontWeight.Black, fontSize = 16.sp)
        listOf(
            "👀 En tu turno ves qué te ataca y a qué torre.",
            "🛡️⚔️ Cada carta hace una sola cosa: defender una torre tuya o atacar una del rival.",
            "💌 Envías el turno y la partida espera a tu rival, aunque tarde días.",
            "☀️ Sol gana a 🌿 Bosque, 🌿 a 🌊 Mar y 🌊 a ☀️. Si defiendes con el que gana, ¡el ataque rebota!",
            "🔨 Reparar cura una torre, ⚡ Furia pega más y 🎭 Disfraz esconde quién ataca. Cada uno, una vez por partida.",
            "🔥 Los golpes son más fuertes en cada ronda.",
        ).forEach { Text(it, color = Ink, fontSize = 14.sp) }
    }
}

// ---------- Elegir equipo ----------

@Composable
internal fun TowersPick(cards: List<CardEntity>, onReady: (List<CardEntity>) -> Unit, onBack: () -> Unit, first: List<String> = emptyList()) {
    var team by rememberSaveable { mutableStateOf(first) }
    val chosen = team.mapNotNull { id -> cards.firstOrNull { it.id == id } }
    // Con pocas cartas no hace falta llenar el equipo: lo completan los ayudantes.
    val needed = minOf(TowersGame.TEAM, cards.size)
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3), modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScreenHeader("Tu equipo", onBack)
                    CandyPanel {
                        if (cards.isEmpty()) {
                            Text("Aún no tienes cartas para jugar", color = Ink, fontWeight = FontWeight.Black, fontSize = 18.sp)
                            Text("Aquí solo valen los Pokémon que escanees tú con la cámara. ¡Escanea uno y vuelve!", color = Muted)
                        } else {
                            Text("Elige ${if (needed == 1) "tu carta" else "$needed cartas"} (${chosen.size}/$needed)", color = Ink, fontWeight = FontWeight.Black, fontSize = 18.sp)
                            Text("⚔️ es lo que pega y 🛡️ lo que para. Mezcla clanes: ☀️ gana a 🌿, 🌿 a 🌊 y 🌊 a ☀️.", color = Muted, fontSize = 13.sp)
                            if (cards.size < TowersGame.TEAM) Text("Tienes menos de ${TowersGame.TEAM}, así que te echarán una mano unos ayudantes. ¡Escanea más para tener un equipo mejor!", color = Purple, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            items(cards, key = { it.id }) { c ->
                val clan = Clan.of(c.types)
                val on = c.id in team
                val t = Troop(c.name, c.hp, clan)
                Column(
                    Modifier.candySurface(if (on) Color(0xFFFFE36B) else Color.White, clanColor(clan), 16.dp).clip(RoundedCornerShape(16.dp))
                        .clickable { Sfx.play("pop"); team = if (on) team - c.id else if (chosen.size >= TowersGame.TEAM) team else chosen.map { it.id } + c.id }
                        .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 9.dp)
                ) {
                    DuelCard(c.imageUrl, clan, Modifier.fillMaxWidth())
                    Text(c.name, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${clan.icon} ⚔️${t.attack} 🛡️${t.defense}", color = Muted, fontSize = 11.sp, maxLines = 1)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
            CandyButton("Al azar", Blue, Modifier.weight(1f), enabled = cards.isNotEmpty()) { team = cards.shuffled().take(TowersGame.TEAM).map { it.id } }
            CandyButton("¡A jugar!", Pink, Modifier.weight(1.5f), enabled = cards.isNotEmpty() && chosen.size == needed, fontSize = 21.sp) { onReady(chosen) }
        }
    }
}

// ---------- Partida ----------

@Composable
internal fun TowersMatchScreen(
    game: TowersGame, match: TowersMatch?, drafting: Boolean, online: Boolean, onSend: (com.pokevault.core.towers.Move) -> Unit, onSeen: () -> Unit, onRematch: () -> Unit,
    onFinished: (won: Boolean) -> Unit, onRename: (String) -> Unit, onDelete: () -> Unit, onBack: () -> Unit, replayAt: Float? = null, startPlan: Plan? = null,
) {
    val me = match?.me ?: com.pokevault.core.towers.Side.HOST
    val nick = match?.nick ?: "Tu rival"
    val key = Triple(match?.code, match?.letter?.round, game.turn)
    val plan = remember(key, drafting) { startPlan ?: Plan() }
    var menu by remember { mutableStateOf(false) }
    // Lo que ha pasado en el último turno. Tras enviar el mío se ven sus ataques contra mí; al volver él, los míos contra él.
    val pending = !drafting && match != null && (match.seen < game.turn || remember(key) { mutableStateOf(match.seen == game.turn && game.toMove != me && System.currentTimeMillis() - match.updatedAt < 4_000) }.value)
    var watched by remember(key) { mutableStateOf(false) }
    val replay = remember(key, pending) { if (pending && game.lastClashes.isNotEmpty()) game.before()?.let { Replay(it, game) } else null }.takeIf { !watched }
    LaunchedEffect(key, replay == null) { if (pending && replay == null) onSeen() }
    LaunchedEffect(key, replay == null, game.over) { if (game.over && !drafting && replay == null) onFinished(game.winner == me) }
    AskForNotices(match != null && !match.solo && match.waiting)

    Column(Modifier.fillMaxSize().padding(top = 8.dp)) {
        Box(Modifier.padding(horizontal = 10.dp)) {
            ScreenHeader(
                when {
                    replay != null -> if (replay.target == me) "¡Te atacan!" else "¡Tu ataque!"
                    game.over && !drafting -> if (game.winner == me) "¡Has ganado!" else "¡Casi!"
                    match?.broken != null -> "Fin"
                    drafting || game.toMove == me -> "Te toca"
                    else -> "Turno enviado"
                }, onBack
            ) { if (match != null) CandyButton("⋯", Purple, Modifier.size(50.dp), fontSize = 22.sp, minHeight = 50.dp) { menu = true } }
        }
        TowersBoard(
            game, me, nick, plan, replay, footer = { Footer(game, match, online, onRematch, onBack) }, onReplayed = { watched = true; onSeen() },
            onSend = onSend.takeIf { !game.over && match?.broken == null && (drafting || game.toMove == me) }, modifier = Modifier.weight(1f).padding(top = 4.dp), replayAt = replayAt,
        )
    }
    if (menu && match != null) MatchMenu(match, onRename, onDelete) { menu = false }
}

@Composable
private fun Footer(g: TowersGame, m: TowersMatch?, online: Boolean, onRematch: () -> Unit, onBack: () -> Unit) {
    if (m == null) return
    CandyPanel(align = Alignment.CenterHorizontally) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                m.broken == TowersMatch.Broken.LEFT -> Note("Tu rival ha dejado esta partida.", "Puedes empezar otra cuando quieras.")
                m.broken == TowersMatch.Broken.TAKEN -> Note("Otro jugador entró antes con ese código.", "Pide a tu rival una partida nueva.")
                g.over -> {
                    Note(if (g.winner == m.me) "🏆 ¡Has derribado sus torres!" else "¡Buena partida! Esta vez gana ${m.nick}", null)
                    if (m.solo || Letter.starter(m.letter.round + 1) == m.me) CandyButton("¡Revancha!", PokeRed, Modifier.fillMaxWidth(), fontSize = 21.sp, onClick = onRematch)
                    else Text("La revancha la empieza ${m.nick}. Te avisaré cuando ataque.", color = Muted, textAlign = TextAlign.Center)
                }
                m.solo -> Note("La app está pensando...", null)
                g.turn == 1 && m.me == com.pokevault.core.towers.Side.HOST -> ShareCode(m, online)
                else -> SentNote(m, online)
            }
            CandyButton("Volver a mis partidas", Purple, Modifier.fillMaxWidth(), onClick = onBack)
        }
    }
}

@Composable
private fun Note(title: String, text: String?) {
    Text(title, color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
    text?.let { Text(it, color = Muted, textAlign = TextAlign.Center) }
}

@Composable
private fun SentNote(m: TowersMatch, online: Boolean) = when {
    m.sent -> Note("💌 Tu turno está enviado", "Puedes cerrar la app. La partida espera a ${m.nick}.")
    online -> Note("Enviando tu turno...", null)
    else -> Note("Ahora no hay conexión", "Tu turno está guardado en este móvil y se enviará solo cuando vuelva.")
}

@Composable
private fun ShareCode(m: TowersMatch, online: Boolean) {
    val context = LocalContext.current
    val pretty = "${m.code.take(3)} ${m.code.drop(3)}"
    Text("Dale este código a tu rival", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
    Text(pretty, color = Ink, fontSize = 40.sp, fontWeight = FontWeight.Black, maxLines = 1, modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(Yellow).padding(horizontal = 20.dp, vertical = 8.dp))
    CandyButton("Compartir código", Green, Modifier.fillMaxWidth()) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, "¿Jugamos a la Guerra de Torres? En PokéVault, entra en Guerra de Torres y escribe este código: $pretty")
        runCatching { context.startActivity(Intent.createChooser(send, "Compartir código")) }
    }
    Text(
        when {
            m.sent -> "Tu ataque ya está enviado. Puede entrar cuando quiera, aunque tengas la app cerrada."
            online -> "Enviando tu ataque..."
            else -> "Ahora no hay conexión. Tu ataque se enviará solo cuando vuelva, y hasta entonces no podrá entrar."
        }, color = Muted, fontSize = 14.sp, textAlign = TextAlign.Center
    )
}

@Composable
private fun MatchMenu(m: TowersMatch, onRename: (String) -> Unit, onDelete: () -> Unit, onClose: () -> Unit) = CandyDialog("Esta partida", onClose) {
    var nick by remember { mutableStateOf(m.nick) }
    var sure by remember { mutableStateOf(false) }
    if (!m.solo) {
        Text("¿Cómo se llama tu rival? Solo lo verás tú.", color = Ink, fontWeight = FontWeight.Bold)
        OutlinedTextField(value = nick, onValueChange = { nick = it.take(16) }, singleLine = true, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth())
        CandyButton("Guardar nombre", Green, Modifier.fillMaxWidth(), enabled = nick.isNotBlank()) { onRename(nick); onClose() }
        Text("Código: ${m.code.take(3)} ${m.code.drop(3)}", color = Muted)
    }
    CandyButton(if (sure) "Sí, borrarla del todo" else "Borrar partida", PokeRed, Modifier.fillMaxWidth()) { if (sure) { onClose(); onDelete() } else sure = true }
    if (sure) Text(if (m.solo) "La partida se perderá." else "Se terminará también para tu rival.", color = Ink, fontWeight = FontWeight.Bold)
}

/** Pide permiso para avisar la primera vez que hay algo que esperar. */
@Composable
private fun AskForNotices(waiting: Boolean) {
    if (Build.VERSION.SDK_INT < 33) return
    val prefs = LocalContext.current.getSharedPreferences("pokevault", android.content.Context.MODE_PRIVATE)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(waiting) {
        if (waiting && !prefs.getBoolean("asked_notices", false)) {
            prefs.edit().putBoolean("asked_notices", true).apply()
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
