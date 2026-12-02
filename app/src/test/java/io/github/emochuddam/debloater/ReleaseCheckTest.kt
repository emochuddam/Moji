package io.github.emochuddam.debloater

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseCheckTest {
    @Test fun previewAndStableTagsStayOnTheirChannels() {
        assertTrue(releaseTagMatches("0.1.2", "0.1.2", preview = true))
        assertTrue(releaseTagMatches("v0.1.2-beta.1", "0.1.2-beta.1", preview = true))
        assertTrue(releaseTagMatches("v0.1.2", "0.1.2", preview = false))
        assertFalse(releaseTagMatches("0.1.2", "0.1.2", preview = false))
        assertFalse(releaseTagMatches("v0.1.2", "0.1.2", preview = true))
        assertFalse(releaseTagMatches("0.1.2", "0.1.3", preview = true))
        assertFalse(releaseTagMatches("0.1.2/other", "0.1.2/other", preview = true))
    }
}
