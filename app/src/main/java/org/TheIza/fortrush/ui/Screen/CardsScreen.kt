package org.TheIza.fortrush.ui.Screen

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import org.TheIza.fortrush.ui.components.gamePainterResource as painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import org.TheIza.fortrush.R
import org.TheIza.fortrush.data.matchmaking.defaultMatchDeck
import org.TheIza.fortrush.data.matchmaking.isValidMatchDeck
import org.TheIza.fortrush.data.nickname.CardProgress
import org.TheIza.fortrush.data.nickname.defaultUpgradeCosts
import org.TheIza.fortrush.ui.components.CoinCounter
import org.TheIza.fortrush.ui.components.FortRushCardTile
import org.TheIza.fortrush.ui.components.FortRushPageTitle
import org.TheIza.fortrush.ui.components.FortRushScreenBackground
import org.TheIza.fortrush.ui.model.CardCatalogItem
import org.TheIza.fortrush.ui.model.catalogStats
import org.TheIza.fortrush.ui.model.catalogBonuses
import org.TheIza.fortrush.ui.model.fortRushCardCatalog
import org.TheIza.fortrush.ui.model.loadCatalogBalance
import org.TheIza.fortrush.ui.theme.FortRushTheme
import org.json.JSONObject

@Composable
fun CardsScreen(
    coins: Int = 0,
    deck: List<String> = defaultMatchDeck,
    onSaveDeck: (List<String>) -> Unit = {},
    progress: Map<String, CardProgress> = emptyMap(),
    upgradeCosts: List<Int> = defaultUpgradeCosts,
    upgradeBusy: Boolean = false,
    upgradeError: String? = null,
    onUpgrade: ((String, Int) -> Unit)? = null
) {
    var draft by remember(deck) { mutableStateOf(deck) }
    var selectedCardId by rememberSaveable { mutableStateOf<String?>(null) }
    Box(Modifier.fillMaxSize()) {
        FortRushScreenBackground(R.drawable.fr_fondo_cartas)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(start = 16.dp, top = 10.dp, end = 16.dp, bottom = 88.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                FortRushPageTitle("Cartas", "Unidades y defensas")
                CoinCounter(coins = coins)
            }
            DeckEditor(draft, deck, onOpenCard = { selectedCardId = it })
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                state = rememberLazyGridState(),
                modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 12.dp).testTag("cardCatalogGrid"),
                contentPadding = PaddingValues(start = 2.dp, top = 2.dp, end = 2.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(fortRushCardCatalog, key = { it.id }) { card ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FortRushCardTile(
                            card = card,
                            modifier = Modifier.clickable(role = Role.Button, onClickLabel = "Ver ficha") {
                                selectedCardId = card.id
                            }
                        )
                        val current = progress[card.id] ?: CardProgress()
                        CardCopyProgress(current, upgradeCosts.getOrNull(current.level - 1))
                    }
                }
            }
        }
    }
    fortRushCardCatalog.firstOrNull { it.id == selectedCardId }?.let { card ->
        val equipped = card.id in draft
        val current = progress[card.id] ?: CardProgress()
        val copies = upgradeCosts.getOrNull(current.level - 1)
        CardDetailsDialog(
            card,
            equipped = equipped,
            deckFull = draft.size == 4,
            progress = current,
            upgradeCopies = copies,
            upgradeBusy = upgradeBusy,
            upgradeError = upgradeError,
            onUpgrade = onUpgrade?.let { upgrade -> copies?.let { cost -> { upgrade(card.id, cost) } } },
            onDeckAction = {
                val updated = if (equipped) draft - card.id else draft + card.id
                draft = updated
                if (updated != deck && isValidMatchDeck(updated)) onSaveDeck(updated)
                selectedCardId = null
            },
            onDismiss = { selectedCardId = null }
        )
    }
}

