package com.xnotes.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.model.Rgba
import com.xnotes.planner.PlannerDesign
import com.xnotes.planner.PlannerPdf
import com.xnotes.planner.PlannerPdf.Sample
import com.xnotes.ui.theme.picture
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** A made page is A4's shape. */
private const val PAGE_ASPECT = 595f / 842f

/**
 * Efnotes' "Yeni ajanda" / "Yeni günlük", on the [CreatePage] New notebook has too: the cover and a
 * day's page as they will be made, the name, the calendar and the pages to include, then Create.
 * [busy] holds the progress while it is made.
 */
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
                    busy = busy != null,
                ) { onCreate(spec) }
            },
            picture = 100.dp,
            optionsFirst = true,
            hero = {
                HeroCard {
                    if (planner || set.coverPage) {
                        val word = stringResource(R.string.cover)
                        HeroSheet(140.dp, 196.dp, 1f / PAGE_ASPECT) { w, h -> BookCover(w, h) { SamplePicture(spec, Sample.COVER, word, w, h) } }
                    } else {
                        HeroSheet(140.dp, 196.dp, 1f / PAGE_ASPECT, onClick = { set = set.copy(coverPage = true) }) { w, h -> NoCover(w, h) }
                    }
                    val day = stringResource(R.string.create_day_page)
                    HeroSheet(140.dp, 196.dp, 1f / PAGE_ASPECT) { w, h ->
                        PageStack(w, h, Rgba.fromArgb(PlannerPdf.paperOf(set))) { pw, ph -> SamplePicture(set, Sample.DAY, day, pw, ph) }
                    }
                }
                Spacer(Modifier.height(CARD_GAP))
                MenuCard(listOf<MenuGroup>(
                    {
                        NameField(name, stringResource(if (planner) R.string.planner_name_hint else R.string.diary_name_hint)) { v ->
                            name = if (v.text.length > 40) v.copy(text = v.text.take(40)) else v
                        }
                    },
                    { CoverColours(Rgba.fromArgb(set.cover)) { set = set.copy(cover = it.toArgb()) } },
                ))
            },
            options = { layout ->
                PrefCaption(stringResource(R.string.planner_design))
                TileRows(
                    PlannerDesign.values().map { d ->
                        val word = stringResource(d.label)
                        PageTile(d.name, word, on = set.design == d, onClick = { set = set.copy(design = d) }) { w, h -> SamplePicture(set.copy(design = d), Sample.DAY, word, w, h) }
                    },
                    columns = if (layout.roomy) 6 else 3, picture = layout.picture, aspect = PAGE_ASPECT,
                )
                Spacer(Modifier.height(CARD_GAP))
                MenuCard(buildList<MenuGroup> {
                    if (!planner) add {
                        PickLine(
                            stringResource(R.string.diary_range),
                            listOf(stringResource(R.string.diary_full_year), stringResource(R.string.diary_this_month), stringResource(R.string.diary_three_months)),
                            set.range.ordinal,
                        ) { set = set.copy(range = PlannerPdf.Range.values()[it]) }
                    }
                    add { PickLine(stringResource(R.string.planner_year), years.map { it.toString() }, years.indexOf(set.year)) { set = set.copy(year = years[it]) } }
                    if (planner) add {
                        PickLine(
                            stringResource(R.string.planner_week_start),
                            listOf(stringResource(R.string.planner_mon), stringResource(R.string.planner_sun)), if (set.mondayFirst) 0 else 1,
                        ) { set = set.copy(mondayFirst = it == 0) }
                    }
                    // The other designs bring their own paper.
                    if (set.design == PlannerDesign.CLASSIC) add {
                        ChoiceRow(
                            stringResource(R.string.planner_paper),
                            listOf(stringResource(R.string.planner_cream), stringResource(R.string.planner_white)), if (set.cream) 0 else 1,
                        ) { set = set.copy(cream = it == 0) }
                    }
                    add { SwitchLine(stringResource(R.string.planner_tabs), set.tabs) { set = set.copy(tabs = it) } }
                })
                if (!planner) {
                    PrefCaption(stringResource(R.string.create_day_page))
                    // The question belongs to its own style, and the photo style always holds the photo.
                    val asks = set.style == PlannerPdf.DiaryStyle.QUESTION
                    val photos = set.style == PlannerPdf.DiaryStyle.PHOTO
                    MenuCard(listOf<MenuGroup>(
                        {
                            ChoiceRow(
                                stringResource(R.string.diary_style),
                                listOf(stringResource(R.string.diary_style_question), stringResource(R.string.diary_style_free), stringResource(R.string.diary_style_photo)),
                                set.style.ordinal,
                            ) { set = set.copy(style = PlannerPdf.DiaryStyle.values()[it]) }
                        },
                        { SwitchLine(stringResource(R.string.diary_question), asks && set.question, enabled = asks) { set = set.copy(question = it) } },
                        { SwitchLine(stringResource(R.string.diary_mood), set.mood) { set = set.copy(mood = it) } },
                        { SwitchLine(stringResource(R.string.diary_grateful), set.grateful) { set = set.copy(grateful = it) } },
                        { SwitchLine(stringResource(R.string.diary_photo), photos || set.photo, enabled = !photos) { set = set.copy(photo = it) } },
                        { SwitchLine(stringResource(R.string.diary_water), set.water) { set = set.copy(water = it) } },
                    ))
                }
            },
        ) { layout ->
            item("extras") { PrefCaption(stringResource(R.string.planner_extras)) }
            tileCard(layout, PAGE_ASPECT, listOf(TileGroup(null, extras)), whole = true)
            item("total") { PrefFoot(stringResource(R.string.planner_pages_n, pages)) }
        }
    }
}

private val PlannerDesign.label get() = when (this) {
    PlannerDesign.CLASSIC -> R.string.planner_design_classic
    PlannerDesign.PASTEL -> R.string.planner_design_pastel
    PlannerDesign.FLOWERS -> R.string.planner_design_flowers
    PlannerDesign.PLAIN -> R.string.planner_design_plain
    PlannerDesign.KRAFT -> R.string.planner_design_kraft
    PlannerDesign.NIGHT -> R.string.planner_design_night
}

/** The page of [spec] that [which] names, exactly as it will be made. The last picture stays until the new one is drawn. */
@Composable
private fun SamplePicture(spec: PlannerPdf.Spec, which: Sample, label: String, w: Dp, h: Dp) {
    val px = thumbPx(w)
    val window = LocalWindowParts.current
    val picture by produceState<ImageBitmap?>(null, spec, which, px) {
        window.up()
        value = withContext(Dispatchers.Default) { runCatching { PlannerPdf.sample(spec, which, px).asImageBitmap() }.getOrNull() } ?: value
    }
    Box(Modifier.size(w, h)) {
        picture?.let { Image(it, contentDescription = label, Modifier.size(w, h), contentScale = ContentScale.Crop) }
    }
}
