package com.liuzhihang.agentnotes

import org.junit.Assert.assertEquals
import org.junit.Test

class GuideTest {
    @Test fun firstInstallAndLegacyProjectsUseDifferentIntroductions() {
        for (notify in listOf(true, false)) {
            assertEquals(GuideVisit.WELCOME, guideVisit(null, "0.4.2", notify, Notebook()))
            for (existing in listOf(
                Notebook(notes = listOf(Note(1, "sample.kt"))),
                Notebook(nextId = 2),
                Notebook(includeCode = false),
            )) {
                assertEquals(if (notify) GuideVisit.UPDATE else GuideVisit.SILENT,
                    guideVisit(null, "0.4.2", notify, existing))
            }
        }
    }

    @Test fun repeatAndDowngradeDoNotReplaceTheHighestVersion() {
        assertEquals(GuideVisit.SKIP, guideVisit("0.4.2", "0.4.2", true, null))
        assertEquals(GuideVisit.SKIP, guideVisit("0.4.10", "0.4.2", true, null))
    }

    @Test fun mutedUpgradesStillAdvanceTheRecordedVersion() {
        assertEquals(GuideVisit.UPDATE, guideVisit("0.4.2", "0.4.10", true, null))
        assertEquals(GuideVisit.SILENT, guideVisit("0.4.2", "0.4.10", false, null))
    }
}
