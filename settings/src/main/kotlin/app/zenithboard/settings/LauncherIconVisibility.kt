package app.zenithboard.settings

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * The launcher-icon switch behind the "Show in app list" preference — Gboard's
 * *App icon* setting. The app's only launcher entries are the activity-aliases
 * declared in the manifest: hiding disables the enabled alias, showing restores
 * the last one. Lives in the settings module so the settings screen can apply it
 * on the spot; the icon picker in the app module reads [isVisible] to stay in
 * step while the icon is hidden.
 */
object LauncherIconVisibility {

    /** The activity-alias suffixes that may carry the launcher filter. */
    private val ALIASES =
        listOf(
            ".LauncherComet",
            ".LauncherAurora",
            ".LauncherSummit",
            ".LauncherCrown",
            ".LauncherFeather",
            ".LauncherSunrise",
        )

    private const val PREFS = "launcher_icon"
    private const val KEY_VISIBLE = "visible"
    private const val KEY_LAST = "last_alias"

    /** Whether the launcher icon is currently shown (default: shown). */
    fun isVisible(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_VISIBLE, true)

    /** Shows or hides the launcher icon; applies the component change immediately. */
    fun setVisible(context: Context, visible: Boolean) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_VISIBLE, true) == visible) return
        val pm = context.packageManager
        runCatching {
            if (visible) {
                val alias = prefs.getString(KEY_LAST, null) ?: ALIASES.first()
                pm.setComponentEnabledSetting(
                    ComponentName(context, context.packageName + alias),
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP,
                )
                prefs.edit().putBoolean(KEY_VISIBLE, true).apply()
            } else {
                val current =
                    ALIASES.firstOrNull { alias ->
                        pm.getComponentEnabledSetting(ComponentName(context, context.packageName + alias)) ==
                            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    } ?: ALIASES.first()
                pm.setComponentEnabledSetting(
                    ComponentName(context, context.packageName + current),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
                prefs.edit().putString(KEY_LAST, current).putBoolean(KEY_VISIBLE, false).apply()
            }
        }
    }

    /** Records the icon to restore when the icon is shown again (used while hidden). */
    fun rememberAlias(context: Context, alias: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_LAST, alias).apply()
    }
}
