package com.xnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.xnotes.R
import com.xnotes.planner.PlannerPdf
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor

/** The cover colours the web app offers. */
private val COVERS = listOf(0xFF7A2A4E, 0xFF3D6FB6, 0xFF3E8E5A, 0xFFD9893A, 0xFF6A4FD8, 0xFF4A5160)

/**
 * Efnotes' "Yeni Ajanda" / "Yeni Günlük": the cover and its colour, the name, the calendar and the
 * pages to include, then Create with the page count. [busy] holds the progress while it is made.
 */
@Composable
internal fun PlannerDialog(kind: PlannerPdf.Kind, busy: Float?, onDismiss: () -> Unit, onCreate: (PlannerPdf.Spec) -> Unit) {
    val palette = LocalPalette.current
    val planner = kind == PlannerPdf.Kind.PLANNER
    val now = java.time.LocalDate.now()
    val firstYear = if (now.monthValue >= 10) now.year + 1 else now.year
    var spec by remember {
        mutableStateOf(
            PlannerPdf.Spec(
                kind = kind, name = "", cover = (if (planner) COVERS[0] else COVERS[4]).toInt(), year = firstYear,
                habits = planner, notes = planner, tabs = true, pixels = !planner,
            ),
        )
    }
    val cover = Color(spec.cover)
    val pages = remember(spec) { PlannerPdf.pageCount(spec) }
    val days = remember(spec) { PlannerPdf.dayCount(spec) }
    val panel = panelColors()
    val text = palette.text.toComposeColor()
    val dim = palette.textDim.toComposeColor()
    val accent = palette.accent.toComposeColor()

    // Efnotes: the same frame as New note: a full screen, a bar with Close, the name and Create,
    // and on a wide screen the cover on the left beside the choices.
    @Composable
    fun Preview(w: androidx.compose.ui.unit.Dp) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Box(
                Modifier.width(w).height(w * 1.4f).shadow(14.dp, RoundedCornerShape(8.dp), ambientColor = cover, spotColor = cover)
                    .clip(RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp, topEnd = 10.dp, bottomEnd = 10.dp)).background(cover).padding(14.dp),
            ) {
                Text(stringResource(if (planner) R.string.planner_word else R.string.diary_word), color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text(
                    spec.year.toString().chunked(2).joinToString("\n"), color = Color.White, fontSize = 44.sp, lineHeight = 44.sp,
                    fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.BottomStart),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                COVERS.forEach { c ->
                    val on = spec.cover == c.toInt()
                    Box(
                        Modifier.size(30.dp).clip(CircleShape).background(Color(c))
                            .then(if (on) Modifier.border(2.dp, Color.White, CircleShape).border(3.dp, text, CircleShape) else Modifier)
                            .clickable { spec = spec.copy(cover = c.toInt()) },
                    )
                }
            }
            Text(
                stringResource(R.string.planner_pages_n, pages) + if (planner) "" else " · " + stringResource(R.string.diary_days_n, days),
                color = dim, fontSize = 13.sp,
            )
        }
    }

    @Composable
    fun Options() {
            val years = listOf(firstYear, firstYear + 1, firstYear + 2)
            if (planner) {
                Section(stringResource(R.string.planner_calendar))
                Group {
                    Choice(stringResource(R.string.planner_year), years.map { it.toString() }, years.indexOf(spec.year)) { spec = spec.copy(year = years[it]) }
                    Choice(stringResource(R.string.planner_week_start), listOf(stringResource(R.string.planner_mon), stringResource(R.string.planner_sun)), if (spec.mondayFirst) 0 else 1) { spec = spec.copy(mondayFirst = it == 0) }
                    Choice(stringResource(R.string.planner_paper), listOf(stringResource(R.string.planner_cream), stringResource(R.string.planner_white)), if (spec.cream) 0 else 1) { spec = spec.copy(cream = it == 0) }
                }
                Section(stringResource(R.string.planner_extras))
                Cards(
                    listOf(
                        Opt(XnotesIcons.check, 0xFFF8DDE6, stringResource(R.string.planner_habits), stringResource(R.string.planner_monthly), spec.habits) { spec = spec.copy(habits = !spec.habits) },
                        Opt(XnotesIcons.layoutGrid, 0xFFE6E4F8, stringResource(R.string.planner_pixels), stringResource(R.string.planner_one_page), spec.pixels) { spec = spec.copy(pixels = !spec.pixels) },
                        Opt(XnotesIcons.columns, 0xFFDDF3DD, stringResource(R.string.planner_budget), stringResource(R.string.planner_monthly), spec.budget) { spec = spec.copy(budget = !spec.budget) },
                        Opt(XnotesIcons.bookOpen, 0xFFDDE7F8, stringResource(R.string.planner_reading), stringResource(R.string.planner_one_page), spec.reading) { spec = spec.copy(reading = !spec.reading) },
                        Opt(XnotesIcons.edit, 0xFFFBEBCB, stringResource(R.string.planner_notes), stringResource(R.string.planner_ten_pages), spec.notes) { spec = spec.copy(notes = !spec.notes) },
                        Opt(XnotesIcons.tabs, 0xFFEDEFF3, stringResource(R.string.planner_tabs), stringResource(R.string.planner_tabs_sub), spec.tabs) { spec = spec.copy(tabs = !spec.tabs) },
                    ),
                )
            } else {
                Section(stringResource(R.string.diary_date))
                Group {
                    Choice(
                        stringResource(R.string.diary_range),
                        listOf(stringResource(R.string.diary_full_year), stringResource(R.string.diary_this_month), stringResource(R.string.diary_three_months)),
                        spec.range.ordinal,
                    ) { spec = spec.copy(range = PlannerPdf.Range.values()[it]) }
                    Choice(stringResource(R.string.planner_year), years.map { it.toString() }, years.indexOf(spec.year)) { spec = spec.copy(year = years[it]) }
                    Choice(stringResource(R.string.planner_paper), listOf(stringResource(R.string.planner_cream), stringResource(R.string.planner_white)), if (spec.cream) 0 else 1) { spec = spec.copy(cream = it == 0) }
                }
                Section(stringResource(R.string.diary_style))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(R.string.diary_style_question, R.string.diary_style_free, R.string.diary_style_photo).forEachIndexed { i, res ->
                        val on = spec.style.ordinal == i
                        Box(
                            Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(14.dp)).background(panel.card)
                                .border(if (on) 2.dp else 1.dp, if (on) accent else palette.border.toComposeColor(), RoundedCornerShape(14.dp))
                                .clickable { spec = spec.copy(style = PlannerPdf.DiaryStyle.values()[i]) },
                            contentAlignment = Alignment.Center,
                        ) { Text(stringResource(res), color = palette.text.toComposeColor(), fontSize = 14.sp) }
                    }
                }
                Section(stringResource(R.string.diary_on_page))
                Cards(
                    listOf(
                        Opt(XnotesIcons.info, 0xFFDDEFF8, stringResource(R.string.diary_question), stringResource(R.string.diary_question_sub), spec.question) { spec = spec.copy(question = !spec.question) },
                        Opt(XnotesIcons.palette, 0xFFE6E4F8, stringResource(R.string.diary_mood), stringResource(R.string.diary_mood_sub), spec.mood) { spec = spec.copy(mood = !spec.mood) },
                        Opt(XnotesIcons.heart, 0xFFF8DDE6, stringResource(R.string.diary_grateful), stringResource(R.string.diary_grateful_sub), spec.grateful) { spec = spec.copy(grateful = !spec.grateful) },
                        Opt(XnotesIcons.image, 0xFFFBEBCB, stringResource(R.string.diary_photo), stringResource(R.string.diary_photo_sub), spec.photo) { spec = spec.copy(photo = !spec.photo) },
                        Opt(XnotesIcons.dot, 0xFFDDF0F3, stringResource(R.string.diary_water), stringResource(R.string.diary_water_sub), spec.water) { spec = spec.copy(water = !spec.water) },
                    ),
                )
                Section(stringResource(R.string.planner_extras))
                Cards(
                    listOf(
                        Opt(XnotesIcons.bookOpen, 0xFFF8DDE6, stringResource(R.string.diary_cover), stringResource(R.string.planner_one_page), spec.coverPage) { spec = spec.copy(coverPage = !spec.coverPage) },
                        Opt(XnotesIcons.calendar, 0xFFDDF3DD, stringResource(R.string.diary_month_start), stringResource(R.string.planner_monthly), spec.monthStart) { spec = spec.copy(monthStart = !spec.monthStart) },
                        Opt(XnotesIcons.layoutGrid, 0xFFE6E4F8, stringResource(R.string.planner_pixels), stringResource(R.string.planner_one_page), spec.pixels) { spec = spec.copy(pixels = !spec.pixels) },
                        Opt(XnotesIcons.tabs, 0xFFEDEFF3, stringResource(R.string.planner_tabs), stringResource(R.string.planner_tabs_sub), spec.tabs) { spec = spec.copy(tabs = !spec.tabs) },
                    ),
                )
            }
    }

    Dialog(onDismissRequest = { if (busy == null) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // Efnotes: full screen like New note: the system bars stay hidden when the app hides them.
        MatchActivityWindow()
        androidx.compose.material3.Surface(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars), color = panel.sheet) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val wide = maxWidth >= 720.dp
                Column(Modifier.fillMaxSize()) {
                    Row(
                        Modifier.fillMaxWidth().height(72.dp).padding(start = if (wide) 16.dp else 12.dp, end = if (wide) 24.dp else 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (wide) 16.dp else 10.dp),
                    ) {
                        RoundButton(XnotesIcons.prev, stringResource(R.string.close_new_note), 40.dp, enabled = busy == null, onClick = onDismiss)
                        Column(Modifier.weight(1f)) {
                            val style = TextStyle(color = text, fontSize = if (wide) 22.sp else 18.sp)
                            BasicTextField(
                                spec.name, { spec = spec.copy(name = it.take(40)) }, singleLine = true,
                                textStyle = style, cursorBrush = SolidColor(accent),
                                decorationBox = { field ->
                                    Box {
                                        if (spec.name.isEmpty()) {
                                            Text(stringResource(if (planner) R.string.planner_name_hint else R.string.diary_name_hint), style = style.copy(color = dim.copy(alpha = 0.5f)), maxLines = 1)
                                        }
                                        field()
                                    }
                                },
                                modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(vertical = 4.dp),
                            )
                            Text(stringResource(if (planner) R.string.planner_title else R.string.diary_title), color = dim, fontSize = 12.sp)
                        }
                        androidx.compose.material3.Button(
                            onClick = { if (busy == null) onCreate(spec) },
                            shape = androidx.compose.material3.MaterialTheme.shapes.medium,
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = accent, contentColor = palette.onAccent.toComposeColor()),
                        ) {
                            if (busy != null) {
                                androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), color = palette.onAccent.toComposeColor(), strokeWidth = 2.dp)
                                Spacer(Modifier.size(8.dp))
                                Text(stringResource(R.string.planner_making, (busy * 100).toInt()), fontWeight = FontWeight.Medium)
                            } else {
                                Icon(XnotesIcons.check, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(8.dp))
                                Text(stringResource(R.string.planner_create), fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                    if (wide) {
                        Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                            Column(
                                Modifier.width(360.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = 28.dp, bottom = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) { Preview(150.dp) }
                            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 40.dp)) { Options() }
                        }
                    } else {
                        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 32.dp)) {
                            Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp), contentAlignment = Alignment.Center) { Preview(100.dp) }
                            Options()
                        }
                    }
                }
            }
        }
    }
}

