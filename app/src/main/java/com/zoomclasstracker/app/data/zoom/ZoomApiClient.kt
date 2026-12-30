package com.zoomclasstracker.app.data.zoom

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ZoomTokenResponse(
    val accessToken: String,
    val refreshToken: String,
    val expiresIn: Long
)

data class ZoomParticipantRecord(
    val name: String,
    val email: String,
    val joinTimeIso: String,
    val leaveTimeIso: String,
    val durationMinutes: Int
)

data class ZoomMeetingRecord(
    val meetingId: String,
    val uuid: String,
    val topic: String,
    val startTimeIso: String,
    val participants: List<ZoomParticipantRecord>
)

class ZoomApiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun exchangeAuthCode(
        clientId: String,
        code: String,
        codeVerifier: String
    ): Result<ZoomTokenResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val form = FormBody.Builder()
                .add("grant_type", "authorization_code")
                .add("code", code)
                .add("redirect_uri", ZoomOAuthHelper.REDIRECT_URI)
                .add("client_id", clientId)
                .add("code_verifier", codeVerifier)
                .build()

            val request = Request.Builder()
                .url(ZoomOAuthHelper.TOKEN_ENDPOINT)
                .post(form)
                .build()

            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("Zoom token exchange failed (${response.code}): $bodyStr")
                }
                val json = JSONObject(bodyStr)
                ZoomTokenResponse(
                    accessToken = json.getString("access_token"),
                    refreshToken = json.optString("refresh_token", ""),
                    expiresIn = json.optLong("expires_in", 3600L)
                )
            }
        }
    }

    suspend fun refreshAccessToken(
        clientId: String,
        refreshToken: String
    ): Result<ZoomTokenResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val form = FormBody.Builder()
                .add("grant_type", "refresh_token")
                .add("refresh_token", refreshToken)
                .add("client_id", clientId)
                .build()

            val request = Request.Builder()
                .url(ZoomOAuthHelper.TOKEN_ENDPOINT)
                .post(form)
                .build()

            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("Zoom token refresh failed (${response.code}): $bodyStr")
                }
                val json = JSONObject(bodyStr)
                ZoomTokenResponse(
                    accessToken = json.getString("access_token"),
                    refreshToken = json.optString("refresh_token", refreshToken),
                    expiresIn = json.optLong("expires_in", 3600L)
                )
            }
        }
    }

    suspend fun fetchCurrentUserEmail(accessToken: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url("https://api.zoom.us/v2/users/me")
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build()

                client.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        error("Zoom user profile failed (${response.code}): $bodyStr")
                    }
                    JSONObject(bodyStr).optString("email", "")
                }
            }
        }

    suspend fun fetchRecentMeetingsWithParticipants(
        accessToken: String,
        fromDate: String,
        toDate: String
    ): Result<List<ZoomMeetingRecord>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://api.zoom.us/v2/report/users/me/meetings?from=$fromDate&to=$toDate&page_size=30"
            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            val meetingsJson = client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("Zoom meetings report failed (${response.code}): $bodyStr")
                }
                JSONObject(bodyStr)
            }

            val meetingsArray = meetingsJson.optJSONArray("meetings") ?: return@runCatching emptyList()
            val results = mutableListOf<ZoomMeetingRecord>()

            for (i in 0 until meetingsArray.length()) {
                val m = meetingsArray.getJSONObject(i)
                val meetingId = m.optString("id", m.optLong("id", 0L).toString())
                val uuid = m.optString("uuid", meetingId)
                val topic = m.optString("topic", "Zoom Class")
                val startTime = m.optString("start_time", "")

                val participants = fetchMeetingParticipants(accessToken, uuid)
                results.add(
                    ZoomMeetingRecord(
                        meetingId = meetingId,
                        uuid = uuid,
                        topic = topic,
                        startTimeIso = startTime,
                        participants = participants
                    )
                )
            }
            results
        }
    }

    private fun fetchMeetingParticipants(
        accessToken: String,
        meetingUuid: String
    ): List<ZoomParticipantRecord> {
        val encodedUuid = java.net.URLEncoder.encode(meetingUuid, "UTF-8")
        val url = "https://api.zoom.us/v2/report/meetings/$encodedUuid/participants?page_size=100"
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val bodyStr = response.body?.string().orEmpty()
            val json = JSONObject(bodyStr)
            val arr = json.optJSONArray("participants") ?: return emptyList()
            val list = mutableListOf<ZoomParticipantRecord>()
            for (i in 0 until arr.length()) {
                val p = arr.getJSONObject(i)
                val name = p.optString("name", "").trim()
                if (name.isEmpty()) continue
                val durationSec = p.optInt("duration", 0)
                list.add(
                    ZoomParticipantRecord(
                        name = name,
                        email = p.optString("user_email", ""),
                        joinTimeIso = p.optString("join_time", ""),
                        leaveTimeIso = p.optString("leave_time", ""),
                        durationMinutes = (durationSec / 60).coerceAtLeast(1)
                    )
                )
            }
            list
        }
    }
}
