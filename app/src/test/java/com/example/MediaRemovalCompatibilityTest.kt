package com.example

import com.example.util.MediaMutationSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaRemovalCompatibilityTest {
    @Test fun removedVisualWithNoRowDoesNotRescanButStaleRowDoes() {
        val paths = listOf("gone.jpg", "stale.png", "movie.mp4", "song.mp3", "gone.jpg")
        val actual = MediaMutationSync.removalScanPaths(
            paths, { !it.endsWith(".mp3") }, { listOf(it, "canonical/$it") },
            { setOf("canonical/stale.png") }
        )
        assertEquals(listOf("stale.png", "song.mp3"), actual)
    }

    @Test fun unavailableQueryKeepsFallback() {
        val paths = listOf("a.jpg", "b.mp4")
        assertEquals(paths, MediaMutationSync.removalScanPaths(paths, { true }, { listOf(it) }, { null }))
        assertEquals(paths, MediaMutationSync.removalScanPaths(paths, { true }, { listOf(it) }, { error("provider unavailable") }))
    }

    @Test fun ambiguousPathAndRecreatedFileKeepFallback() {
        var recreated = false
        val actual = MediaMutationSync.removalScanPaths(
            listOf("alias.jpg", "recreated.jpg", "gone.jpg"),
            { it != "recreated.jpg" || !recreated },
            { if (it == "alias.jpg") error("invalid canonical path") else listOf(it) },
            { recreated = true; emptySet() }
        )
        assertEquals(listOf("alias.jpg", "recreated.jpg"), actual)
    }

    @Test fun queriesAreBoundedAndNonVisualPathsAreUnchanged() {
        val paths = (1..300).map { "$it.jpg" } + "package.apk"
        val sizes = mutableListOf<Int>()
        val actual = MediaMutationSync.removalScanPaths(
            paths, { it.endsWith(".jpg") }, { listOf(it, "canonical/$it") },
            { sizes.add(it.size); emptySet() }
        )
        assertEquals(listOf("package.apk"), actual)
        assertEquals(3, sizes.size)
        assertTrue(sizes.all { it <= 256 })
    }
}
