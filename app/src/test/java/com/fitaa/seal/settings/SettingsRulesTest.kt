package com.fitaa.seal.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsRulesTest {
    @Test fun aGoodPinChangeIsAccepted() {
        assertNull(PinChange.validate("1234", "5678", "5678"))
        assertNull(PinChange.validate("1234", "123456", "123456"))
    }

    @Test fun badPinChangesAreRefused() {
        assertNotNull(PinChange.validate("", "5678", "5678"))
        assertNotNull(PinChange.validate("1234", "567", "567"))
        assertNotNull(PinChange.validate("1234", "1234567", "1234567"))
        assertNotNull(PinChange.validate("1234", "56a8", "56a8"))
        assertNotNull(PinChange.validate("1234", "5678", "5679"))
        assertNotNull(PinChange.validate("1234", "1234", "1234"))
    }

    @Test fun tillNumberNeedsFiveToTenDigits() {
        assertNull(ProfileEdit.validateTill("12345"))
        assertNull(ProfileEdit.validateTill("1234567890"))
        assertNotNull(ProfileEdit.validateTill("1234"))
        assertNotNull(ProfileEdit.validateTill("12345678901"))
        assertNotNull(ProfileEdit.validateTill("12a45"))
    }

    @Test fun namesAreTidiedOrDropped() {
        assertEquals("My Shop", ProfileEdit.cleanName("  My    Shop "))
        assertNull(ProfileEdit.cleanName("   "))
        assertEquals(40, ProfileEdit.cleanName("x".repeat(60))!!.length)
    }
}
