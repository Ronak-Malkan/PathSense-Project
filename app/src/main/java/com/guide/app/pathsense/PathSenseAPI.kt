package com.guide.app.pathsense

import android.util.Log
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

object PathSenseAPI {
    // PathSense Railway Backend URL
    private const val BASE_URL = "https://web-production-d050e.up.railway.app"

    private val client = OkHttpClient()
    private val JSON = "application/json".toMediaType()

    /**
     * Register user with PathSense backend (call once during app setup).
     *
     * @param clientId Pseudonymous user ID from UserIdentity.getOrCreateClientId()
     * @param contactPhone Emergency contact phone number (e.g., "+1234567890")
     * @param contactName Optional name for emergency contact
     * @param callback Called with (success, message) when complete
     */
    fun registerUser(
        clientId: String,
        contactPhone: String,
        contactName: String = "Emergency Contact",
        callback: (Boolean, String) -> Unit
    ) {
        val contactId = UserIdentity.generateContactId()

        val payload = JSONObject().apply {
            put("client_id", clientId)
            put("emergency_contacts", JSONArray().apply {
                put(JSONObject().apply {
                    put("contact_id", contactId)
                    put("phone", contactPhone)
                    put("name", contactName)
                    put("relationship", "caretaker")
                })
            })
        }

        val request = Request.Builder()
            .url("$BASE_URL/register")
            .post(payload.toString().toRequestBody(JSON))
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.e("PathSense", "Registration failed", e)
                callback(false, "Network error: ${e.message}")
            }

            override fun onResponse(call: Call, response: Response) {
                val success = response.isSuccessful
                val message = response.body?.string() ?: "No response"

                if (success) {
                    Log.d("PathSense", "User registered successfully")
                } else {
                    Log.e("PathSense", "Registration failed: $message")
                }

                callback(success, message)
            }
        })
    }

    /**
     * Send navigation log to PathSense backend (call every 3 seconds during navigation).
     *
     * @param clientId User ID from UserIdentity.getOrCreateClientId()
     * @param sessionId Unique session ID (new UUID per navigation session)
     * @param events List of ActionToken event strings (e.g., ["STOP", "CAUTION"])
     * @param classes List of YOLO detected class names (e.g., ["person", "car"])
     * @param confidence Model confidence 0.0-1.0
     */
    fun sendLog(
        clientId: String,
        sessionId: String,
        events: List<String>,
        classes: List<String>,
        confidence: Float
    ) {
        val payload = JSONObject().apply {
            put("client_id", clientId)
            put("session_id", sessionId)
            put("t", (System.currentTimeMillis() / 1000).toInt())  // Unix seconds as Int
            put("events", JSONArray(events))
            put("classes", JSONArray(classes))
            put("confidence", confidence.toDouble())
        }

        val request = Request.Builder()
            .url("$BASE_URL/ingest")
            .post(payload.toString().toRequestBody(JSON))
            .build()

        // Fire and forget - don't block UI
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                Log.e("PathSense", "Log ingestion failed: ${response.code}")
            }
        }
    }
}
