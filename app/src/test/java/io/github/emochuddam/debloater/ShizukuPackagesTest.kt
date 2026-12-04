package io.github.emochuddam.debloater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShizukuPackagesTest {
    @Test fun permitsScansAndAllowlistedOperations() {
        assertEquals(listOf("/system/bin/pm", "list", "packages", "-f", "-u", "--user", "10"),
            packageCommand("pm list packages -f -u --user 10"))
        assertEquals(listOf("/system/bin/am", "get-current-user"), packageCommand("am get-current-user"))
        assertEquals(listOf("/system/bin/pm", "disable-user", "--user", "0", "com.vivo.compass"),
            packageCommand("pm disable-user --user 0 com.vivo.compass"))
    }

    @Test fun rejectsUnknownPackagesAndCommands() {
        assertNull(packageCommand("pm disable-user --user 0 com.android.systemui"))
        assertNull(packageCommand("pm uninstall --user 0 com.vivo.compass"))
        assertNull(packageCommand("pm list packages --user -1"))
        assertNull(packageCommand("pm list packages --user 0;id"))
        assertNull(packageCommand("sh -c id"))
    }
}
