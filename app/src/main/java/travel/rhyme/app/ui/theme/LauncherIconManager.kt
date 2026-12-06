package travel.rhyme.app.ui.theme

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import travel.rhyme.app.model.RelaxThemePreset

object LauncherIconManager {

    private fun isAliasCurrentlyEnabled(
        pm: PackageManager,
        pkg: String,
        preset: RelaxThemePreset
    ): Boolean {
        val component = ComponentName(pkg, preset.launcherAliasClassName)
        return when (pm.getComponentEnabledSetting(component)) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> preset == RelaxThemePreset.RELAX_SKY
            else -> false
        }
    }

    /**
     * Synchronizes the active Android Home Screen launcher icon alias to match [targetPreset].
     * Called when leaving foreground (`MainActivity.onStop`) so switching palettes mid-session
     * never causes the Android launcher/task manager to abruptly finish the open Activity.
     */
    fun syncLauncherIcon(context: Context, targetPreset: RelaxThemePreset) {
        val appContext = context.applicationContext
        val pm = appContext.packageManager
        val pkg = appContext.packageName

        runCatching {
            val enabledPresets = RelaxThemePreset.entries.filter {
                isAliasCurrentlyEnabled(pm, pkg, it)
            }
            if (enabledPresets.size == 1 && enabledPresets.first() == targetPreset) {
                return
            }

            // Enable the target alias first so a launcher icon always remains active
            val targetComponent = ComponentName(pkg, targetPreset.launcherAliasClassName)
            pm.setComponentEnabledSetting(
                targetComponent,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )

            // Disable all other launcher aliases
            for (preset in RelaxThemePreset.entries) {
                if (preset != targetPreset && isAliasCurrentlyEnabled(pm, pkg, preset)) {
                    pm.setComponentEnabledSetting(
                        ComponentName(pkg, preset.launcherAliasClassName),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP
                    )
                }
            }
        }
    }
}
