package com.passion.knownow.ui.components

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType

/**
 * Keyboard behaviour for the app's text fields.
 *
 * Search and identifiers must not be capitalised or autocorrected: ServiceNow terms such as
 * `sys_user` and `ACL` are common queries. Titles and prose get capitalisation because that is
 * what people expect when writing notes.
 */
object FieldKeyboard {
    val Search = KeyboardOptions(
        keyboardType = KeyboardType.Text,
        imeAction = ImeAction.Search,
        autoCorrectEnabled = false,
        capitalization = KeyboardCapitalization.None,
    )
    val Title = KeyboardOptions(
        keyboardType = KeyboardType.Text,
        imeAction = ImeAction.Done,
        autoCorrectEnabled = true,
        capitalization = KeyboardCapitalization.Words,
    )
    val Prose = KeyboardOptions(
        keyboardType = KeyboardType.Text,
        imeAction = ImeAction.Default,
        autoCorrectEnabled = true,
        capitalization = KeyboardCapitalization.Sentences,
    )
    val Tags = KeyboardOptions(
        keyboardType = KeyboardType.Text,
        imeAction = ImeAction.Done,
        autoCorrectEnabled = false,
        capitalization = KeyboardCapitalization.None,
    )
}

/** Dismissing the keyboard on Search/Done makes the result list immediately visible. */
@Composable
fun rememberFieldKeyboardActions(): KeyboardActions {
    val focusManager = LocalFocusManager.current
    return remember(focusManager) {
        KeyboardActions(
            onSearch = { focusManager.clearFocus() },
            onDone = { focusManager.clearFocus() },
        )
    }
}
