package com.xnotes.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.accentWash
import com.xnotes.ui.theme.toComposeColor

/*
 * Efnotes: small parts the settings, the Cloud page and a note's panels share.
 */

/** The palest wash of the accent: behind a row's icon, a chosen tile or a pill that is on. */
@Composable
internal fun softAccent(): Color = LocalPalette.current.accentWash.toComposeColor()

/** The green of something that is as it should be. */
@Composable
internal fun goodGreen(): Color = if (LocalPalette.current.isDark) Color(0xFF32A04B) else Color(0xFF248A3D)

/** [count] tiles in rows of [columns], every one as wide as the next. */
@Composable
internal fun TileGrid(count: Int, columns: Int, modifier: Modifier = Modifier, gap: Dp = 10.dp, rowGap: Dp = gap, tile: @Composable (index: Int, modifier: Modifier) -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(rowGap)) {
        for (row in 0 until count step columns) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                for (i in row until row + columns) if (i < count) tile(i, Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
            }
        }
    }
}

/**
 * A page's Reset, at the end of its title. It stands where a finger passes, so it asks before it puts
 * anything back, unless what it resets is in view and quickly put right again.
 */
@Composable
internal fun ResetChip(what: String, ask: Boolean = true, onReset: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    AccentWord(stringResource(R.string.reset)) { if (ask) asking = true else onReset() }
    if (asking) SheetDialog(
        title = stringResource(R.string.pref_reset_ask, what),
        onDismiss = { asking = false },
        text = stringResource(R.string.pref_reset_ask_body),
        foot = {
            ConfirmButtons(stringResource(R.string.reset), { asking = false }) {
                asking = false
                onReset()
            }
        },
    )
}
