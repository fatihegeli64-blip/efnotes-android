package com.xnotes.platform

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.PowerManager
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

/** Which launcher icon shows. One alias is enabled, two between a pick and the app's leaving the screen; the system keeps that across updates. */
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
        picked(context)
            ?: AppIcon.entries.firstOrNull { isOn(context, it.alias) }
            ?: retired.entries.firstOrNull { isOn(context, it.key) }?.value
            ?: AppIcon.WHITE
        ).also { known = it }

    /**
     * Show [icon], off the main thread. Its alias goes on at once; the others wait for [left], as Android closes a task
     * whose own alias goes off, and the app would drop to the home screen from under the finger that picked.
     */
    fun apply(context: Context, icon: AppIcon) {
        val app = context.applicationContext
        known = icon
        worker.execute {
            notes(app).edit().putString(PICKED, icon.alias).commit() // before the alias, so a killed app still knows which one
            set(app, icon.alias, PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        }
    }

    /**
     * The app went off the screen for the home screen or another app: the icons not picked go off now, where closing the
     * task shows nowhere. Work that still runs for the user, a recording or an export, would end with it: [later] is called then.
     */
    fun left(context: Context, later: () -> Unit) {
        val app = context.applicationContext
        worker.execute {
            val icon = picked(app) ?: return@execute
            if (!app.getSystemService(PowerManager::class.java).isInteractive) return@execute // only the screen went off
            if (works(app)) return@execute later()
            // Never without an icon, whatever became of the pick's own alias: these notes may come from a backup.
            if (!isOn(app, icon.alias)) set(app, icon.alias, PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
            if (!isOn(app, icon.alias)) return@execute
            (AppIcon.entries.map { it.alias } + retired.keys).filter { it != icon.alias && isOn(app, it) }
                .forEach { set(app, it, PackageManager.COMPONENT_ENABLED_STATE_DISABLED) }
            notes(app).edit().remove(PICKED).commit()
        }
    }

    private fun notes(context: Context) = context.getSharedPreferences("app_icon", Context.MODE_PRIVATE)

    /** The icon picked while the one before it is still on. */
    private fun picked(context: Context): AppIcon? = notes(context).getString(PICKED, null)?.let { p -> AppIcon.entries.find { it.alias == p } }

    @Suppress("DEPRECATION") // of other apps it says nothing any more; of this one it does
    private fun works(context: Context): Boolean = runCatching {
        context.getSystemService(ActivityManager::class.java).getRunningServices(Int.MAX_VALUE).any { it.foreground && it.service.packageName == context.packageName }
    }.getOrDefault(false)

    private const val PICKED = "picked"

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
