package org.TheIza.fortrush.ui.Screen

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.TheIza.fortrush.R
import org.TheIza.fortrush.ui.components.FortRushScreenBackground
import org.TheIza.fortrush.ui.theme.FortRushTheme

@Composable
fun WelcomeScreen(onGoogleSignInClick: () -> Unit, loginStatus: String = "") {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        FortRushScreenBackground(R.drawable.fr_fondo_inicio)
        Column(
            modifier = Modifier.safeDrawingPadding().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(painterResource(R.drawable.fort_rush_crest), null, Modifier.size(258.dp))
            Text(
                text = stringResource(R.string.app_name),
                color = Color(0xFFFFDD93),
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Black,
                fontSize = 44.sp,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onGoogleSignInClick,
                modifier = Modifier.padding(top = 20.dp).widthIn(max = 290.dp).fillMaxWidth().heightIn(min = 54.dp),
                shape = RoundedCornerShape(15.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF7F1E3), contentColor = Color(0xFF202B3A))
            ) {
                Text(stringResource(R.string.sign_in_google), fontSize = 15.sp, textAlign = TextAlign.Center)
            }
            if (loginStatus.isNotBlank()) {
                Text(
                    loginStatus, color = Color(0xFFF3E7CC), fontSize = 14.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 290.dp).padding(top = 6.dp)
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun WelcomeScreenPreview() {
    FortRushTheme { WelcomeScreen(onGoogleSignInClick = {}) }
}