@Composable
private fun CardCopyProgress(progress: CardProgress, upgradeCopies: Int?) {
    val fraction = if (upgradeCopies == null) 1f else (progress.copies.toFloat() / upgradeCopies).coerceIn(0f, 1f)
    val track = RoundedCornerShape(6.dp)
    Column(
        Modifier.fillMaxWidth().background(Color(0xEE20322C), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            Modifier.fillMaxWidth().height(6.dp).clip(track).background(Color(0xFF43564D))
                .progressSemantics(fraction)
        ) {
            Box(Modifier.fillMaxWidth(fraction).height(6.dp).clip(track).background(Color(0xFFFFCE60)))
        }
        Text(
            if (upgradeCopies == null) "Nivel máximo · ${progress.copies} copias"
            else "Nivel ${progress.level} · ${progress.copies}/$upgradeCopies",
            color = Color(0xFFFFE5A0), fontSize = 11.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun DeckEditor(
    draft: List<String>,
    saved: List<String>,
    onOpenCard: (String) -> Unit
) {
    val valid = isValidMatchDeck(draft)
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp)
            .background(Color(0xE51A2C22), RoundedCornerShape(14.dp))
            .border(1.dp, Color(0xFF8F8B5C), RoundedCornerShape(14.dp))
            .padding(start = 9.dp, end = 9.dp, bottom = 8.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Mi mazo · ${draft.size}/4", color = Color(0xFFFFE5A0),
                fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(
                if (draft == saved) "Guardado" else "En edición",
                color = if (draft == saved) Color(0xFFC9DCB1) else Color(0xFFFFD978),
                fontSize = 12.sp,
                modifier = Modifier.padding(vertical = 12.dp)
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(4) { index ->
                val card = draft.getOrNull(index)?.let { id -> fortRushCardCatalog.firstOrNull { it.id == id } }
                val shape = RoundedCornerShape(8.dp)
                val cell = Modifier.weight(1f).height(48.dp).clip(shape)
                    .background(Color(0xFF263D3E)).border(1.dp, Color(0xFF807857), shape)
                Box(
                    if (card == null) cell else cell.clickable(role = Role.Button) { onOpenCard(card.id) },
                    contentAlignment = Alignment.Center
                ) {
                    if (card != null) {
                        Image(painterResource(card.imageResource), "En mazo: ${card.name}",
                            Modifier.fillMaxSize().padding(3.dp), contentScale = ContentScale.Fit)
                    } else {
                        Text("—", color = Color(0xFFB7BAA3))
                    }
                }
            }
        }
        if (!valid) {
            Text("Completa cuatro cartas con una tropa y una torre como mínimo. Mientras tanto se usa tu último mazo guardado.",
                color = Color(0xFFE9E2C8), fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
        }
    }
}

@Composable
private fun CardDetailsDialog(
    card: CardCatalogItem,
    equipped: Boolean,
    deckFull: Boolean,
    progress: CardProgress,
    upgradeCopies: Int?,
    upgradeBusy: Boolean,
    upgradeError: String?,
    onUpgrade: (() -> Unit)?,
    onDeckAction: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current.applicationContext
    val details by produceState<Result<JSONObject>?>(null, card.id, context) {
        value = try {
            Result.success(loadCatalogBalance(context))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    val gold = Color(0xFFFFD478)
    val secondary = Color(0xFFD8DFE4)
    val frame = RoundedCornerShape(22.dp)
    val cards = details?.getOrNull()
    val rows = cards?.let { catalogStats(card, it) }
    val bonuses = cards?.let { catalogBonuses(card, it, progress.level) }.orEmpty()
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.padding(horizontal = 15.dp, vertical = 14.dp).widthIn(max = 430.dp).fillMaxWidth()
                .heightIn(max = 650.dp).clip(frame)
                .background(Brush.verticalGradient(listOf(Color(0xFF304657), Color(0xFF17222C))))
                .border(1.5.dp, Color(0xFFC9A35E), frame),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().background(Color(0xFF243745), RoundedCornerShape(14.dp)).padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val artwork = RoundedCornerShape(10.dp)
                    Image(
                        painterResource(card.imageResource), null,
                        Modifier.size(72.dp).clip(artwork)
                            .background(Brush.verticalGradient(listOf(Color(0xFF4A6373), Color(0xFF233645))))
                            .border(1.dp, Color(0xFF9B8255), artwork).padding(5.dp),
                        contentScale = ContentScale.Fit
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(card.category, color = gold, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 1.sp)
                        Text(card.name, color = Color(0xFFFFF1D2), fontSize = 21.sp,
                            lineHeight = 24.sp, fontWeight = FontWeight.Black)
                        Text(card.summary, color = secondary, fontSize = 12.sp)
                    }
                }
                if (rows == null) {
                    Text(if (details == null) "Cargando estadísticas…" else "No se pudieron leer las estadísticas.",
                        color = secondary)
                } else {
                    Column(
                        Modifier.fillMaxWidth().background(Color(0xB0152029), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        for ((label, value) in rows) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(label, color = secondary, fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp, modifier = Modifier.weight(0.27f))
                                Row(Modifier.weight(0.73f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text(value, color = Color.White, fontSize = 13.sp,
                                        modifier = Modifier.weight(1f, fill = false))
                                    bonuses[label]?.let {
                                        Text("+$it", Modifier.clip(RoundedCornerShape(5.dp))
                                            .background(Color(0xFF403727)).padding(horizontal = 4.dp),
                                            color = gold, fontSize = 13.sp, fontWeight = FontWeight.Black)
                                    }
                                }
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Fuerte contra", color = gold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text(card.strength, color = secondary, fontSize = 13.sp, lineHeight = 17.sp)
                }
                CardCopyProgress(progress, upgradeCopies)
                if (upgradeError != null) Text(upgradeError, color = gold, fontSize = 12.sp)
                if (upgradeCopies != null && progress.copies >= upgradeCopies) {
                    if (onUpgrade == null) {
                        Text("Conéctate para mejorar esta carta.", color = gold, fontSize = 12.sp)
                    } else {
                        Button(
                            onClick = onUpgrade, enabled = !upgradeBusy,
                            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = gold, contentColor = Color(0xFF362619))
                        ) {
                            Text(if (upgradeBusy) "Mejorando…" else "Mejorar · $upgradeCopies copias",
                                fontWeight = FontWeight.Black)
                        }
                    }
                }
                if (deckFull && !equipped) Text("Quita otra carta para añadir esta.", color = secondary, fontSize = 12.sp)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF5C6262)))
            Row(
                Modifier.fillMaxWidth().background(Color(0xFF18252F)).padding(horizontal = 8.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Cerrar", color = secondary, fontWeight = FontWeight.Bold)
                }
                if (equipped || !deckFull) {
                    TextButton(onClick = onDeckAction) {
                        Text(if (equipped) "Quitar del mazo" else "Añadir al mazo", color = gold, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800, fontScale = 1.3f)
@Composable
private fun CardsScreenPreview() {
    FortRushTheme { CardsScreen(coins = 7500) }
}