private class Opt(val icon: ImageVector, val tile: Long, val title: String, val sub: String, val on: Boolean, val toggle: () -> Unit)

@Composable
private fun Section(title: String) {
    Text(
        title.uppercase(), color = LocalPalette.current.textDim.toComposeColor(), fontSize = 12.sp, letterSpacing = 1.sp,
        modifier = Modifier.padding(start = 6.dp, top = 22.dp, bottom = 8.dp),
    )
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(panelColors().card).padding(horizontal = 14.dp)) {
        content()
    }
}

@Composable
private fun Choice(label: String, options: List<String>, selected: Int, onPick: (Int) -> Unit) {
    val palette = LocalPalette.current
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = palette.text.toComposeColor(), fontSize = 15.sp, modifier = Modifier.weight(1f))
        Row(Modifier.clip(RoundedCornerShape(12.dp)).background(palette.chipFill.toComposeColor()).padding(3.dp)) {
            options.forEachIndexed { i, o ->
                val on = i == selected
                Text(
                    o, color = (if (on) palette.text else palette.textDim).toComposeColor(), fontSize = 14.sp,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (on) palette.surface.toComposeColor() else Color.Transparent)
                        .clickable { onPick(i) }.padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
    }
}

@Composable
private fun Cards(opts: List<Opt>) {
    val palette = LocalPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        opts.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { o ->
                    Column(
                        Modifier.weight(1f).heightIn(min = 104.dp).clip(RoundedCornerShape(16.dp)).background(panelColors().card)
                            .border(if (o.on) 2.dp else 0.dp, if (o.on) palette.accent.toComposeColor() else Color.Transparent, RoundedCornerShape(16.dp))
                            .clickable { o.toggle() }.padding(12.dp),
                    ) {
                        Row(Modifier.fillMaxWidth()) {
                            Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Color(o.tile)), contentAlignment = Alignment.Center) {
                                Icon(o.icon, null, tint = palette.text.toComposeColor().copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.weight(1f))
                            Box(
                                Modifier.size(22.dp).clip(CircleShape)
                                    .background(if (o.on) palette.accent.toComposeColor() else Color.Transparent)
                                    .border(1.5.dp, palette.textDim.toComposeColor(), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) { if (o.on) Icon(XnotesIcons.check, null, tint = Color.White, modifier = Modifier.size(14.dp)) }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(o.title, color = palette.text.toComposeColor(), fontSize = 14.5.sp)
                        Text(o.sub, color = palette.textDim.toComposeColor(), fontSize = 12.sp)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
