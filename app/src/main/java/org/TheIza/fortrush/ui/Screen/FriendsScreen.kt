package org.TheIza.fortrush.ui.Screen

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.TheIza.fortrush.R
import org.TheIza.fortrush.data.nickname.Friend
import org.TheIza.fortrush.data.nickname.FriendDirectory
import org.TheIza.fortrush.data.nickname.NicknameRepository
import org.TheIza.fortrush.ui.components.FortRushScreenBackground
import org.json.JSONObject

private val Gold = Color(0xFFFFCE60)
private val Panel = Color(0xFF202F38)
private val Cream = Color(0xFFFFE7A7)
private val Pale = Color(0xFFE9E2C8)

@Composable
internal fun FriendsScreen(
    userId: String,
    repository: NicknameRepository,
    onBack: () -> Unit,
    onPlay: (Friend, Boolean) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val prefs = remember(context) { context.getSharedPreferences("fort_rush_friends", Context.MODE_PRIVATE) }
    var directory by remember(userId) {
        mutableStateOf(prefs.getString(userId, null)?.let {
            runCatching { FriendDirectory.fromJson(JSONObject(it)) }.getOrNull()
        })
    }
    var refresh by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    var playFriend by remember { mutableStateOf<Friend?>(null) }
    var responseError by remember { mutableStateOf<String?>(null) }
    var responding by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var addError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val panelShape = RoundedCornerShape(16.dp)

    fun saveDirectory(next: FriendDirectory) {
        directory = next
        prefs.edit().putString(userId, next.toJson()).apply()
    }

    LaunchedEffect(userId, refresh) {
        loading = true
        loadError = false
        try {
            saveDirectory(repository.loadFriends())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            loadError = true
        } finally {
            loading = false
        }
    }

    LaunchedEffect(userId) {
        while (true) {
            kotlinx.coroutines.delay(5_000)
            try { saveDirectory(repository.loadFriends()); loadError = false }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { /* Keep the last confirmed directory. */ }
        }
    }
    fun respond(friend: Friend, accept: Boolean) {
        responding = true
        responseError = null
        scope.launch {
            try { repository.respondFriend(friend.id, accept); refresh++ }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { responseError = error.message ?: "No se pudo responder." }
            finally { responding = false }
        }
    }
    Box(Modifier.fillMaxSize()) {
        FortRushScreenBackground(R.drawable.fr_fondo_inicio)
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Amigos", Modifier.weight(1f), color = Cream, fontSize = 25.sp, fontWeight = FontWeight.Black)
                    TextButton(onClick = onBack) { Text("Volver", color = Cream) }
                }
            }
            item {
                Column(
                    Modifier.fillMaxWidth().background(Panel, panelShape)
                        .border(1.dp, Gold, panelShape).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Tu código", color = Pale)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            directory?.code ?: if (loading) "Cargando…" else "No disponible",
                            Modifier.weight(1f), color = Gold, fontWeight = FontWeight.Bold,
                            fontSize = 19.sp, letterSpacing = 1.sp
                        )
                        directory?.code?.let { ownCode ->
                            TextButton(onClick = {
                                clipboard.setText(AnnotatedString(ownCode))
                                copied = true
                            }) { Text(if (copied) "Copiado" else "Copiar", color = Cream) }
                        }
                    }
                    Button(
                        onClick = { code = ""; addError = null; showAdd = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Panel)
                    ) { Text("Añadir amigo", fontWeight = FontWeight.Bold) }
                }
            }
            if (loadError) item {
                Column {
                    Text(
                        if (directory == null) "Conéctate a Internet para cargar tu lista de amigos."
                        else "Lista guardada. Puedes elegir un duelo local en la misma red.",
                        color = Cream
                    )
                    TextButton(onClick = { refresh++ }) { Text("Actualizar", color = Gold) }
                }
            }
            responseError?.let { item { Text(it, color = Color(0xFFFFA99B)) } }
            if (directory?.requests.orEmpty().isNotEmpty()) item { Text("Solicitudes de amistad", color = Gold, fontWeight = FontWeight.Bold) }
            items(directory?.requests.orEmpty(), key = { "request-" + it.id }) { friend ->
                Column(Modifier.fillMaxWidth().background(Panel, panelShape).padding(14.dp)) {
                    Text(friend.nickname, color = Cream, fontWeight = FontWeight.Bold)
                    Row {
                        TextButton(enabled = !responding, onClick = { respond(friend, true) }) { Text("Aceptar", color = Gold) }
                        TextButton(enabled = !responding, onClick = { respond(friend, false) }) { Text("Denegar", color = Cream) }
                    }
                }
            }
            items(directory?.sent.orEmpty(), key = { "sent-" + it.id }) { friend ->
                Text("Solicitud enviada a " + friend.nickname, color = Pale)
            }
            val friends = directory?.friends.orEmpty()
            if (friends.isEmpty() && !loading && !loadError) item {
                Text("Pide a un amigo su código para añadirlo.", color = Cream)
            }
            items(friends, key = { it.id }) { friend ->
                Column(
                    Modifier.fillMaxWidth().background(Panel, panelShape)
                        .border(1.dp, Gold.copy(alpha = 0.62f), panelShape).padding(14.dp)
                ) {
                    Text(friend.nickname, color = Cream, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { playFriend = friend }) { Text("Jugar juntos", color = Gold) }
                }
            }
        }
        playFriend?.let { friend ->
            Dialog(onDismissRequest = { playFriend = null }) {
                Column(Modifier.fillMaxWidth().background(Panel, panelShape).border(1.dp, Gold, panelShape).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("¿Cómo queréis jugar?", color = Cream, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    Text("Elegid la misma opción en los dos móviles.", color = Pale)
                    Button(modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Panel), onClick = { playFriend = null; onPlay(friend, false) }) { Text("Misma Wi-Fi · Local") }
                    Text("Conectaos al mismo router o punto de acceso. No hace falta Internet.", color = Cream, fontSize = 13.sp)
                    Button(modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Panel), onClick = { playFriend = null; onPlay(friend, true) }) { Text("Por Internet · Online") }
                    Text("Podéis estar en redes diferentes. Los dos necesitáis Internet.", color = Cream, fontSize = 13.sp)
                    TextButton(onClick = { playFriend = null }) { Text("Cancelar", color = Gold) }
                }
            }
        }
        if (showAdd) {
            Dialog(onDismissRequest = { if (!adding) showAdd = false }) {
                Column(
                    Modifier.fillMaxWidth().background(Panel, panelShape)
                        .border(1.dp, Gold, panelShape).padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Añadir amigo", color = Cream, fontSize = 21.sp, fontWeight = FontWeight.Black)
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it.trim().uppercase().take(10); addError = null },
                        enabled = !adding,
                        label = { Text("Código de amigo") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        isError = addError != null,
                        modifier = Modifier.fillMaxWidth()
                    )
                    addError?.let { Text(it, color = Color(0xFFFFA99B)) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(enabled = !adding, onClick = { showAdd = false }) {
                            Text("Cancelar", color = Cream)
                        }
                        Button(
                            enabled = !adding && code.matches(Regex("[0-9A-F]{10}")),
                            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Panel),
                            onClick = {
                                adding = true
                                addError = null
                                scope.launch {
                                    try {
                                        repository.addFriend(code)
                                        showAdd = false
                                        refresh++
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (error: Exception) {
                                        addError = error.message ?: "No se pudo añadir al amigo."
                                    } finally {
                                        adding = false
                                    }
                                }
                            }
                        ) { Text(if (adding) "Añadiendo…" else "Añadir") }
                    }
                }
            }
        }
    }
}
