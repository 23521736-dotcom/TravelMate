package com.example.travelmate.domain

import com.example.travelmate.domain.model.User
import com.example.travelmate.domain.model.validatedSessionUser
import org.junit.Assert.*
import org.junit.Test

class UserSessionTest {
    private val cached = User(uid = "cached-account", fullName = "Cached profile")

    @Test fun matchingAuthenticatedAccountKeepsCachedProfileForOfflineUse() {
        assertSame(cached, validatedSessionUser(cached, cached.uid))
    }

    @Test fun cachedProfileDoesNotRestoreASignedOutSession() {
        assertNull(validatedSessionUser(cached, null))
        assertNull(validatedSessionUser(cached, ""))
    }

    @Test fun switchingAccountsDoesNotExposeThePreviousProfile() {
        assertNull(validatedSessionUser(cached, "another-account"))
    }

    @Test fun missingProfileIsNotInventedFromAnAuthenticatedId() {
        assertNull(validatedSessionUser(null, "account"))
    }
}
