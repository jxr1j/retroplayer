package io.github.jxr1j.retroplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.jxr1j.retroplayer.library.Playlist
import io.github.jxr1j.retroplayer.library.LibraryIndex.Companion.titles
import io.github.jxr1j.retroplayer.playback.Settings

/** Ein Fenster mit Titelleiste, wie es damals aussah. */
@Composable
fun RetroDialog(title: String, onClose: () -> Unit, content: @Composable () -> Unit) = Dialog(onDismissRequest = onClose) {
    Column(Modifier.fillMaxWidth().bevel().padding(4.dp)) {
        Row(Modifier.fillMaxWidth().height(40.dp).padding(start = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            GoldLines(Modifier.weight(1f))
            Label(title.uppercase(), size = 12.sp)
            GoldLines(Modifier.weight(1f))
            MetalButton(onClose, Modifier.height(40.dp).padding(2.dp), "Schliessen") { SymbolIcon(Symbol.CLOSE, Modifier.padding(horizontal = 10.dp), 12.dp) }
        }
        content()
    }
}

/** Eine Aktion in einem [ActionMenu]. */
class MenuAction(val label: String, val run: () -> Unit)

/** Aktionen zu einem Eintrag, gross genug für den Daumen. */
@Composable
fun ActionMenu(title: String, actions: List<MenuAction>, onClose: () -> Unit) = RetroDialog("Aktion", onClose) {
    Column(Modifier.padding(4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ScreenText(title, Modifier.padding(horizontal = 6.dp, vertical = 4.dp), Retro.label, maxLines = 2)
        for (action in actions) {
            MetalButton({ onClose(); action.run() }, Modifier.fillMaxWidth().height(50.dp)) { ButtonText(action.label, size = 17.sp, fixed = false) }
        }
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onClose: () -> Unit) = RetroDialog(title, onClose) {
    ScreenText(text, Modifier.padding(12.dp), Retro.label, maxLines = 8)
    DialogButtons(confirm, enabled = true, { onClose(); onConfirm() }, onClose)
}

@Composable
private fun DialogButtons(confirm: String, enabled: Boolean, onConfirm: () -> Unit, onClose: () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton("Abbrechen", onClose, Modifier.weight(1f).height(48.dp))
        TextButton(confirm, onConfirm, Modifier.weight(1f).height(48.dp), enabled)
    }

/** Fragt nach einem Text. Der Knopf ist erst frei, wenn [accept] zustimmt. */
@Composable
fun InputDialog(
    title: String, initial: String, confirm: String, hint: String? = null, number: Boolean = false,
    accept: (String) -> Boolean = { it.isNotBlank() }, onClose: () -> Unit, onConfirm: (String) -> Unit,
) = RetroDialog(title, onClose) {
    val field = rememberTextFieldState(initial, TextRange(0, initial.length))
    val focus = remember { FocusRequester() }
    val finish = { field.text.toString().let { text -> if (accept(text)) { onClose(); onConfirm(text) } } }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Box(Modifier.padding(8.dp)) {
        RetroTextField(
            field, title, Modifier.fillMaxWidth().focusRequester(focus),
            KeyboardOptions(KeyboardCapitalization.Sentences, keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text, imeAction = ImeAction.Done),
            onSubmit = finish,
        )
    }
    if (hint != null) ScreenText(hint, Modifier.padding(horizontal = 12.dp), Retro.labelDim, 17.sp, maxLines = 2)
    DialogButtons(confirm, accept(field.text.toString()), finish, onClose)
}

@Composable
fun SpeedDialog(speed: Int, onClose: () -> Unit, onSpeed: (Int) -> Unit) = InputDialog(
    "Tempo", Settings.formatSpeed(speed), "Setzen", "0.25 bis 3.00", number = true,
    accept = { Settings.parseSpeed(it) != null }, onClose = onClose, onConfirm = { text -> Settings.parseSpeed(text)?.let(onSpeed) },
)

/** Lässt eine Playlist wählen oder eine neue anlegen. [onPick] bekommt `null` für «neu». */
@Composable
fun PlaylistPicker(playlists: List<Playlist>, onClose: () -> Unit, onPick: (Playlist?) -> Unit) = RetroDialog("Zu Playlist", onClose) {
    LazyColumn(Modifier.padding(4.dp).heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item { TextButton("Neue Playlist", { onClose(); onPick(null) }, Modifier.fillMaxWidth().height(50.dp)) }
        items(playlists, key = { it.id }) { playlist ->
            MetalButton({ onClose(); onPick(playlist) }, Modifier.fillMaxWidth().height(50.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    ButtonText(playlist.name, Modifier.weight(1f), size = 17.sp, fixed = false)
                    ButtonText(titles(playlist.entries.size), color = Retro.keyDark, size = 14.sp, fixed = false)
                }
            }
        }
    }
}

/** Eingabefeld im Stil der grünen Anzeige. */
@Composable
fun RetroTextField(
    state: TextFieldState, description: String, modifier: Modifier = Modifier, options: KeyboardOptions = KeyboardOptions.Default,
    placeholder: String = "", onSubmit: () -> Unit = {}, trailing: @Composable () -> Unit = {},
) = BasicTextField(
    state, modifier.height(44.dp).semantics { contentDescription = description },
    textStyle = TextStyle(color = Retro.lcdGlow, fontFamily = Retro.screen, fontSize = 22.sp),
    lineLimits = TextFieldLineLimits.SingleLine, cursorBrush = SolidColor(Retro.lcdGlow),
    keyboardOptions = options, onKeyboardAction = { onSubmit() },
    decorator = { field ->
        Row(Modifier.bevel(raised = false, face = Retro.lcd).padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                if (state.text.isEmpty()) ScreenText(placeholder, color = Retro.lcdDim.copy(alpha = 0.7f), size = 22.sp)
                field()
            }
            trailing()
        }
    },
)
