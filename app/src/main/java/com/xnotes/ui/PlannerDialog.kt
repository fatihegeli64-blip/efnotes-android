package com.xnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                COVERS.forEach { c -> ThemeDot(spec.cover == c.toInt(), accent, Color(c)) { spec = spec.copy(cover = c.toInt()) } }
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
                PrefCaption(stringResource(R.string.planner_calendar))
                Group(
                    { Choice(stringResource(R.string.planner_year), years.map { it.toString() }, years.indexOf(spec.year)) { spec = spec.copy(year = years[it]) } },
                    { Choice(stringResource(R.string.planner_week_start), listOf(stringResource(R.string.planner_mon), stringResource(R.string.planner_sun)), if (spec.mondayFirst) 0 else 1) { spec = spec.copy(mondayFirst = it == 0) } },
                    { Choice(stringResource(R.string.planner_paper), listOf(stringResource(R.string.planner_cream), stringResource(R.string.planner_white)), if (spec.cream) 0 else 1) { spec = spec.copy(cream = it == 0) } },
                )
                PrefCaption(stringResource(R.string.planner_extras))
                Cards(
                    listOf(
                        Opt(XnotesIcons.check, TileTone.ROSE, stringResource(R.string.planner_habits), stringResource(R.string.planner_monthly), spec.habits) { spec = spec.copy(habits = !spec.habits) },
                        Opt(XnotesIcons.layoutGrid, TileTone.VIOLET, stringResource(R.string.planner_pixels), stringResource(R.string.planner_one_page), spec.pixels) { spec = spec.copy(pixels = !spec.pixels) },
                        Opt(XnotesIcons.columns, TileTone.LEAF, stringResource(R.string.planner_budget), stringResource(R.string.planner_monthly), spec.budget) { spec = spec.copy(budget = !spec.budget) },
                        Opt(XnotesIcons.bookOpen, TileTone.BLUE, stringResource(R.string.planner_reading), stringResource(R.string.planner_one_page), spec.reading) { spec = spec.copy(reading = !spec.reading) },
                        Opt(XnotesIcons.edit, TileTone.AMBER, stringResource(R.string.planner_notes), stringResource(R.string.planner_ten_pages), spec.notes) { spec = spec.copy(notes = !spec.notes) },
                        Opt(XnotesIcons.tabs, TileTone.GREY, stringResource(R.string.planner_tabs), stringResource(R.string.planner_tabs_sub), spec.tabs) { spec = spec.copy(tabs = !spec.tabs) },
                    ),
                )
            } else {
                PrefCaption(stringResource(R.string.diary_date))
                Group(
                    { Choice(
                        stringResource(R.string.diary_range),
                        listOf(stringResource(R.string.diary_full_year), stringResource(R.string.diary_this_month), stringResource(R.string.diary_three_months)),
                        spec.range.ordinal,
                    ) { spec = spec.copy(range = PlannerPdf.Range.values()[it]) } },
                    { Choice(stringResource(R.string.planner_year), years.map { it.toString() }, years.indexOf(spec.year)) { spec = spec.copy(year = years[it]) } },
                    { Choice(stringResource(R.string.planner_paper), listOf(stringResource(R.string.planner_cream), stringResource(R.string.planner_white)), if (spec.cream) 0 else 1) { spec = spec.copy(cream = it == 0) } },
                )
                PrefCaption(stringResource(R.string.diary_style))
                PanelSegmented(
                    listOf(stringResource(R.string.diary_style_question), stringResource(R.string.diary_style_free), stringResource(R.string.diary_style_photo)),
                    spec.style.ordinal, { spec = spec.copy(style = PlannerPdf.DiaryStyle.values()[it]) }, height = 40.dp, sunken = false,
                )
                PrefCaption(stringResource(R.string.diary_on_page))
                Cards(
                    listOf(
                        Opt(XnotesIcons.info, TileTone.BLUE, stringResource(R.string.diary_question), stringResource(R.string.diary_question_sub), spec.question) { spec = spec.copy(question = !spec.question) },
                        Opt(XnotesIcons.palette, TileTone.VIOLET, stringResource(R.string.diary_mood), stringResource(R.string.diary_mood_sub), spec.mood) { spec = spec.copy(mood = !spec.mood) },
                        Opt(XnotesIcons.heart, TileTone.ROSE, stringResource(R.string.diary_grateful), stringResource(R.string.diary_grateful_sub), spec.grateful) { spec = spec.copy(grateful = !spec.grateful) },
                        Opt(XnotesIcons.image, TileTone.AMBER, stringResource(R.string.diary_photo), stringResource(R.string.diary_photo_sub), spec.photo) { spec = spec.copy(photo = !spec.photo) },
                        Opt(XnotesIcons.dot, TileTone.TEAL, stringResource(R.string.diary_water), stringResource(R.string.diary_water_sub), spec.water) { spec = spec.copy(water = !spec.water) },
                    ),
                )
                PrefCaption(stringResource(R.string.planner_extras))
                Cards(
                    listOf(
                        Opt(XnotesIcons.bookOpen, TileTone.ROSE, stringResource(R.string.diary_cover), stringResource(R.string.planner_one_page), spec.coverPage) { spec = spec.copy(coverPage = !spec.coverPage) },
                        Opt(XnotesIcons.calendar, TileTone.LEAF, stringResource(R.string.diary_month_start), stringResource(R.string.planner_monthly), spec.monthStart) { spec = spec.copy(monthStart = !spec.monthStart) },
                        Opt(XnotesIcons.layoutGrid, TileTone.VIOLET, stringResource(R.string.planner_pixels), stringResource(R.string.planner_one_page), spec.pixels) { spec = spec.copy(pixels = !spec.pixels) },
                        Opt(XnotesIcons.tabs, TileTone.GREY, stringResource(R.string.planner_tabs), stringResource(R.string.planner_tabs_sub), spec.tabs) { spec = spec.copy(tabs = !spec.tabs) },
                    ),
                )
            }
    }

    TaskScreen(onDismiss = { if (busy == null) onDismiss() }) { wide ->
        TaskBar(
            wide, stringResource(R.string.close_new_note), onDismiss, closeEnabled = busy == null,
            actions = {
                BarButton(
                    if (busy != null) stringResource(R.string.planner_making, (busy * 100).toInt()) else stringResource(R.string.planner_create),
                    XnotesIcons.check, busy = busy != null,
                ) { onCreate(spec) }
            },
        ) {
            TaskName(
                spec.name, stringResource(if (planner) R.string.planner_name_hint else R.string.diary_name_hint),
                stringResource(if (planner) R.string.planner_title else R.string.diary_title), wide,
            ) { spec = spec.copy(name = it.take(40)) }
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

private class Opt(val icon: ImageVector, val tone: TileTone, val title: String, val sub: String, val on: Boolean, val toggle: () -> Unit)

/** The calendar's choices on one card, a hairline between each. */
@Composable
private fun Group(vararg rows: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(panelColors().card)) {
        rows.forEachIndexed { i, row ->
            if (i > 0) CardDivider()
            row()
        }
    }
}

@Composable
private fun Choice(label: String, options: List<String>, selected: Int, onPick: (Int) -> Unit) {
    MenuRow(label) {
        Box(Modifier.width(76.dp * options.size)) { PanelSegmented(options, selected, onPick, height = 30.dp) }
    }
}

/** What to include, three cards a row; a tap ticks one on or off. */
@Composable
private fun Cards(opts: List<Opt>) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.medium
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        opts.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { o ->
                    Column(
                        Modifier.weight(1f).heightIn(min = 104.dp).clip(shape).background(panelColors().card)
                            .then(if (o.on) Modifier.border(2.dp, palette.accent.toComposeColor(), shape) else Modifier)
                            .toggleable(o.on, role = Role.Checkbox) { o.toggle() }.padding(12.dp),
                    ) {
                        Row(Modifier.fillMaxWidth()) {
                            ToneTile(o.icon, o.tone, 32.dp)
                            Spacer(Modifier.weight(1f))
                            PickMark(o.on)
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(o.title, color = palette.text.toComposeColor(), fontSize = 14.sp)
                        Text(o.sub, color = palette.textDim.toComposeColor(), fontSize = 12.sp)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
