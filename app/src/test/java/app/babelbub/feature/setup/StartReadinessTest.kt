package app.babelbub.feature.setup

import app.babelbub.provider.Requirement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StartReadinessTest {

    @Test
    fun notLoadedIsLoading() {
        assertEquals(StartBlocker.Loading, startBlocker(false, false, Requirement.ApiKey))
        assertEquals(StartBlocker.Loading, startBlocker(false, true, null))
    }

    @Test
    fun missingOverlayWinsOverProviderRequirement() {
        assertEquals(StartBlocker.OverlayPermission, startBlocker(true, false, Requirement.ApiKey))
        assertEquals(StartBlocker.OverlayPermission, startBlocker(true, false, Requirement.LanguagePack("fr")))
    }

    @Test
    fun providerRequirementIsReported() {
        assertEquals(StartBlocker.Provider(Requirement.Model), startBlocker(true, true, Requirement.Model))
        assertEquals(
            StartBlocker.Provider(Requirement.LanguagePack("de")),
            startBlocker(true, true, Requirement.LanguagePack("de")),
        )
    }

    @Test
    fun readyWhenNothingIsMissing() {
        assertNull(startBlocker(true, true, null))
    }
}
