package com.chimeragaming.thorboot

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The Thor's top screen is about 830 dp wide and its bottom screen about 540 dp. */
@Composable
fun wideScreen() = LocalConfiguration.current.screenWidthDp >= 700

/** One group of settings. Groups are switched instead of scrolled, so that each one fits the screen. */
class Page(val title: Int, val content: @Composable ColumnScope.() -> Unit)

/**
 * An editor: the picture on the left and its settings on the right. Scrolling is only there for large
 * text sizes and for warnings.
 */
@Composable
fun Panes(
    picker: @Composable () -> Unit,
    actions: @Composable () -> Unit,
    pages: List<Page>,
    notices: @Composable ColumnScope.() -> Unit = {},
    picture: @Composable ColumnScope.() -> Unit,
) {
    if (wideScreen()) {
        Row(Modifier.fillMaxSize().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            Column(Modifier.weight(1.1f)) {
                picker()
                picture()
            }
            Column(Modifier.weight(1f)) {
                actions()
                Pages(pages, notices)
            }
        }
    } else {
        Column(Modifier.fillMaxSize().padding(top = 4.dp)) {
            picker()
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(0.8f), content = picture)
                Column(Modifier.weight(1f)) { Pages(pages, notices) }
            }
            HorizontalDivider()
            actions()
        }
    }
}

@Composable
fun Pages(pages: List<Page>, notices: @Composable ColumnScope.() -> Unit = {}) {
    var chosen by remember { mutableStateOf(0) }
    val page = pages[chosen.coerceAtMost(pages.lastIndex)]
    if (pages.size > 1) {
        Row {
            pages.forEachIndexed { index, it ->
                TextButton(
                    onClick = { chosen = index },
                    // Buttons are at least 58 dp wide otherwise, and five of those do not fit the bottom screen.
                    modifier = Modifier.widthIn(min = 1.dp),
                    contentPadding = PaddingValues(horizontal = if (wideScreen()) 10.dp else 7.dp),
                ) {
                    Text(stringResource(it.title), color = if (it === page) Amber else Grey, fontSize = 15.sp)
                }
            }
        }
    }
    key(page.title) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            page.content(this)
            notices()
        }
    }
}

/** A small button for choices, which shows when it is the chosen one. */
@Composable
fun Pill(text: String, chosen: Boolean = false, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.height(36.dp),
        border = BorderStroke(1.dp, if (chosen) Amber else Colours.outline),
        contentPadding = PaddingValues(horizontal = 14.dp),
    ) { Text(text, color = if (chosen) Amber else Colours.onBackground) }
}

@Composable
fun ScreenPicker(chosen: ThorScreen, onChoose: (ThorScreen) -> Unit, canRemove: Boolean, onRemove: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ThorScreen.entries.forEach {
            Pill(stringResource(it.title), it == chosen) { onChoose(it) }
        }
        if (canRemove && chosen == ThorScreen.BOTTOM) {
            TextButton(onClick = onRemove) { Text(stringResource(R.string.remove_bottom)) }
        }
    }
}
