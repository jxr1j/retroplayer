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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.jxr1j.retroplayer.library.LibraryIndex.Companion.titles
import io.github.jxr1j.retroplayer.library.Playlist
import io.github.jxr1j.retroplayer.playback.Settings

/** Ein Fenster über allem anderen. */
@Composable
fun DialogWindow(title: String, onClose: () -> Unit, content: @Composable () -> Unit) = Dialog(onDismissRequest = onClose) {
    Window(title.uppercase(), bar = { WindowButton(Symbol.CLOSE, "Schliessen", onClick = onClose) }) {
        Column(Modifier.fillMaxWidth().padding(12.dp), Arrangement.spacedBy(8.dp)) { content() }
    }
}

/** Eine Aktion in einem [ActionMenu]. [chosen] hebt hervor, was gerade gilt. */
class MenuAction(val label: String, val chosen: Boolean = false, val run: () -> Unit)

/** Aktionen zu einem Eintrag, gross genug für den Daumen. */
@Composable
fun ActionMenu(title: String, actions: List<MenuAction>, onClose: () -> Unit) = DialogWindow(title, onClose) {
    LazyColumn(Modifier.heightIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        items(actions) { action ->
            Key({ onClose(); action.run() }, Modifier.fillMaxWidth().height(46.dp), active = action.chosen) {
                Txt(action.label, Modifier.padding(horizontal = 8.dp), Skin.face(Role.PLAIN, action.chosen).text, 14.sp, FontWeight.Medium, fixed = false)
            }
        }
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onClose: () -> Unit) = DialogWindow(title, onClose) {
    Txt(text, color = Skin.textSoft, size = 14.sp, maxLines = 8, fixed = false)
    DialogButtons(confirm, enabled = true, { onClose(); onConfirm() }, onClose)
}

@Composable
private fun DialogButtons(confirm: String, enabled: Boolean, onConfirm: () -> Unit, onClose: () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextKey("ABBRECHEN", onClose, Modifier.weight(1f).height(44.dp), size = 13.sp)
        TextKey(confirm.uppercase(), onConfirm, Modifier.weight(1f).height(44.dp), enabled, size = 13.sp, role = Role.ACCENT)
    }

/** Fragt nach einem Text. Der Knopf ist erst frei, wenn [accept] zustimmt. */
@Composable
fun InputDialog(
    title: String, initial: String, confirm: String, hint: String? = null, number: Boolean = false,
    accept: (String) -> Boolean = { it.isNotBlank() }, onClose: () -> Unit, onConfirm: (String) -> Unit,
) = DialogWindow(title, onClose) {
    val field = rememberTextFieldState(initial, TextRange(0, initial.length))
    val focus = remember { FocusRequester() }
    val finish = { field.text.toString().let { text -> if (accept(text)) { onClose(); onConfirm(text) } } }
    LaunchedEffect(Unit) { focus.requestFocus() }
    InputField(
        field, title, Modifier.fillMaxWidth().focusRequester(focus),
        KeyboardOptions(KeyboardCapitalization.Sentences, keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text, imeAction = ImeAction.Done),
        onSubmit = finish,
    )
    if (hint != null) Txt(hint, color = Skin.textDim, size = 12.sp, maxLines = 2, fixed = false)
    DialogButtons(confirm, accept(field.text.toString()), finish, onClose)
}

@Composable
fun SpeedDialog(speed: Int, onClose: () -> Unit, onSpeed: (Int) -> Unit) = InputDialog(
    "Tempo", Settings.formatSpeed(speed), "Setzen", "0.25 bis 3.00", number = true,
    accept = { Settings.parseSpeed(it) != null }, onClose = onClose, onConfirm = { text -> Settings.parseSpeed(text)?.let(onSpeed) },
)

/** Lässt eine Playlist wählen oder eine neue anlegen. [onPick] bekommt `null` für «neu». */
@Composable
fun PlaylistPicker(playlists: List<Playlist>, onClose: () -> Unit, onPick: (Playlist?) -> Unit) = DialogWindow("Zu Playlist", onClose) {
    LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        item { TextKey("NEUE PLAYLIST", { onClose(); onPick(null) }, Modifier.fillMaxWidth().height(46.dp), size = 13.sp) }
        items(playlists, key = { it.id }) { playlist ->
            Key({ onClose(); onPick(playlist) }, Modifier.fillMaxWidth().height(46.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Txt(playlist.name, Modifier.weight(1f), Skin.face(Role.PLAIN).text, 14.sp, FontWeight.Medium, fixed = false)
                    Txt(titles(playlist.entries.size), color = if (Skin.look.light) Skin.text else Skin.textDim, size = 11.5.sp, fixed = false)
                }
            }
        }
    }
}

/** Eingabefeld in einer Zeile. */
@Composable
fun InputField(
    state: TextFieldState, description: String, modifier: Modifier = Modifier, options: KeyboardOptions = KeyboardOptions.Default,
    placeholder: String = "", onSubmit: () -> Unit = {}, trailing: @Composable () -> Unit = {},
) = BasicTextField(
    state, modifier.height(40.dp).semantics { contentDescription = description },
    textStyle = TextStyle(color = if (Skin.look.light) Skin.text else Skin.accent, fontFamily = Skin.look.font, fontSize = 15.sp),
    lineLimits = TextFieldLineLimits.SingleLine, cursorBrush = SolidColor(Skin.accent),
    keyboardOptions = options, onKeyboardAction = { onSubmit() },
    decorator = { field ->
        Row(Modifier.inputWell().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                if (state.text.isEmpty()) Txt(placeholder, color = Skin.textDim, size = 13.5.sp, fixed = false)
                field()
            }
            trailing()
        }
    },
)
