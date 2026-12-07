package travel.rhyme.app.ui.theme

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import travel.rhyme.app.MainActivity
import travel.rhyme.app.model.RelaxThemePreset

object LauncherIconManager {

    private const val PINNED_SHORTCUT_ID = "relax_themed_home_icon"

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
     * Updates any existing pinned Home Screen shortcut & dynamic shortcut to match [preset] immediately.
     */
    fun refreshDynamicAndPinnedShortcuts(context: Context, preset: RelaxThemePreset) {
        runCatching {
            val shortcut = buildThemedShortcutInfo(context, preset)
            ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
            val pinned = ShortcutManagerCompat.getShortcuts(context, ShortcutManagerCompat.FLAG_MATCH_PINNED)
            if (pinned.any { it.id == PINNED_SHORTCUT_ID }) {
                ShortcutManagerCompat.updateShortcuts(context, listOf(shortcut))
            }
        }
    }

    /**
     * Prompts the Android launcher to pin a Home Screen icon that updates live whenever themes change,
     * even on OEM launchers that aggressively cache App Drawer icons until backgrounding.
     */
    fun requestPinThemedShortcut(context: Context, preset: RelaxThemePreset): Boolean {
        return runCatching {
            if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false
            val shortcut = buildThemedShortcutInfo(context, preset)
            ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
        }.getOrDefault(false)
    }

    private fun buildThemedShortcutInfo(context: Context, preset: RelaxThemePreset): ShortcutInfoCompat {
        val bmp = BitmapFactory.decodeResource(context.resources, preset.appIconRes)
        val icon = if (bmp != null) {
            IconCompat.createWithBitmap(bmp)
        } else {
            IconCompat.createWithResource(context, preset.appIconRes)
        }
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return ShortcutInfoCompat.Builder(context, PINNED_SHORTCUT_ID)
            .setShortLabel("Relax")
            .setLongLabel("Relax · ${preset.displayName}")
            .setIcon(icon)
            .setIntent(launchIntent)
            .build()
    }

    /**
     * Synchronizes the enabled `<activity-alias>` in the Apps Drawer for [targetPreset].
     *
     * Important OEM Launcher Fix (Samsung One UI Home, Xiaomi HyperOS, Pixel Launcher, ColorOS):
     * 1. While the user is actively tapping inside the app, we enable the new alias and disable old ones
     *    with `DONT_KILL_APP` so the running Activity is NEVER killed or flashed mid-tap.
     * 2. When the user exits to the Home Screen / Apps Drawer (`onApplyOnExit = true` in `MainActivity.onStop`),
     *    if the user changed the theme during this session (or if we flush the cache while backgrounded),
     *    we perform a clean `flags = 0` (`EXTRA_DONT_KILL_APP = false`) component toggle while the app is
     *    already in the background! That forces every Android OEM launcher to immediately invalidate its
     *    Apps Drawer `IconCache` and display the new icon with zero foreground app interruption!
     */
    fun syncLauncherIcon(
        context: Context,
        targetPreset: RelaxThemePreset,
        forceLauncherCacheFlush: Boolean = false,
        @Suppress("UNUSED_PARAMETER") currentActivity: Activity? = null
    ) {
        val appContext = context.applicationContext
        val pm = appContext.packageManager
        val pkg = appContext.packageName

        refreshDynamicAndPinnedShortcuts(appContext, targetPreset)

        runCatching {
            val prefs = appContext.getSharedPreferences("relax_icon_sync_prefs", Context.MODE_PRIVATE)
            val lastFlushedPreset = prefs.getString("last_flushed_preset", RelaxThemePreset.RELAX_SKY.name)
            val activePresets = RelaxThemePreset.entries.filter { isAliasActive(pm, pkg, it) }

            val targetComp = ComponentName(pkg, targetPreset.launcherAliasClassName)

            if (!forceLauncherCacheFlush) {
                // Safe in-foreground switch: update active alias with DONT_KILL_APP and mark pending flush for onStop
                if (activePresets.size == 1 && activePresets.first() == targetPreset) {
                    return
                }
                pm.setComponentEnabledSetting(
                    targetComp,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP
                )
                for (preset in RelaxThemePreset.entries) {
                    if (preset != targetPreset) {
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
                prefs.edit().putBoolean("pending_oem_flush", true).commit()
                return
            }

            // Background / explicit cache flush (called in onStop when leaving to Home Screen / Apps Drawer,
            // or when user taps "Apply & View on Home Screen"):
            val needsOemFlush = prefs.getBoolean("pending_oem_flush", false) ||
                lastFlushedPreset != targetPreset.name ||
                activePresets.size != 1 ||
                activePresets.firstOrNull() != targetPreset

            if (!needsOemFlush) return

            prefs.edit()
                .putBoolean("pending_oem_flush", false)
                .putString("last_flushed_preset", targetPreset.name)
                .commit()

            // Enable target alias first with DONT_KILL_APP
            pm.setComponentEnabledSetting(
                targetComp,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )

            // Disable all other aliases; on one disabled alias, pass flags = 0 so PackageManager broadcasts
            // ACTION_PACKAGE_CHANGED with EXTRA_DONT_KILL_APP = false, forcing One UI / HyperOS / Pixel Launcher
            // to flush its App Drawer icon cache immediately while the user is looking at their Home Screen!
            val others = RelaxThemePreset.entries.filter { it != targetPreset }
            others.forEachIndexed { index, preset ->
                val comp = ComponentName(pkg, preset.launcherAliasClassName)
                val isLast = index == others.lastIndex
                if (isLast) {
                    // Ensure state actually transitions so PackageManager emits the broadcast even if already disabled
                    if (pm.getComponentEnabledSetting(comp) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                        pm.setComponentEnabledSetting(
                            comp,
                            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                            PackageManager.DONT_KILL_APP
                        )
                    }
                    pm.setComponentEnabledSetting(
                        comp,
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        0
                    )
                } else if (pm.getComponentEnabledSetting(comp) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                    pm.setComponentEnabledSetting(
                        comp,
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP
                    )
                }
            }
        }
    }

    /**
     * Sends the user cleanly to their Home Screen and flushes the launcher icon cache so they
     * immediately see the newly themed icon on both Home Screen & Apps Drawer.
     */
    fun applyIconAndGoHome(activity: Activity, targetPreset: RelaxThemePreset) {
        val appContext = activity.applicationContext
        val prefs = appContext.getSharedPreferences("relax_icon_sync_prefs", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("pending_oem_flush", true).commit()
        refreshDynamicAndPinnedShortcuts(appContext, targetPreset)
        runCatching {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            activity.startActivity(homeIntent)
        }
    }
}
