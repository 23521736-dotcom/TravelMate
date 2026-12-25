package com.example.travelmate.data.local

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class AvatarUploadStoreTest {
    @Test fun keepsStagedBytesAndBaselineAcrossStoreInstancesAndScopesToAccount() {
        val uid = "avatar-qa-${UUID.randomUUID()}"
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = AvatarUploadStore(context)
        val bytes = byteArrayOf(1, 2, 3)
        store.stage(uid, "https://example.invalid/avatar.jpg", bytes)
        val restored = AvatarUploadStore(context)
        val draft = checkNotNull(restored.pending(uid))
        try {
            assertTrue(draft.previousUrl?.endsWith("avatar.jpg") == true)
            assertArrayEquals(bytes, restored.image(uid, draft.id))
            assertNull(restored.pending("$uid-other"))
            assertNull(restored.image(uid, "stale-id"))
            assertFalse(restored.remove(uid, draft.id, onlyConflict = true))
            assertThrows(IllegalStateException::class.java) { restored.stage(uid, null, bytes) }
            restored.markConflict(uid, draft)
            assertTrue(checkNotNull(AvatarUploadStore(context).pending(uid)).conflict)
            assertTrue(restored.remove(uid, draft.id, onlyConflict = true))
            assertNull(store.pending(uid))
        } finally {
            restored.remove(uid, draft.id)
        }
    }
}
