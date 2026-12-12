package org.TheIza.fortrush.ui.Screen

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import org.TheIza.fortrush.ui.components.gamePainterResource as painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.TheIza.fortrush.R
import org.TheIza.fortrush.data.nickname.DailyGift
import org.TheIza.fortrush.ui.components.CoinCounter
import org.TheIza.fortrush.ui.components.FortRushDialogPanel
import org.TheIza.fortrush.ui.components.FortRushScreenBackground
import org.TheIza.fortrush.ui.model.fortRushCardCatalog

private val Gold = Color(0xFFFFCF68)
private val ButtonInk = Color(0xFF372514)
private val Sand = Color(0xFFE9E2C8)

@Composable
internal fun ChestArtwork(openAmount: Float, modifier: Modifier = Modifier) {
    ChestArtwork(modifier) { openAmount }
}

@Composable
private fun ChestArtwork(modifier: Modifier, opening: () -> Float) {
    Canvas(modifier) {
        val openAmount = opening()
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val edge = Color(0xFF251912)
        val brass = Color(0xFFB2712D)
        val light = Color(0xFFF9D683)
        val bronze = Color(0xFF704427)
        val lidY = 0.32f - openAmount * 0.23f
        val lidHeight = 0.24f + openAmount * 0.065f - 0.18f * openAmount * (1f - openAmount)
        fun plate(
            x: Float, y: Float, width: Float, height: Float,
            top: Color, bottom: Color = top, radius: Float = 0.035f
        ) {
            drawRoundRect(
                Brush.verticalGradient(listOf(top, bottom), startY = y * h, endY = (y + height) * h),
                Offset(x * w, y * h), Size(width * w, height * h), CornerRadius(radius * w)
            )
        }
        fun rivet(x: Float, y: Float) {
            drawCircle(edge, w * 0.014f, Offset(x * w, y * h))
            drawCircle(light, w * 0.008f, Offset((x - 0.002f) * w, (y - 0.003f) * h))
        }
        drawOval(Color(0x66191411), Offset(0.12f * w, 0.79f * h), Size(0.76f * w, 0.12f * h))
        if (openAmount > 0) {
            drawCircle(
                Brush.radialGradient(listOf(Color(0xABFFC55A), Color.Transparent), Offset(0.5f * w, 0.48f * h), h * 0.46f),
                radius = h * 0.46f, center = Offset(0.5f * w, 0.48f * h), alpha = openAmount
            )
            for (x in listOf(0.22f, 0.78f)) {
                val hingeStart = Offset(x * w, (lidY + lidHeight - 0.04f) * h)
                val hingeEnd = Offset(x * w, 0.55f * h)
                drawLine(edge, hingeStart, hingeEnd, strokeWidth = w * 0.046f)
                drawLine(brass, hingeStart, hingeEnd, strokeWidth = w * 0.024f)
            }
        }
        plate(0.09f, lidY, 0.82f, lidHeight, edge, radius = 0.10f)
        plate(0.105f, lidY + 0.014f, 0.79f, lidHeight - 0.022f, light, bronze, 0.085f)
        plate(0.135f, lidY + 0.039f, 0.73f, lidHeight - 0.073f, Color(0xFFBC7242), Color(0xFF533022), 0.065f)
        for (row in 0..2) {
            val y = (lidY + (lidHeight - 0.017f) * (0.27f + row * 0.22f)) * h
            drawLine(Color(0xFF774528), Offset(0.15f * w, y), Offset(0.85f * w, y), w * 0.005f, StrokeCap.Round)
            drawLine(Color(0xFFA96434), Offset(0.29f * w, y + h * 0.010f),
                Offset(0.71f * w, y + h * 0.010f), w * 0.004f, StrokeCap.Round)
        }
        plate(0.137f, lidY + 0.039f, 0.726f, 0.014f, Color(0xBFFFD086), Color.Transparent, 0.012f)
        for (x in listOf(0.22f, 0.715f)) {
            plate(x, lidY + 0.029f, 0.065f, lidHeight - 0.056f, light, brass, 0.012f)
            rivet(x + 0.032f, lidY + 0.061f)
            rivet(x + 0.032f, lidY + lidHeight - 0.056f)
        }
        plate(0.10f, 0.51f, 0.80f, 0.33f, edge, radius = 0.072f)
        plate(0.117f, 0.525f, 0.766f, 0.296f, light, bronze, 0.058f)
        plate(0.143f, 0.554f, 0.714f, 0.231f, Color(0xFF9B5633), Color(0xFF593020), 0.041f)
        for (row in 0..2) {
            val y = (0.588f + row * 0.065f) * h
            drawLine(Color(0xFF61341F), Offset(0.16f * w, y), Offset(0.84f * w, y), w * 0.008f)
            drawLine(Color(0xFFB6794C), Offset(0.32f * w, y + 0.015f * h),
                Offset((0.69f - row * 0.04f) * w, y + 0.010f * h), w * 0.005f)
        }
        if (openAmount > 0) {
            plate(0.133f, 0.494f, 0.734f, 0.082f, edge.copy(alpha = openAmount), radius = 0.021f)
            drawLine(light.copy(alpha = openAmount), Offset(0.22f * w, 0.552f * h),
                Offset(0.78f * w, 0.552f * h), w * 0.008f)
        }
        for (x in listOf(0.22f, 0.715f)) {
            plate(x - 0.006f, 0.542f, 0.077f, 0.260f, edge, radius = 0.015f)
            plate(x, 0.549f, 0.065f, 0.246f, light, brass, 0.011f)
            plate(x + 0.009f, 0.562f, 0.010f, 0.213f, Color(0xEFFFF0B6), Color(0x44FFD88D), 0.004f)
            rivet(x + 0.032f, 0.598f)
            rivet(x + 0.032f, 0.745f)
        }
        val lockY = lidY + lidHeight - 0.07f
        val lock = Path().apply {
            moveTo(0.50f * w, (lockY - 0.033f) * h)
            lineTo(0.585f * w, lockY * h)
            lineTo(0.568f * w, (lockY + 0.114f) * h)
            lineTo(0.50f * w, (lockY + 0.157f) * h)
            lineTo(0.432f * w, (lockY + 0.114f) * h)
            lineTo(0.415f * w, lockY * h)
            close()
        }
        drawPath(lock, Brush.verticalGradient(listOf(light, brass), lockY * h, (lockY + 0.145f) * h))
        drawPath(lock, edge, style = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.013f))
        drawCircle(edge, w * 0.015f, Offset(w * 0.5f, h * (lockY + 0.041f)))
        plate(0.491f, lockY + 0.043f, 0.018f, 0.04f, edge, radius = 0.005f)
    }
}

