package com.xnotes.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.model.Rgba
import com.xnotes.planner.PlannerPdf
import com.xnotes.planner.PlannerPdf.Sample
import com.xnotes.ui.icons.XnotesIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A made page is A4's shape. */
private const val PAGE_ASPECT = 595f / 842f

/**
 * Efnotes' "Yeni ajanda" / "Yeni günlük", on the [CreatePage] New notebook has too: the cover and a
 * day's page as they will be made, the name, the calendar and the pages to include, then Create.
 * [busy] holds the progress while it is made.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlannerDialog(kind: PlannerPdf.Kind, busy: Float?, onDismiss: () -> Unit, onCreate: (PlannerPdf.Spec) -> Unit) {
    val planner = kind == PlannerPdf.Kind.PLANNER
    val now = java.time.LocalDate.now()
    val firstYear = if (now.monthValue >= 10) now.year + 1 else now.year
    val years = listOf(firstYear, firstYear + 1, firstYear + 2)
    var name by remember { mutableStateOf(TextFieldValue("")) }
    var set by remember {
        mutableStateOf(
            PlannerPdf.Spec(
                kind = kind, name = "", cover = COVER_COLORS[if (planner) 0 else 4].toArgb(), year = firstYear,
                habits = planner, notes = planner, tabs = true, pixels = !planner,
            ),
        )
    }
    val spec = set.copy(name = name.text)
    val pages = remember(set) { PlannerPdf.pageCount(set) }
    val days = remember(set) { PlannerPdf.dayCount(set) }

    // A page to add or leave out, by its picture.
    @Composable
    fun tile(which: Sample, label: String, sub: String, on: Boolean, toggle: () -> Unit) =
        PageTile(which.name, label, sub, on, many = true, onClick = toggle) { w, h -> SamplePicture(set, which, label, w, h) }

    val monthly = stringResource(R.string.planner_monthly)
    val single = stringResource(R.string.planner_one_page)
    val pixels = tile(Sample.PIXELS, stringResource(R.string.planner_pixels), single, set.pixels) { set = set.copy(pixels = !set.pixels) }
    val extras = if (planner) {
        listOf(
            tile(Sample.HABITS, stringResource(R.string.planner_habits), monthly, set.habits) { set = set.copy(habits = !set.habits) },
            pixels,
            tile(Sample.BUDGET, stringResource(R.string.planner_budget), monthly, set.budget) { set = set.copy(budget = !set.budget) },
            tile(Sample.READING, stringResource(R.string.planner_reading), single, set.reading) { set = set.copy(reading = !set.reading) },
            tile(Sample.NOTES, stringResource(R.string.planner_notes), stringResource(R.string.planner_ten_pages), set.notes) { set = set.copy(notes = !set.notes) },
        )
    } else {
        listOf(
            tile(Sample.COVER, stringResource(R.string.diary_cover), single, set.coverPage) { set = set.copy(coverPage = !set.coverPage) },
            tile(Sample.MONTH, stringResource(R.string.diary_month_start), monthly, set.monthStart) { set = set.copy(monthStart = !set.monthStart) },
            pixels,
        )
    }

    TaskWindow(onDismiss, closeEnabled = busy == null, inParts = true) { close ->
        CreatePage(
            title = stringResource(if (planner) R.string.planner_title else R.string.diary_title),
            onClose = close,
            action = {
                BarButton(
                    if (busy != null) stringResource(R.string.planner_making, (busy * 100).toInt()) else stringResource(R.string.create),
                    XnotesIcons.check, busy = busy != null,
                ) { onCreate(spec) }
            },
            optionsBeside = true,
            hero = { layout ->
                val h = minOf(layout.sheetH, layout.sheetW / PAGE_ASPECT)
                val w = h * PAGE_ASPECT
                HeroCard(
                    layout.roomy,
                    sheets = {
                        if (planner || set.coverPage) {
                            val word = stringResource(R.string.cover)
                            HeroSheet(layout, word) { BookCover(w, h) { SamplePicture(spec, Sample.COVER, word, w, h) } }
                        } else {
                            HeroSheet(layout, stringResource(R.string.add_cover), onClick = { set = set.copy(coverPage = true) }) { NoCover(w, h) }
                        }
                        val day = stringResource(R.string.create_day_page)
                        HeroSheet(layout, day) {
                            PageStack(w, h, if (set.cream) CREAM else Rgba(255, 255, 255)) { pw, ph -> SamplePicture(set, Sample.DAY, day, pw, ph) }
                        }
                    },
                    fields = {
                        NameField(name, stringResource(if (planner) R.string.planner_name_hint else R.string.diary_name_hint)) { v ->
                            name = if (v.text.length > 40) v.copy(text = v.text.take(40)) else v
                        }
                        CoverColours(Rgba.fromArgb(set.cover)) { set = set.copy(cover = it.toArgb()) }
                        HeroNote(stringResource(R.string.planner_pages_n, pages), if (planner) set.year.toString() else stringResource(R.string.diary_days_n, days))
                    },
                )
            },
            options = {
                PrefCaption(stringResource(R.string.planner_calendar))
                MenuCard(buildList<MenuGroup> {
                    if (!planner) add {
                        ChoiceRow(
                            stringResource(R.string.diary_range),
                            listOf(stringResource(R.string.diary_full_year), stringResource(R.string.diary_this_month), stringResource(R.string.diary_three_months)),
                            set.range.ordinal,
                        ) { set = set.copy(range = PlannerPdf.Range.values()[it]) }
                    }
                    add { ChoiceRow(stringResource(R.string.planner_year), years.map { it.toString() }, years.indexOf(set.year)) { set = set.copy(year = years[it]) } }
                    if (planner) add {
                        ChoiceRow(
                            stringResource(R.string.planner_week_start),
                            listOf(stringResource(R.string.planner_mon), stringResource(R.string.planner_sun)), if (set.mondayFirst) 0 else 1,
                        ) { set = set.copy(mondayFirst = it == 0) }
                    }
                    add {
                        ChoiceRow(
                            stringResource(R.string.planner_paper),
                            listOf(stringResource(R.string.planner_cream), stringResource(R.string.planner_white)), if (set.cream) 0 else 1,
                        ) { set = set.copy(cream = it == 0) }
                    }
                    add { MenuSwitch(stringResource(R.string.planner_tabs), set.tabs, note = stringResource(R.string.planner_tabs_sub)) { set = set.copy(tabs = it) } }
                })
                if (!planner) {
                    PrefCaption(stringResource(R.string.create_day_page))
                    MenuCard(listOf<MenuGroup>(
                        {
                            ChoiceRow(
                                stringResource(R.string.diary_style),
                                listOf(stringResource(R.string.diary_style_question), stringResource(R.string.diary_style_free), stringResource(R.string.diary_style_photo)),
                                set.style.ordinal,
                            ) { set = set.copy(style = PlannerPdf.DiaryStyle.values()[it]) }
                        },
                        {
                            // The question belongs to its own style, and the photo style always holds the photo.
                            val asks = set.style == PlannerPdf.DiaryStyle.QUESTION
                            val photos = set.style == PlannerPdf.DiaryStyle.PHOTO
                            FlowRow(
                                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ToggleChip(XnotesIcons.question, stringResource(R.string.diary_question), asks && set.question, enabled = asks) { set = set.copy(question = !set.question) }
                                ToggleChip(XnotesIcons.smile, stringResource(R.string.diary_mood), set.mood) { set = set.copy(mood = !set.mood) }
                                ToggleChip(XnotesIcons.heart, stringResource(R.string.diary_grateful), set.grateful) { set = set.copy(grateful = !set.grateful) }
                                ToggleChip(XnotesIcons.image, stringResource(R.string.diary_photo), photos || set.photo, enabled = !photos) { set = set.copy(photo = !set.photo) }
                                ToggleChip(XnotesIcons.droplet, stringResource(R.string.diary_water), set.water) { set = set.copy(water = !set.water) }
                            }
                        },
                    ))
                }
            },
        ) { layout ->
            item("extras") { PrefCaption(stringResource(R.string.planner_extras)) }
            tileCard(layout.columns, PAGE_ASPECT, listOf(TileGroup(null, extras)))
        }
    }
}

private val CREAM = Rgba(0xFB, 0xF7, 0xEE)

/** The page of [spec] that [which] names, exactly as it will be made. The last picture stays until the new one is drawn. */
@Composable
private fun SamplePicture(spec: PlannerPdf.Spec, which: Sample, label: String, w: Dp, h: Dp) {
    val px = thumbPx(w)
    val landed = LocalWindowLanded.current
    val picture by produceState<ImageBitmap?>(null, spec, which, px) {
        awaitLanded(landed)
        value = withContext(Dispatchers.Default) { runCatching { PlannerPdf.sample(spec, which, px).asImageBitmap() }.getOrNull() } ?: value
    }
    val shown by animateFloatAsState(if (picture != null) 1f else 0f, tween(180), label = "sample")
    Box(Modifier.size(w, h)) {
        picture?.let { Image(it, contentDescription = label, Modifier.size(w, h), contentScale = ContentScale.Crop, alpha = shown) }
    }
}
