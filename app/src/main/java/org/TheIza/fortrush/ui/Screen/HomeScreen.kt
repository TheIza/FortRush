package org.TheIza.fortrush.ui.Screen

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import org.TheIza.fortrush.ui.components.gamePainterResource as painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.TheIza.fortrush.R
import org.TheIza.fortrush.ui.components.CoinCounter
import org.TheIza.fortrush.ui.components.FortRushAttackButton
import org.TheIza.fortrush.ui.components.FortRushScreenBackground
import org.TheIza.fortrush.ui.components.PlayerRibbon
import org.TheIza.fortrush.ui.theme.FortRushTheme

@Composable
fun HomeScreen(
    userName: String,
    coins: Int = 0,
    onAttackClick: (() -> Unit)? = null,
    onTrainingClick: (() -> Unit)? = null,
    onFriendsClick: () -> Unit = {},
    onlineEnabled: Boolean = true,
    onOnlineChanged: (Boolean) -> Unit = {},
    onDailyGiftClick: (() -> Unit)? = null
) {
    Box(Modifier.fillMaxSize()) {
        FortRushScreenBackground(R.drawable.fr_fondo_inicio)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(start = 18.dp, top = 8.dp, end = 18.dp, bottom = 94.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CoinCounter(coins = coins)
                Spacer(Modifier.weight(1f))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Online", color = Color(0xFFFFE5A0), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Switch(
                        checked = onlineEnabled,
                        onCheckedChange = onOnlineChanged,
                        modifier = Modifier.semantics {
                            contentDescription = "Online"
                            stateDescription = if (onlineEnabled) "Activado, por Internet" else "Desactivado, red local"
                        },
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = Color(0xFFFFCE60),
                            checkedThumbColor = Color(0xFF243441),
                            uncheckedTrackColor = Color(0xFF243441),
                            uncheckedThumbColor = Color(0xFFE9F0DD)
                        )
                    )
                }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.size(50.dp).clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF243441))
                        .border(1.dp, Color(0xFFFFCE60), RoundedCornerShape(14.dp))
                        .clickable(role = Role.Button, onClick = onFriendsClick),
                    contentAlignment = Alignment.Center
                ) {
                    Image(painterResource(R.drawable.nav_amigos), "Amigos", Modifier.size(27.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
            PlayerRibbon(userName = userName, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            Image(
                painter = painterResource(R.drawable.escena_inicio),
                contentDescription = "Castillo de FortRush, rodeado de bosque y un camino de entrada",
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 4.dp),
                contentScale = ContentScale.Fit
            )
            Text(
                text = "PREPARA TU REINO",
                color = Color(0xFFFFE5A0),
                fontWeight = FontWeight.Black,
                fontSize = 14.sp,
                letterSpacing = 2.sp
            )
            Text(
                text = if (onlineEnabled) "Online · Por Internet" else "Local · En la misma red Wi-Fi",
                color = Color(0xFFE9F0DD),
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
            )
            FortRushAttackButton(
                onClick = onAttackClick,
                modifier = Modifier.widthIn(max = 284.dp).fillMaxWidth().height(64.dp)
            )
            if (onTrainingClick != null) {
                Spacer(Modifier.height(6.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(Color(0xE8233540))
                        .border(1.dp, Color(0xFF89A5A9), RoundedCornerShape(15.dp))
                        .semantics {
                            contentDescription = "Modo solitario"
                        }
                        .clickable(role = Role.Button, onClick = onTrainingClick),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Modo solitario",
                        color = Color(0xFFFFE4A0),
                        fontWeight = FontWeight.Black,
                        fontSize = 13.sp,
                        letterSpacing = 1.sp,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center
                    )
                }
            }
            if (onDailyGiftClick != null) {
                TextButton(onClick = onDailyGiftClick) {
                    Text("Regalo diario", color = Color(0xFFFFE5A0), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun HomeScreenPreview() {
    FortRushTheme {
        HomeScreen(userName = "GUERRERO_1234567", coins = 7500, onAttackClick = {})
    }
}
