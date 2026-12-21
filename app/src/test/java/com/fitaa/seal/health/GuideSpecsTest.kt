package com.fitaa.seal.health

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideSpecsTest {
    private val pkg = "com.fitaa.seal"

    @Test fun everyOpenableStepEndsWithTheAppDetailsPage() {
        for (step in listOf(GuideStep.BATTERY, GuideStep.AUTOSTART, GuideStep.POPUP)) {
            val last = GuideSpecs.candidates(step, pkg, "Seal").last()
            assertEquals("$step", "android.settings.APPLICATION_DETAILS_SETTINGS", last.action)
            assertEquals("$step", "package:$pkg", last.dataUri)
        }
    }

    @Test fun lockStepHasNothingToOpen() {
        assertTrue(GuideSpecs.candidates(GuideStep.LOCK, pkg, "Seal").isEmpty())
    }

    @Test fun batteryTriesMoreThanOnePlaceBeforeTheFallback() {
        assertTrue(GuideSpecs.candidates(GuideStep.BATTERY, pkg, "Seal").size >= 3)
    }

    @Test fun phoneSpecificScreensCarryTheAppPackage() {
        val battery = GuideSpecs.candidates(GuideStep.BATTERY, pkg, "Seal").first()
        assertEquals(pkg, battery.extras["package_name"])
        assertEquals("Seal", battery.extras["package_label"])
        val popup = GuideSpecs.candidates(GuideStep.POPUP, pkg, "Seal").first()
        assertEquals(pkg, popup.extras["extra_pkgname"])
    }
}
