package com.xnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
    Dialog(onDismissRequest = { if (busy == null) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 28.dp), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 620.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(palette.bg.toComposeColor()),
            ) {
                Row(Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.cancel), color = palette.textDim.toComposeColor(), fontSize = 15.sp,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = busy == null) { onDismiss() }.padding(6.dp),
                    )
                    Text(
                        stringResource(if (planner) R.string.planner_title else R.string.diary_title),
                        color = palette.text.toComposeColor(), fontSize = 16.sp, fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(60.dp))
                }
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                    // The cover, its colours and the name.
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(palette.surface.toComposeColor()).padding(vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.width(120.dp).height(168.dp).shadow(14.dp, RoundedCornerShape(8.dp), ambientColor = cover, spotColor = cover).clip(RoundedCornerShape(8.dp)).background(cover).padding(12.dp)) {
                            Text(stringResource(if (planner) R.string.planner_word else R.string.diary_word), color = Color.White, fontSize = 7.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                            Text(
                                spec.year.toString().chunked(2).joinToString("\n"), color = Color.White, fontSize = 38.sp, lineHeight = 38.sp,
                                fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.BottomStart),
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            COVERS.forEach { c ->
                                val on = spec.cover == c.toInt()
                                Box(
                                    Modifier.size(30.dp).clip(CircleShape).background(Color(c))
                                        .then(if (on) Modifier.border(2.dp, Color.White, CircleShape).border(3.dp, palette.text.toComposeColor(), CircleShape) else Modifier)
                                        .clickable { spec = spec.copy(cover = c.toInt()) },
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
                            if (spec.name.isEmpty()) {
                                Text(stringResource(if (planner) R.string.planner_name_hint else R.string.diary_name_hint), color = palette.textDim.toComposeColor(), fontSize = 18.sp)
                            }
                            BasicTextField(
                                spec.name, { spec = spec.copy(name = it.take(40)) }, singleLine = true,
                                textStyle = TextStyle(color = palette.text.toComposeColor(), fontSize = 18.sp, textAlign = TextAlign.Center),
                                cursorBrush = SolidColor(cover), modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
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
                                    Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(14.dp)).background(palette.surface.toComposeColor())
                                        .border(if (on) 2.dp else 1.dp, if (on) cover else palette.border.toComposeColor(), RoundedCornerShape(14.dp))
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
                    Spacer(Modifier.height(16.dp))
                }
                Box(
                    Modifier.padding(16.dp).fillMaxWidth().height(56.dp).clip(RoundedCornerShape(28.dp)).background(cover)
                        .clickable(enabled = busy == null) { onCreate(spec) },
                    contentAlignment = Alignment.Center,
                ) {
                    val label = if (busy != null) stringResource(R.string.planner_making, (busy * 100).toInt())
                    else stringResource(R.string.planner_create) + "  · " + stringResource(R.string.planner_pages_n, pages) + if (planner) "" else " · " + stringResource(R.string.diary_days_n, days)
                    Text(label, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium)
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
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(LocalPalette.current.surface.toComposeColor()).padding(horizontal = 14.dp)) {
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
                        Modifier.weight(1f).heightIn(min = 104.dp).clip(RoundedCornerShape(16.dp)).background(palette.surface.toComposeColor())
                            .border(if (o.on) 2.dp else 0.dp, if (o.on) palette.text.toComposeColor().copy(alpha = 0.55f) else Color.Transparent, RoundedCornerShape(16.dp))
                            .clickable { o.toggle() }.padding(12.dp),
                    ) {
                        Row(Modifier.fillMaxWidth()) {
                            Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Color(o.tile)), contentAlignment = Alignment.Center) {
                                Icon(o.icon, null, tint = palette.text.toComposeColor().copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.weight(1f))
                            Box(
                                Modifier.size(22.dp).clip(CircleShape)
                                    .background(if (o.on) palette.text.toComposeColor().copy(alpha = 0.6f) else Color.Transparent)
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
