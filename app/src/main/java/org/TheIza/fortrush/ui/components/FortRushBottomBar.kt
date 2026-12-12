package org.TheIza.fortrush.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import org.TheIza.fortrush.ui.components.gamePainterResource as painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.TheIza.fortrush.R
import org.TheIza.fortrush.ui.MainDestination
import org.TheIza.fortrush.ui.Screen.ChestArtwork

@Composable
fun FortRushBottomBar(
    selected: MainDestination,
    onSelected: (MainDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val frame = RoundedCornerShape(22.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 14.dp, end = 14.dp, bottom = 8.dp)
            .clip(frame)
            .background(Brush.verticalGradient(listOf(Color(0xFF202F46), Color(0xFF121D2E))))
            .border(1.dp, Color(0xFF54617A), frame)
            .padding(6.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NavItem("Cofre", null, selected == MainDestination.CHEST, Modifier.weight(1f)) {
            onSelected(MainDestination.CHEST)
        }
        NavItem("Cartas", R.drawable.nav_cartas, selected == MainDestination.CARDS, Modifier.weight(1f)) {
            onSelected(MainDestination.CARDS)
        }
        NavItem("Inicio", R.drawable.nav_inicio, selected == MainDestination.HOME, Modifier.weight(1f)) {
            onSelected(MainDestination.HOME)
        }
        NavItem("Perfil", R.drawable.avatar_rey, selected == MainDestination.PROFILE, Modifier.weight(1f)) {
            onSelected(MainDestination.PROFILE)
        }
    }
}

@Composable
private fun NavItem(
    label: String,
    iconRes: Int?,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val outline = RoundedCornerShape(15.dp)
    val fill by animateColorAsState(if (selected) Color(0xFF344C68) else Color.Transparent, label = "tabFill")
    val stroke by animateColorAsState(if (selected) Color(0xFFE0B766) else Color.Transparent, label = "tabStroke")
    Column(
        modifier = modifier
            .heightIn(min = 60.dp)
            .clip(outline)
            .background(fill)
            .border(1.dp, stroke, outline)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(horizontal = 4.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (iconRes == null) ChestArtwork(0f, Modifier.size(32.dp))
        else Image(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(32.dp)
        )
        Text(
            text = label,
            modifier = Modifier.clearAndSetSemantics {},
            color = if (selected) Color(0xFFFFDF95) else Color(0xFFD4DDE8),
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
