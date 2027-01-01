package com.example

import com.example.ui.fileSelectionLongPressTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

class FileSelectionTimingTest {
    @Test fun regularSystemTimeoutIs300Millis() {
        assertEquals(300L, fileSelectionLongPressTimeout(500L))
        assertEquals(300L, fileSelectionLongPressTimeout(400L))
    }

    @Test fun preservesFasterAndAccessibilityTimeouts() {
        assertEquals(250L, fileSelectionLongPressTimeout(250L))
        assertEquals(1000L, fileSelectionLongPressTimeout(1000L))
        assertEquals(1500L, fileSelectionLongPressTimeout(1500L))
    }
}
