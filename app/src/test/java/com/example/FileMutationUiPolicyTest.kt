package com.example

import com.example.util.FileMutationUiPolicy
import org.junit.Assert.*
import org.junit.Test

class FileMutationUiPolicyTest {
    @Test fun removesOnlyExactPathsAndDescendants() {
        val removed = setOf("/storage/photos", "/storage/file.txt")
        assertTrue(FileMutationUiPolicy.isRemoved("/storage/photos", removed))
        assertTrue(FileMutationUiPolicy.isRemoved("/storage/photos/sub/a.jpg", removed))
        assertTrue(FileMutationUiPolicy.isRemoved("/storage/file.txt", removed))
        assertFalse(FileMutationUiPolicy.isRemoved("/storage/photos-old/a.jpg", removed))
        assertFalse(FileMutationUiPolicy.isRemoved("/storage/other", removed))
        assertFalse(FileMutationUiPolicy.isRemoved("/storage/photos", emptySet()))
    }

    @Test fun mutationRefreshKeepsLoadedDepthButNavigationStartsAtDefault() {
        assertEquals(900, FileMutationUiPolicy.refreshPageSize(300, 900, true))
        assertEquals(300, FileMutationUiPolicy.refreshPageSize(300, 900, false))
        assertEquals(300, FileMutationUiPolicy.refreshPageSize(300, 25, true))
    }
}
