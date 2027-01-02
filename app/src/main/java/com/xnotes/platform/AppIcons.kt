package com.xnotes.platform

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.xnotes.R
import java.util.concurrent.Executors

/** A launcher icon the app ships, in the order they are shown to pick from: its activity alias and its adaptive icon. */
enum class AppIcon(val alias: String, @param:DrawableRes val icon: Int, @param:StringRes val label: Int) {
    WHITE("com.xnotes.MainActivity", R.mipmap.ic_launcher, R.string.icon_white),
    CREAM("com.xnotes.IconCream", R.mipmap.ic_launcher_cream, R.string.icon_cream),
    ROSE("com.xnotes.IconRose", R.mipmap.ic_launcher_rose, R.string.icon_rose),
    LAVENDER("com.xnotes.IconLavender", R.mipmap.ic_launcher_lavender, R.string.icon_lavender),
    SEA("com.xnotes.IconSea", R.mipmap.ic_launcher_sea, R.string.icon_sea),
    FOREST("com.xnotes.IconForest", R.mipmap.ic_launcher_forest, R.string.icon_forest),
    NIGHT("com.xnotes.IconNight", R.mipmap.ic_launcher_night, R.string.icon_night),
    BLACK("com.xnotes.IconBlack", R.mipmap.ic_launcher_black, R.string.icon_black),
}

/** Which launcher icon shows. Exactly one alias is enabled; the system keeps that across updates. */
object AppIcons {
    // One at a time, so quick taps cannot interleave and leave every alias off.
    private val worker = Executors.newSingleThreadExecutor()

    // Aliases of icons no longer offered, kept so a launcher entry using one stays; each draws as the icon it maps to.
    internal val retired = mapOf(
        "com.xnotes.IconCreamRose" to AppIcon.BLACK,
        "com.xnotes.IconInkTile" to AppIcon.ROSE,
        "com.xnotes.IconGraphite" to AppIcon.BLACK,
        "com.xnotes.IconSumi" to AppIcon.CREAM,
        "com.xnotes.IconPow" to AppIcon.ROSE,
        "com.xnotes.IconMarbling" to AppIcon.SEA,
        "com.xnotes.IconClassic" to AppIcon.BLACK,
        "com.xnotes.IconLime" to AppIcon.WHITE,
        "com.xnotes.IconAqua" to AppIcon.WHITE,
        "com.xnotes.IconCreamTile" to AppIcon.ROSE,
    )

    /** The one found or picked last; only this app changes it. */
    @Volatile
    private var known: AppIcon? = null

    fun current(context: Context): AppIcon = known ?: (
        AppIcon.entries.firstOrNull { isOn(context, it.alias) }
            ?: retired.entries.firstOrNull { isOn(context, it.key) }?.value
            ?: AppIcon.WHITE
        ).also { known = it }

    /**
     * Show [icon], off the main thread: its alias goes on first, so the launcher always has one. Android closes a task
     * whose own alias goes off, so the app is called through the new one, and [settle] turns the others off once it was.
     */
    fun apply(context: Context, icon: AppIcon) {
        val app = context.applicationContext
        known = icon
        worker.execute {
            set(app, icon.alias, PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
            val call = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(ComponentName(app, icon.alias)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { app.startActivity(call) }.isFailure) keepOnly(app, icon)
        }
    }

    /** The app was called with [intent]: when that came through the picked icon's alias, the other icons go off. */
    fun settle(context: Context, intent: Intent) {
        val icon = known?.takeIf { it.alias == intent.component?.className } ?: return // a later pick is still on its way
        val app = context.applicationContext
        worker.execute { if (known == icon) keepOnly(app, icon) }
    }

    private fun keepOnly(app: Context, icon: AppIcon) =
        (AppIcon.entries.map { it.alias } + retired.keys).filter { it != icon.alias && isOn(app, it) }
            .forEach { set(app, it, PackageManager.COMPONENT_ENABLED_STATE_DISABLED) }

    private fun isOn(context: Context, alias: String): Boolean =
        when (runCatching { context.packageManager.getComponentEnabledSetting(ComponentName(context, alias)) }.getOrNull()) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> alias == AppIcon.WHITE.alias // the manifest enables it alone
            else -> false
        }

    private fun set(context: Context, alias: String, state: Int) {
        runCatching { context.packageManager.setComponentEnabledSetting(ComponentName(context, alias), state, PackageManager.DONT_KILL_APP) }
    }
}
