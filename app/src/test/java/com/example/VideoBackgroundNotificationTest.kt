package com.example

import android.app.Notification
import android.content.Context
import android.widget.ImageButton
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioPlaybackController
import com.example.audio.AudioPlaybackState
import com.example.model.FileCategory
import com.example.model.FileItem
import com.example.service.AudioPlaybackService
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VideoBackgroundNotificationTest {

    @After
    fun tearDown() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        AudioPlaybackController.stopAndClear(context)
    }

    private fun fakeVideo(name: String): FileItem = FileItem(
        name = name,
        path = "/tmp/$name",
        isDirectory = false,
        sizeBytes = 1024L,
        lastModified = 1_700_000_000_000L,
        childCount = 0,
        extension = "mp4",
        mimeType = "video/mp4",
        category = FileCategory.VIDEO,
        isHidden = false,
        canRead = true,
        canWrite = true
    )

    @Test
    fun `background video notification contains prev, play-pause, next, and close controls`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val controller = Robolectric.buildService(AudioPlaybackService::class.java).create()
        val service = controller.get()
        try {
            val videoState = AudioPlaybackState(
                currentItem = fakeVideo("clip_01.mp4"),
                playlist = listOf(fakeVideo("clip_01.mp4"), fakeVideo("clip_02.mp4")),
                title = "clip_01",
                artist = "Video chạy nền",
                isPlaying = true,
                isPrepared = true,
                positionMs = 12_000,
                durationMs = 60_000
            )
            val method = AudioPlaybackService::class.java.getDeclaredMethod(
                "buildNotification",
                AudioPlaybackState::class.java,
                Float::class.javaPrimitiveType,
                android.graphics.Bitmap::class.java
            )
            method.isAccessible = true
            val notification = method.invoke(service, videoState, 0f, null) as Notification

            val compactView = notification.contentView.apply(context, null)
            assertEquals("clip_01", compactView.findViewById<TextView>(R.id.notif_title).text.toString())
            assertNotNull(compactView.findViewById<ImageButton>(R.id.notif_btn_prev))
            assertNotNull(compactView.findViewById<ImageButton>(R.id.notif_btn_play_pause))
            assertNotNull(compactView.findViewById<ImageButton>(R.id.notif_btn_next))
            assertNotNull(compactView.findViewById<ImageButton>(R.id.notif_btn_close))

            val expandedView = notification.bigContentView.apply(context, null)
            assertEquals("clip_01", expandedView.findViewById<TextView>(R.id.notif_title).text.toString())
            assertNotNull(expandedView.findViewById<ImageButton>(R.id.notif_btn_prev))
            assertNotNull(expandedView.findViewById<ImageButton>(R.id.notif_btn_play_pause))
            assertNotNull(expandedView.findViewById<ImageButton>(R.id.notif_btn_next))
            assertNotNull(expandedView.findViewById<ImageButton>(R.id.notif_btn_close))
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun `background video playlist supports next and previous wrapping`() {
        val next = AudioPlaybackState.resolveNextIndex(
            currentIndex = 0,
            playlistSize = 3,
            isShuffle = false,
            isLooping = false,
            isAutoCompletion = false,
            autoAdvance = true
        )
        assertEquals(1, next)

        val wrapNext = AudioPlaybackState.resolveNextIndex(
            currentIndex = 2,
            playlistSize = 3,
            isShuffle = false,
            isLooping = false,
            isAutoCompletion = false,
            autoAdvance = true
        )
        assertEquals(0, wrapNext)

        val wrapPrev = AudioPlaybackState.resolvePreviousIndex(
            currentIndex = 0,
            playlistSize = 3,
            isShuffle = false,
            isLooping = false
        )
        assertEquals(2, wrapPrev)
    }
}
