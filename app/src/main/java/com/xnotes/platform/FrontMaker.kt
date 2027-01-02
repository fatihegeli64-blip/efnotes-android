package com.xnotes.platform

import android.content.Context
import android.graphics.Bitmap
import com.xnotes.R
import com.xnotes.core.model.Document
import com.xnotes.core.model.FrontDesign
import com.xnotes.core.model.FrontPage
import com.xnotes.core.model.FrontPages
import com.xnotes.core.model.PageStyle
import com.xnotes.core.model.Rgba
import com.xnotes.format.TemplatePackage
import java.io.File
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

/**
 * Efnotes: turns a [FrontPage] into the two pages behind a note's cover, and back. Each is a template package with one
 * picture over the whole page, as [CoverMaker]'s covers are; what they were made of lies with the first page's.
 */
object FrontMaker {
    /** The line of `template.json` that holds [FrontPage.write]; readers that do not know it pass over it. */
    private const val RECIPE = "efnotesFront"
    private const val PHOTO = "art/photo"
    private const val PHOTO_SIDE = 1000

    /** How wide the pictures are. Their letters are small, so they get more than a cover. */
    private const val WIDTH = 1800
    private const val LINING_WIDTH = 1400

    /** The words printed on first pages, in the app's language. */
    fun words(context: Context) = FrontPainter.Words(
        context.getString(R.string.front_word_wreath), context.getString(R.string.front_word_classic), context.getString(R.string.front_word_classic_under),
        context.getString(R.string.front_word_night), context.getString(R.string.front_word_night_under), context.getString(R.string.front_word_label),
    )

    /** The photo a page shows until there is one of its own. IO. */
    fun example(): File? = TemplateLibrary.bundledPicture("xtemplate.examples.cover-floe", "images/floe.webp")

    /** Makes both pages of [front] for paper of [pageMm] and has them at hand in [TemplateLibrary]. IO, and a fraction of a second's work. */
    fun make(context: Context, front: FrontPage, pageMm: Pair<Double, Double>): FrontPages.Dress {
        val dir = CoverMaker.folder(context)
        val temps = ArrayList<File>()
        fun temp(name: String) = File.createTempFile(name, null, dir).also { temps += it }

        /** A page of [picture] alone, on [paper]. */
        fun page(id: String, name: String, picture: Bitmap, sharp: Boolean, paper: Rgba, recipe: String?, more: List<Pair<String, File>> = emptyList()): PageStyle {
            val file = temp("front")
            val src = if (sharp) "images/page.png" else "images/page.jpg"
            check(file.outputStream().use { picture.compress(if (sharp) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 92, it) })
            picture.recycle()
            val json = JSONObject().put("xtemplate", 1).put("id", id).put("name", name).put("kind", "page")
            if (recipe != null) json.put(RECIPE, recipe)
            json.put("items", JSONArray().put(JSONObject().put("type", "image").put("src", src).put("fit", "cover")))
            val out = temp("front")
            TemplatePackage.write(out, json.toString(1), listOf(src to file) + more)
            return PageStyle(pageColor = paper, template = TemplateLibrary.keep(out).key)
        }

        fun high(width: Int) = (width * pageMm.second / pageMm.first).roundToInt()
        try {
            val pictured = front.design == FrontDesign.PHOTO
            val photo = front.photo.takeIf { pictured }?.let { CoverMaker.shrink(it, temp("photo"), PHOTO_SIDE) ?: it }
            val own = front.copy(name = front.name.trim(), year = front.year.trim(), title = if (pictured) front.title.trim() else "", photo = photo)
            val ground = CoverPainter.liningGround(front.color.toArgb())
            val lining = page(
                FrontPages.LINING, "Lining", CoverPainter.lining(front.motif, front.color.toArgb(), LINING_WIDTH, high(LINING_WIDTH)), sharp = true, Rgba.fromArgb(ground), recipe = null,
            )
            val first = page(
                FrontPages.PAGE, "First page", FrontPainter.picture(own, words(context), WIDTH, high(WIDTH)), sharp = !pictured, front.design.paper,
                own.write(), listOfNotNull(photo?.let { PHOTO to it }),
            )
            return FrontPages.Dress(lining, first)
        } finally {
            temps.forEach { it.delete() }
        }
    }

    /** What the first page of [doc] was made of, its photo put in the cache; null without one made in the app. IO. */
    fun read(context: Context, doc: Document): FrontPage? = runCatching {
        val page = FrontPages.of(doc) { TemplateLibrary.template(doc, it)?.id }.page ?: return null
        val key = page.style.template ?: return null
        val pkg = doc.templatePackages[key] ?: TemplateLibrary.entry(key)?.file ?: return null
        val recipe = JSONObject(TemplatePackage.readJson(pkg)).optString(RECIPE)
        val photo = File(File(CoverMaker.folder(context), TemplateLibrary.keyOf(pkg)).apply { mkdirs() }, "photo")
        FrontPage.read(recipe, photo.takeIf { it.length() > 0 || TemplatePackage.extract(pkg, PHOTO, it) })
    }.getOrNull()
}
