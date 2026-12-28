package com.pokevault.scanner

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pokevault.scanner.ui.*

class MainActivity : ComponentActivity() {
    /** Sube cada vez que se abre la app desde el aviso de Guerra de Torres. */
    private var openTowers by mutableIntStateOf(0)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(TowersWorker.OPEN_TOWERS, false)) openTowers++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null && intent.getBooleanExtra(TowersWorker.OPEN_TOWERS, false)) openTowers++
        setContent {
            MaterialTheme(
                typography = AppTypography,
                colorScheme = lightColorScheme(
                    primary = Purple,
                    onPrimary = Color.White,
                    background = Sky,
                    onBackground = Ink,
                    surface = CardWhite,
                    onSurface = Ink,
                    secondaryContainer = Yellow,
                    onSecondaryContainer = Ink,
                )
            ) {
                ProvideTextStyle(BaseText) { PokeVaultApp(openTowers = openTowers) }
            }
        }
    }
}

private enum class Tab(val icon: String, val label: String) {
    HOME("nav_home", "Inicio"), SCAN("nav_scan", "Escáner"), VAULT("nav_vault", "Mi baúl"), SETS("nav_sets", "Colecciones"), PET("nav_pet", "Mascota")
}

@Composable
fun PokeVaultApp(vm: AppViewModel = viewModel(), openTowers: Int = 0) {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var duel by rememberSaveable { mutableStateOf(false) }
    var towers by rememberSaveable { mutableStateOf(false) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var stickers by rememberSaveable { mutableStateOf(false) }
    var chest by rememberSaveable { mutableStateOf(false) }
    val rewards by vm.rewards.collectAsState()
    val celebrating by vm.celebrate.collectAsState()
    val context = LocalContext.current
    val toast by vm.toast.collectAsState()
    LaunchedEffect(toast) {
        toast?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            vm.clearToast()
        }
    }
    // Se ha tocado el aviso de «¡Te toca!». No interrumpe un combate en directo.
    LaunchedEffect(openTowers) { if (openTowers > 0 && !duel) towers = true }
    val playing = duel || towers
    BackHandler(enabled = tab != Tab.HOME && !playing && !settings && !stickers) { tab = Tab.HOME }
    // Pantallas a las que se entra desde la portada.
    val inner = settings || stickers

    Box(Modifier.fillMaxSize().touchSparks()) {
        Scaffold(
            containerColor = Color.Transparent,
            bottomBar = {
                // En combate no hay pestañas, para no salirse sin querer.
                if (!playing) GameTabs(tab, rewards.chests) { tab = it; settings = false; stickers = false }
            }
        ) { padding ->
            WorldBackground(rewards.world, Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().padding(padding)) {
                    when {
                        duel -> DuelScreen(vm, onExit = { duel = false })
                        towers -> TowersScreen(vm, onExit = { towers = false })
                        settings -> SettingsScreen(vm, onBack = { settings = false })
                        stickers -> StickersScreen(vm, onChest = { chest = true }, onBack = { stickers = false })
                        else -> when (tab) {
                            Tab.HOME -> HomeScreen(
                                vm, HomeActions(
                                    scan = { tab = Tab.SCAN }, vault = { tab = Tab.VAULT }, duel = { duel = true }, towers = { towers = true }, stickers = { stickers = true },
                                    settings = { settings = true }, chest = { chest = true }, gift = { vm.claimGift(); chest = true },
                                )
                            )
                            // La cámara solo está encendida en la pestaña del escáner.
                            Tab.SCAN -> ScannerScreen(vm)
                            Tab.VAULT -> AlbumScreen(vm, onDuel = { duel = true }, onChest = { chest = true })
                            Tab.SETS -> CollectionsScreen(vm)
                            Tab.PET -> PetScreen()
                        }
                    }
                    // Visitas sorpresa: nunca en la cámara, la mascota, el combate ni con un baúl a medio abrir.
                    val free = !playing && !chest && celebrating == null && tab != Tab.SCAN && tab != Tab.PET
                    PeekabooBuddy(enabled = free && (inner || tab != Tab.HOME))
                    GiftBalloon(enabled = free, onPop = vm::popBalloon)
                }
            }
        }
        CelebrationOverlay(vm, onChest = { chest = true })
        if (chest) ChestOverlay(vm, onClose = { chest = false })
        StarGainPopup(vm)
    }
}

/** Pestañas con dibujos: la elegida sube y crece. */
@Composable
private fun GameTabs(current: Tab, chests: Int, onSelect: (Tab) -> Unit) = TabBar(
    Tab.entries.map { Triple(it.icon, it.label, if (it == Tab.VAULT && chests > 0) chests else 0) }, current.ordinal
) { onSelect(Tab.entries[it]) }

@Composable
internal fun TabBar(tabs: List<Triple<String, String, Int>>, current: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFFC79BFF), Color(0xFF8A4DF0), Color(0xFF6A2FD0))))
            .navigationBarsPadding().height(74.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        tabs.forEachIndexed { i, (icon, label, count) ->
            val on by animateFloatAsState(if (i == current) 1f else 0f, spring(dampingRatio = .5f, stiffness = 420f), label = label)
            Column(
                Modifier.weight(1f).fillMaxHeight().semantics { selected = i == current; role = Role.Tab }
                    .clickable(remember { MutableInteractionSource() }, null) { Sfx.play("pop", .6f); onSelect(i) }.padding(bottom = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom
            ) {
                Box {
                    Art(icon, Modifier.size(42.dp).graphicsLayer {
                        val s = 1f + on * .3f
                        scaleX = s; scaleY = s
                        translationY = -on * 9.dp.toPx()
                    })
                    if (count > 0) CountBadge("$count", Modifier.align(Alignment.TopEnd).offset(x = 10.dp, y = (-6).dp))
                }
                Text(
                    label, color = if (i == current) Yellow else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1
                )
            }
        }
    }
}
