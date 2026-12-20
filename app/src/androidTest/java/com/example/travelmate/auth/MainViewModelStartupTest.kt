package com.example.travelmate.auth

import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.travelmate.data.local.PreferenceDataStore
import com.example.travelmate.domain.model.User
import com.example.travelmate.domain.repository.AuthRepository
import com.example.travelmate.ui.viewmodel.MainViewModel
import com.google.firebase.firestore.FirebaseFirestoreException
import java.lang.reflect.Proxy
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises the startup failure without reading or changing a Firebase account. */
@RunWith(AndroidJUnit4::class)
class MainViewModelStartupTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    private fun permissionDenied() = FirebaseFirestoreException(
        "Missing or insufficient permissions.", FirebaseFirestoreException.Code.PERMISSION_DENIED
    )

    private fun repository(users: MutableStateFlow<User?>, remote: (String) -> Flow<User?>): AuthRepository =
        Proxy.newProxyInstance(AuthRepository::class.java.classLoader, arrayOf(AuthRepository::class.java)) { _, method, args ->
            when (method.name) {
                "observeUser" -> users
                "listenToUserRealtime" -> remote(args!![0] as String)
                else -> error("Unexpected repository call: ${method.name}")
            }
        } as AuthRepository

    private fun create(repository: AuthRepository): MainViewModel {
        lateinit var model: MainViewModel
        instrumentation.runOnMainSync {
            model = MainViewModel(PreferenceDataStore(instrumentation.targetContext.applicationContext), repository)
        }
        return model
    }

    private fun awaitUser(model: MainViewModel, uid: String?): User? = runBlocking {
        withTimeout(5_000) { model.currentUser.first { it?.uid == uid } }
    }

    @Test fun deniedProfileDoesNotCrashAndAccountChangesStillWork() {
        val cached = User(uid = "cached-test-user", fullName = "Cached profile")
        val users = MutableStateFlow<User?>(cached)
        val model = create(repository(users) { flow { throw permissionDenied() } })
        try {
            assertEquals(cached, awaitUser(model, cached.uid))
            instrumentation.waitForIdleSync()
            val next = User(uid = "next-test-user", fullName = "Next account")
            instrumentation.runOnMainSync { users.value = next }
            assertEquals(next, awaitUser(model, next.uid))
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync { users.value = null }
            assertNull(awaitUser(model, null))
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
        }
    }

    @Test fun laterPermissionFailurePreservesLastSuccessfulProfile() {
        val cached = User(uid = "profile-test-user", fullName = "Old name")
        val updated = cached.copy(fullName = "Updated name", isBlocked = true)
        val model = create(repository(MutableStateFlow(cached)) {
            flow { emit(updated); throw permissionDenied() }
        })
        try {
            runBlocking { withTimeout(5_000) { model.currentUser.first { it == updated } } }
            instrumentation.waitForIdleSync()
            assertEquals(updated, model.currentUser.value)
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
        }
    }
}
