package travel.rhyme.app.ui.theme

import android.app.Activity
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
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
     * Updates the enabled `<activity-alias>` for [targetPreset].
     *
     * Crucial Android OEM Launcher behavior (Samsung One UI Home, Xiaomi HyperOS, Pixel Launcher):
     * Passing `DONT_KILL_APP` sets `EXTRA_DONT_KILL_APP = true` on `ACTION_PACKAGE_CHANGED`, which
     * causes One UI Home & HyperOS to skip invalidating their App Drawer `IconCache`.
     * When [forceLauncherCacheFlush] is true (user explicitly changed theme in Settings/Themes),
     * we enable the new alias first, schedule a fast relaunch onto the new alias component, and
     * disable the old alias with `flags = 0` (`EXTRA_DONT_KILL_APP = false`) so every Android
     * launcher flushes its icon cache and updates the Apps Screen icon immediately!
     */
    fun syncLauncherIcon(
        context: Context,
        targetPreset: RelaxThemePreset,
        forceLauncherCacheFlush: Boolean = false,
        currentActivity: Activity? = null
    ) {
        val appContext = context.applicationContext
        val pm = appContext.packageManager
        val pkg = appContext.packageName

        runCatching {
            val activePresets = RelaxThemePreset.entries.filter { isAliasActive(pm, pkg, it) }
            if (activePresets.size == 1 && activePresets.first() == targetPreset) {
                return
            }

            val targetComp = ComponentName(pkg, targetPreset.launcherAliasClassName)

            // 1. Enable the new alias first (with DONT_KILL_APP so our code finishes disabling old ones)
            pm.setComponentEnabledSetting(
                targetComp,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )

            // 2. Disable all other aliases.
            //    On the very last old alias disabled, pass `0` when forceLauncherCacheFlush=true so
            //    PackageManager broadcasts EXTRA_DONT_KILL_APP=false and forces One UI / Pixel / HyperOS
            //    to redraw the App Drawer icon immediately.
            val othersToDisable = RelaxThemePreset.entries.filter { preset ->
                preset != targetPreset &&
                    pm.getComponentEnabledSetting(ComponentName(pkg, preset.launcherAliasClassName)) !=
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }

            if (forceLauncherCacheFlush && othersToDisable.isNotEmpty()) {
                // Schedule a clean relaunch onto the newly enabled alias component in 350ms
                runCatching {
                    val relaunchIntent = Intent(Intent.ACTION_MAIN).apply {
                        addCategory(Intent.CATEGORY_LAUNCHER)
                        component = targetComp
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    }
                    val pi = PendingIntent.getActivity(
                        appContext,
                        9912,
                        relaunchIntent,
                        PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    val am = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                    am?.set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + 380L, pi)
                }
            }

            othersToDisable.forEachIndexed { index, preset ->
                val comp = ComponentName(pkg, preset.launcherAliasClassName)
                val isLast = index == othersToDisable.lastIndex
                val flags = if (forceLauncherCacheFlush && isLast) {
                    0
                } else {
                    PackageManager.DONT_KILL_APP
                }
                pm.setComponentEnabledSetting(
                    comp,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    flags
                )
            }

            if (forceLauncherCacheFlush) {
                currentActivity?.recreate()
            }
        }
    }
}
