package com.fitaa.seal.health

/** A description of an Android intent, so the choices can be unit-tested without Android. */
data class IntentSpec(
    val action: String? = null,
    val packageName: String? = null,
    val className: String? = null,
    val dataUri: String? = null,
    val extras: Map<String, String> = emptyMap()
)

enum class GuideStep(val title: String, val help: String) {
    BATTERY("Battery: No restrictions", "Set Seal's battery saver to No restrictions so the phone does not put it to sleep."),
    AUTOSTART("Autostart: on", "Turn Autostart on for Seal. Without it the phone will not restart the listener after a reboot."),
    POPUP("Pop-up windows in background: allow", "Allow Display pop-up windows while running in the background."),
    LOCK("Lock Seal in recent apps", "Open recent apps, long-press the Seal card and tap the lock icon, if your phone has one.")
}

object GuideSpecs {
    private fun appDetails(pkg: String) = IntentSpec(
        action = "android.settings.APPLICATION_DETAILS_SETTINGS",
        dataUri = "package:$pkg"
    )

    /** Tried in order. The last one is always Seal's own app details page. LOCK has no screen to open. */
    fun candidates(step: GuideStep, appPackage: String, appLabel: String): List<IntentSpec> = when (step) {
        GuideStep.BATTERY -> listOf(
            IntentSpec(
                packageName = "com.miui.powerkeeper",
                className = "com.miui.powerkeeper.ui.HiddenAppsConfigActivity",
                extras = mapOf("package_name" to appPackage, "package_label" to appLabel)
            ),
            IntentSpec(action = "android.settings.IGNORE_BATTERY_OPTIMIZATION_SETTINGS"),
            appDetails(appPackage)
        )
        GuideStep.AUTOSTART -> listOf(
            IntentSpec(
                packageName = "com.miui.securitycenter",
                className = "com.miui.permcenter.autostart.AutoStartManagementActivity"
            ),
            appDetails(appPackage)
        )
        GuideStep.POPUP -> listOf(
            IntentSpec(
                action = "miui.intent.action.APP_PERM_EDITOR",
                packageName = "com.miui.securitycenter",
                className = "com.miui.permcenter.permissions.PermissionsEditorActivity",
                extras = mapOf("extra_pkgname" to appPackage)
            ),
            appDetails(appPackage)
        )
        GuideStep.LOCK -> emptyList()
    }
}
