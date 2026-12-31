package com.chimeragaming.thorboot

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Applies the number when typing is finished, because half-typed numbers are often valid but wrong. */
@Composable
fun Number(label: Int, value: Double, range: ClosedFloatingPointRange<Double>, whole: Boolean = false, onChange: (Double) -> Unit) {
    val focus = LocalFocusManager.current
    var typed by remember { mutableStateOf<String?>(null) }
    fun parse(text: String) = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it in range }
    fun finish() {
        typed?.let(::parse)?.let(onChange)
        typed = null
    }
    OutlinedTextField(
        value = typed ?: if (whole) value.roundToInt().toString() else "%.2f".format(value),
        onValueChange = { typed = it },
        label = { Text(stringResource(label)) },
        isError = typed?.let { parse(it) == null } == true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions { focus.clearFocus() },
        singleLine = true,
        modifier = Modifier.width(if (whole) 180.dp else 120.dp).onFocusChanged { if (!it.isFocused) finish() },
    )
}
