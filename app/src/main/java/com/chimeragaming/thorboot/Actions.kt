package com.chimeragaming.thorboot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Shared by the image and video screens, and kept outside their scrolling part so it is always in reach. */
@Composable
fun Actions(
    enabled: Boolean,
    canApply: Boolean,
    applied: Boolean,
    problem: String?,
    onPreview: () -> Unit,
    onUse: () -> Unit,
    onSave: () -> Unit,
    onRestart: () -> Unit,
) {
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(onClick = onPreview, enabled = enabled) { Text(stringResource(R.string.preview)) }
        Button(onClick = onUse, enabled = enabled && canApply) { Text(stringResource(R.string.use_it)) }
        TextButton(onClick = onSave, enabled = enabled) { Text(stringResource(R.string.save_copy)) }
    }
    problem?.let { Notice(it) }
    if (applied) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.pending), Modifier.weight(1f), color = Amber, fontSize = 15.sp)
            Button(onClick = onRestart, enabled = enabled) { Text(stringResource(R.string.restart)) }
        }
    } else if (!canApply) {
        Body(stringResource(R.string.use_needs_root), Modifier.padding(top = 6.dp))
    }
}
