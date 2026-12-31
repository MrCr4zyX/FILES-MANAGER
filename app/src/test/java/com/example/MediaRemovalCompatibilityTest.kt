package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.util.MediaMutationSync
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MediaRemovalCompatibilityTest {
    @Test fun privateTrashImagesAreNotPublicMedia() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val image = File(File(context.filesDir, ".tepsach_trash"), "rollback-fixture.jpg")
        assertFalse(MediaMutationSync.isPublicMediaPath(context, image))
        assertTrue(MediaMutationSync.capture(context, image).isEmpty())
    }
}
