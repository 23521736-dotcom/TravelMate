package com.example.travelmate.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import com.example.travelmate.util.ImageCompressor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class ImageOrientationTest {
    @Test fun cameraExifRotationIsAppliedBeforeUpload() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File.createTempFile("qa_orientation_", ".jpg", context.cacheDir)
        try {
            val source = Bitmap.createBitmap(120, 60, Bitmap.Config.ARGB_8888)
            file.outputStream().use { source.compress(Bitmap.CompressFormat.JPEG, 90, it) }; source.recycle()
            ExifInterface(file.absolutePath).apply { setAttribute(ExifInterface.TAG_ORIENTATION, "6"); saveAttributes() }
            val result = ImageCompressor.compressImageUri(context, Uri.fromFile(file))!!
            val bitmap = BitmapFactory.decodeByteArray(result, 0, result.size)
            assertEquals(60, bitmap.width); assertEquals(120, bitmap.height)
            bitmap.recycle()
        } finally { file.delete() }
    }
}
