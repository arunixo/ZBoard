package app.zenithboard.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import app.zenithboard.R
import app.zenithboard.settings.LauncherIconVisibility

/**
 * Switches the launcher icon by enabling one [android.app.activity-alias] and disabling
 * the rest. The enable happens before the disable, so the launcher always has exactly
 * one valid entry and never drops the app.
 */
object LauncherIconPicker {

    /** A launcher variant: its activity-alias class suffix and a preview drawable. */
    data class Variant(val aliasSuffix: String, val label: String, val preview: Int)

    /** The default alias, enabled by the manifest. */
    const val DEFAULT_ALIAS = ".LauncherComet"

    val VARIANTS: List<Variant> =
        listOf(
            Variant(".LauncherComet", "Comet", R.drawable.ic_art_comet),
            Variant(".LauncherAurora", "Aurora", R.drawable.ic_art_aurora),
            Variant(".LauncherSummit", "Summit", R.drawable.ic_art_summit),
            Variant(".LauncherCrown", "Crown", R.drawable.ic_art_crown),
            Variant(".LauncherFeather", "Feather", R.drawable.ic_art_feather),
            Variant(".LauncherSunrise", "Sunrise", R.drawable.ic_art_sunrise),
        )

    /** The alias currently enabled, per the package manager. */
    fun current(context: Context): String =
        VARIANTS
            .firstOrNull { variant -> enabled(context, variant.aliasSuffix) }?.aliasSuffix ?: DEFAULT_ALIAS

    fun apply(
        context: Context,
        targetAlias: String,
    ) {
        // Hidden by "Show in app list": keep every alias off, remember the choice
        // so showing the icon again restores it.
        if (!LauncherIconVisibility.isVisible(context)) {
            LauncherIconVisibility.rememberAlias(context, targetAlias)
            return
        }
        val current = current(context)
        if (targetAlias == current) return
        val pm = context.packageManager
        // Enable the new entry before dropping the old one, so the launcher always has
        // exactly one valid icon; and never let the switch itself crash the app.
        runCatching {
            pm.setComponentEnabledSetting(
                ComponentName(context, "app.zenithboard$targetAlias"),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
            pm.setComponentEnabledSetting(
                ComponentName(context, "app.zenithboard$current"),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
    }

    private fun enabled(
        context: Context,
        aliasSuffix: String,
    ): Boolean =
        context.packageManager.getComponentEnabledSetting(ComponentName(context, "app.zenithboard$aliasSuffix")) ==
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
}
