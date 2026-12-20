package com.example.travelmate.domain.model

/** A cached profile belongs to a session only while that same account is authenticated. */
fun validatedSessionUser(cachedUser: User?, authenticatedUid: String?): User? =
    cachedUser?.takeIf { !authenticatedUid.isNullOrBlank() && it.uid == authenticatedUid }
