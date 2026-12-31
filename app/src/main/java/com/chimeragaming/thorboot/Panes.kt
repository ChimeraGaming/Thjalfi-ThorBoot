package com.chimeragaming.thorboot

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** The Thor's top screen is about 830 dp wide and its bottom screen about 540 dp. */
@Composable
fun wideScreen() = LocalConfiguration.current.screenWidthDp >= 700

/** Side by side on the top screen, one column on the bottom screen. The actions never scroll away. */
@Composable
fun Panes(
    leftWeight: Float = 1.2f,
    actions: (@Composable () -> Unit)? = null,
    second: @Composable ColumnScope.() -> Unit,
    first: @Composable ColumnScope.() -> Unit,
) {
    if (wideScreen()) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            Column(Modifier.weight(leftWeight).verticalScroll(rememberScrollState()), content = first)
            Column(Modifier.weight(1f)) {
                actions?.invoke()
                Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp), content = second)
            }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
                first()
                second()
            }
            if (actions != null) {
                HorizontalDivider()
                actions()
            }
        }
    }
}

/** The bottom screen is nearly square, so its editor is narrower to stay the same height. */
@Composable
fun editorWidth(screen: ThorScreen, wide: Float): Float {
    val top = if (wideScreen()) wide else 0.76f
    return if (screen == ThorScreen.TOP) top else top * ThorScreen.BOTTOM.ratio / ThorScreen.TOP.ratio
}

@Composable
fun ScreenPicker(chosen: ThorScreen, onChoose: (ThorScreen) -> Unit, canRemove: Boolean, onRemove: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ThorScreen.entries.forEach {
            OutlinedButton(onClick = { onChoose(it) }, border = BorderStroke(1.dp, if (it == chosen) Amber else Colours.outline)) {
                Text(stringResource(it.title), color = if (it == chosen) Amber else Colours.onBackground)
            }
        }
        if (canRemove && chosen == ThorScreen.BOTTOM) {
            TextButton(onClick = onRemove) { Text(stringResource(R.string.remove_bottom)) }
        }
    }
}
