package com.zoomclasstracker.app.data.zoom

import android.net.Uri
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

object ZoomOAuthHelper {
    const val REDIRECT_URI = "zoomclasstracker://oauth/callback"
    const val AUTH_ENDPOINT = "https://zoom.us/oauth/authorize"
    const val TOKEN_ENDPOINT = "https://zoom.us/oauth/token"

    fun generateCodeVerifier(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun generateCodeChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    fun buildAuthorizationUri(clientId: String, codeChallenge: String, emailHint: String): Uri {
        val builder = Uri.parse(AUTH_ENDPOINT).buildUpon()
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("client_id", clientId.trim())
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("code_challenge", codeChallenge)
            .appendQueryParameter("code_challenge_method", "S256")
        if (emailHint.isNotBlank()) {
            builder.appendQueryParameter("login_hint", emailHint.trim())
        }
        return builder.build()
    }
}
