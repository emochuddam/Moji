package io.github.emochuddam.debloater

import org.junit.Assert.*
import org.junit.Test

class SafetyTest {
    private val rule = Safety.rules.first()

    @Test fun matchingReferencePackageIsRecognized() {
        assertEquals(rule, Safety.candidate(rule.id, rule.path, true, "vivo", "I2221"))
    }

    @Test fun unknownOrModifiedPackageIsExcluded() {
        assertNull(Safety.candidate("com.android.systemui", rule.path, true, "vivo", "I2221"))
        assertNull(Safety.candidate(rule.id + ";reboot", rule.path, true, "vivo", "I2221"))
        assertNull(Safety.candidate(rule.id, "/data/app/base.apk", true, "vivo", "I2221"))
        assertNull(Safety.candidate(rule.id, rule.path, false, "vivo", "I2221"))
        assertNull(Safety.candidate(rule.id, rule.path, true, "vivo", "other"))
        assertNull(Safety.candidate(rule.id, rule.path, true, "Samsung", "I2221"))
    }

    @Test fun optionalVivoAppsAreMediumRiskAndRequireTheExactReferencePath() {
        val additions = setOf("com.vivo.calculator", "com.vivo.compass", "com.vivo.feedback", "com.vivo.game",
            "com.android.bbkmusic", "com.android.VideoPlayer", "com.vivo.videoeditor", "com.vivo.weather")
        val candidates = Safety.rules.filter { it.id in additions }
        assertEquals(additions, candidates.map { it.id }.toSet())
        for (candidate in candidates) {
            assertTrue(candidate.medium)
            assertEquals(candidate, Safety.candidate(candidate.id, candidate.path, true, "vivo", "I2221"))
            assertNull(Safety.candidate(candidate.id, candidate.path, true, "vivo", "other"))
            assertNull(Safety.candidate(candidate.id, "/data/app/base.apk", true, "vivo", "I2221"))
            assertNull(Safety.candidate(candidate.id, candidate.path, false, "vivo", "I2221"))
        }
    }

    @Test fun packageParserKeepsEqualSignsInApkPath() {
        assertEquals(mapOf("app.example" to "/data/app/~~abc==/base.apk"),
            Safety.paths("Error: permission denied\npackage:/data/app/~~abc==/base.apk=app.example\nunknown"))
        assertEquals(setOf("app.example"), Safety.ids("package:app.example\nError: permission denied"))
    }
}
