package travel.rhyme.app.ui.theme

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import travel.rhyme.app.model.RelaxThemePreset

object LauncherIconManager {

    fun isAliasActive(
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
     * Immediately updates the enabled `<activity-alias>` so the Android Apps Screen & Home Screen
     * display the launcher icon matching [targetPreset].
     */
    fun syncLauncherIcon(context: Context, targetPreset: RelaxThemePreset) {
        val appContext = context.applicationContext
        val pm = appContext.packageManager
        val pkg = appContext.packageName

        runCatching {
            val activePresets = RelaxThemePreset.entries.filter { isAliasActive(pm, pkg, it) }
            if (activePresets.size == 1 && activePresets.first() == targetPreset) {
                return
            }

            // 1. Explicitly enable the target launcher alias first so the app always has an active launcher entry
            val targetComp = ComponentName(pkg, targetPreset.launcherAliasClassName)
            if (pm.getComponentEnabledSetting(targetComp) != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                pm.setComponentEnabledSetting(
                    targetComp,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP
                )
            }

            // 2. Explicitly disable all 6 other aliases (never rely on DEFAULT state)
            for (preset in RelaxThemePreset.entries) {
                if (preset == targetPreset) continue
                val comp = ComponentName(pkg, preset.launcherAliasClassName)
                if (pm.getComponentEnabledSetting(comp) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                    pm.setComponentEnabledSetting(
                        comp,
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP
                    )
                }
            }
        }
    }
}
