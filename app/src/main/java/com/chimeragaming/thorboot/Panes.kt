package com.chimeragaming.thorboot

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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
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