@Composable
private fun WoodenChestStage(
    opening: State<Float>,
    loot: List<String>,
    modifier: Modifier = Modifier
) {
    val revealRewards by remember(opening) { derivedStateOf { opening.value >= .55f } }
    Box(modifier.aspectRatio(1.40f)) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val outer = CornerRadius(14.dp.toPx())
            val brass = Brush.verticalGradient(listOf(Color(0xFFFFDA85), Color(0xFF977039), Color(0xFFDCAC55)))
            drawRoundRect(Color(0x50161A11), Offset(0f, 4.dp.toPx()), size, outer)
            drawRoundRect(brass, Offset.Zero, size, outer)
            val lip = 4.dp.toPx()
            drawRoundRect(
                Brush.radialGradient(listOf(Color(0xFF28374C), Color(0xFF101A27)),
                    center = Offset(w * .50f, h * .48f), radius = w * .67f),
                Offset(lip, lip), Size(w - 2 * lip, h - 2 * lip), CornerRadius(11.dp.toPx())
            )
            val inner = 8.dp.toPx()
            drawRoundRect(Color(0xFFB88C50), Offset(inner, inner),
                Size(w - 2 * inner, h - 2 * inner), CornerRadius(8.dp.toPx()),
                style = Stroke(1.dp.toPx()))

            val beam = Path().apply {
                moveTo(w * .43f, inner)
                lineTo(w * .57f, inner)
                lineTo(w * .80f, h * .77f)
                lineTo(w * .20f, h * .77f)
                close()
            }
            drawPath(beam, Brush.verticalGradient(listOf(Color(0xA6FFE1A0), Color(0x30F6BC62), Color.Transparent),
                startY = inner, endY = h * .81f))
            val stageCenter = Offset(w * .50f, h * .72f)
            drawOval(
                Brush.radialGradient(listOf(Color(0x9FEFC06C), Color.Transparent), stageCenter, w * .34f),
                Offset(w * .14f, h * .64f), Size(w * .72f, h * .23f)
            )
            drawOval(Color(0x60090605), Offset(w * .14f, h * .71f), Size(w * .72f, h * .14f))
            drawOval(Brush.verticalGradient(listOf(Color(0xFFC08542), Color(0xFF422B26)), h * .69f, h * .82f),
                Offset(w * .18f, h * .68f), Size(w * .64f, h * .145f))
            drawOval(Brush.radialGradient(listOf(Color(0xFFFFE1A1), Color(0xFFE0A057), Color(0xFF7F4B2D)),
                stageCenter, w * .37f), Offset(w * .195f, h * .675f), Size(w * .61f, h * .093f))
            drawOval(Color(0xFFF9CC78), Offset(w * .21f, h * .684f), Size(w * .58f, h * .073f),
                style = Stroke(1.4.dp.toPx()))

            val ornament = 32.dp.toPx()
            for (right in listOf(false, true)) for (bottom in listOf(false, true)) {
                val cornerX = if (right) w else 0f
                val cornerY = if (bottom) h else 0f
                withTransform({
                    translate(cornerX, cornerY)
                    scale(if (right) -1f else 1f, if (bottom) -1f else 1f, pivot = Offset.Zero)
                }) {
                    val curl = Path().apply {
                        moveTo(ornament, ornament * .25f)
                        cubicTo(ornament * .69f, 0f, ornament * .44f, ornament * .50f, ornament * .67f, ornament * .54f)
                        cubicTo(ornament * .82f, ornament * .57f, ornament * .85f, ornament * .32f, ornament * .68f, ornament * .38f)
                        moveTo(ornament * .25f, ornament)
                        cubicTo(0f, ornament * .69f, ornament * .50f, ornament * .44f, ornament * .54f, ornament * .67f)
                        cubicTo(ornament * .57f, ornament * .82f, ornament * .32f, ornament * .85f, ornament * .38f, ornament * .68f)
                    }
                    val gold = Color(0xFFDFA954)
                    drawPath(curl, gold, style = Stroke(1.45.dp.toPx(), cap = StrokeCap.Round))
                    drawCircle(Color(0xFF8F5C2C), 3.dp.toPx(), Offset(7.dp.toPx(), 7.dp.toPx()))
                    drawCircle(Color(0xFFFFD98A), 1.5.dp.toPx(), Offset(6.6.dp.toPx(), 6.4.dp.toPx()))
                }
            }

            val motes = listOf(.23f to .49f, .31f to .32f, .37f to .57f, .57f to .29f, .70f to .38f, .75f to .55f)
            motes.forEachIndexed { index, (x, y) ->
                val center = Offset(w * x, h * y)
                val radius = (if (index == 0 || index == 4) 5.dp else 1.5.dp).toPx()
                val glint = Path().apply {
                    moveTo(center.x, center.y - radius)
                    quadraticTo(center.x + radius * .15f, center.y, center.x + radius * .76f, center.y)
                    quadraticTo(center.x, center.y + radius * .14f, center.x, center.y + radius)
                    quadraticTo(center.x - radius * .14f, center.y, center.x - radius * .76f, center.y)
                    quadraticTo(center.x, center.y - radius * .14f, center.x, center.y - radius)
                }
                drawCircle(Brush.radialGradient(listOf(Color(0x60FFF5CF), Color.Transparent), center, radius * 2.7f),
                    radius * 2.7f, center)
                drawPath(glint, Color(0xFFFFEAB5))
            }
        }

        ChestArtwork(Modifier.align(Alignment.Center).fillMaxWidth(.59f).fillMaxHeight(.70f)) {
            FastOutSlowInEasing.transform((opening.value / .82f).coerceIn(0f, 1f))
        }
        if (loot.isNotEmpty() && revealRewards) {
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 15.dp, vertical = 13.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                loot.forEachIndexed { index, id ->
                    fortRushCardCatalog.firstOrNull { it.id == id }?.let { card ->
                        val tile = RoundedCornerShape(8.dp)
                        Column(
                            Modifier.weight(1f).graphicsLayer {
                                val fraction = ((opening.value - .55f - index * .045f) / .25f).coerceIn(0f, 1f)
                                val reveal = FastOutSlowInEasing.transform(fraction)
                                alpha = reveal
                                translationY = 16.dp.toPx() * (1f - reveal)
                            }.clip(tile)
                                .background(Brush.verticalGradient(listOf(Color(0xFF365362), Color(0xFF172938))))
                                .border(1.dp, Color(0xFFC7A76A), tile).padding(3.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Image(painterResource(card.imageResource), card.name,
                                Modifier.fillMaxWidth().height(35.dp), contentScale = ContentScale.Fit)
                            Text("+1", color = Gold, fontWeight = FontWeight.Black, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ChestScreen(
    coins: Int,
    price: Int?,
    busy: Boolean,
    loot: List<String>,
    error: String?,
    openingId: Long = 0L,
    onOpen: () -> Unit
) {
    val opening = remember { Animatable(0f) }
    LaunchedEffect(openingId, loot) {
        opening.snapTo(0f)
        if (loot.isNotEmpty()) opening.animateTo(1f, tween(850, easing = LinearEasing))
    }
    Box(Modifier.fillMaxSize()) {
        FortRushScreenBackground(R.drawable.fr_fondo_inicio)
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 90.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                CoinCounter(coins)
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.widthIn(max = 410.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    WoodenChestStage(opening.asState(), loot, Modifier.fillMaxWidth())
                    val hint = error ?: when {
                        price == null -> "Carga tu perfil una vez para preparar cofres sin conexión."
                        coins < price -> "Te faltan ${price - coins} monedas."
                        else -> null
                    }
                    if (hint != null) Text(hint, color = Sand, textAlign = TextAlign.Center, fontSize = 13.sp)
                    Button(
                        onClick = onOpen, enabled = !busy && (price == null || coins >= price),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = ButtonInk),
                        modifier = Modifier.widthIn(max = 260.dp).fillMaxWidth().height(52.dp)
                    ) {
                        if (busy) Text("Abriendo…", fontWeight = FontWeight.Black)
                        else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(if (price == null) "Reintentar" else "Abrir · $price",
                                fontWeight = FontWeight.Black, fontSize = 17.sp)
                            if (price != null) Image(painterResource(R.drawable.moneda), "monedas", Modifier.size(23.dp))
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(painterResource(R.drawable.nav_cartas), null, Modifier.size(22.dp))
                        Text("×5 cartas", color = Sand, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}


@Composable
internal fun DailyGiftDialog(gift: DailyGift, busy: Boolean, error: String?, onClaim: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = { if (!busy) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        FortRushDialogPanel(Modifier.fillMaxWidth(0.94f), spacing = 7.dp) {
            Text("Regalo diario", color = Gold, fontWeight = FontWeight.Black, fontSize = 23.sp)
            Text("Día ${gift.day} de ${gift.rewards.size}", color = Sand, fontSize = 14.sp)
            gift.rewards.chunked(4).forEachIndexed { row, values ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    values.forEachIndexed { index, amount ->
                        val day = row * 4 + index + 1
                        val current = day == gift.day
                        val shape = RoundedCornerShape(9.dp)
                        Column(
                            Modifier.weight(1f).background(Color(if (current) 0xFF72501E else 0xDD202C38), shape)
                                .border(1.dp, if (current) Gold else Color(0xFF667680), shape).padding(vertical = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("Día $day", color = Sand, fontSize = 11.sp)
                            Image(painterResource(R.drawable.moneda), null, Modifier.size(17.dp))
                            Text(amount.toString(), color = Gold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }
            }
            if (error != null) Text(error, color = Sand, fontSize = 13.sp)
            Button(
                onClick = onClaim, enabled = gift.available && !busy,
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = ButtonInk)
            ) { Text(if (busy) "Reclamando…" else "Reclamar ${gift.rewards[gift.day - 1]} monedas", fontWeight = FontWeight.Black) }
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Más tarde", color = Sand) }
        }
    }
}
