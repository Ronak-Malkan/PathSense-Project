package com.guide.app.pathsense

import android.content.Context
import android.util.Log
import com.guide.app.models.ActionToken
import com.guide.app.models.Detection
import kotlinx.coroutines.*
import java.util.UUID

/**
 * Manages PathSense integration for the navigation app.
 * Handles session lifecycle and periodic log transmission.
 */
object PathSenseManager {
    private const val TAG = "PathSenseManager"
    private const val LOG_INTERVAL_MS = 3000L  // 3 seconds

    private var clientId: String? = null
    private var sessionId: String? = null
    private var isActive = false
    private var loggingJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    // Store latest detection state
    private var latestToken: ActionToken = ActionToken.CLEAR
    private var latestDetections: List<Detection> = emptyList()

    /**
     * Initialize PathSense with user's client ID.
     * Call this once during app startup.
     */
    fun initialize(context: Context) {
        if (clientId == null) {
            clientId = UserIdentity.getOrCreateClientId(context)
            Log.d(TAG, "PathSense initialized with client_id: $clientId")
        }
    }

    /**
     * Register user with PathSense backend.
     * Call this once when user provides emergency contact during app setup.
     *
     * @param context Application context
     * @param emergencyPhone Emergency contact phone number (e.g., "+1234567890")
     * @param emergencyName Optional name for emergency contact
     * @param callback Called with (success, message) when complete
     */
    fun registerUser(
        context: Context,
        emergencyPhone: String,
        emergencyName: String = "Emergency Contact",
        callback: (Boolean, String) -> Unit
    ) {
        initialize(context)

        val id = clientId ?: run {
            callback(false, "Client ID not initialized")
            return
        }

        PathSenseAPI.registerUser(
            clientId = id,
            contactPhone = emergencyPhone,
            contactName = emergencyName,
            callback = callback
        )
    }

    /**
     * Start a new navigation session.
     * Call this when navigation begins (when GuidanceService starts).
     *
     * @param context Application context
     */
    fun startSession(context: Context) {
        if (isActive) {
            Log.w(TAG, "Session already active, stopping previous session")
            stopSession()
        }

        initialize(context)

        sessionId = UUID.randomUUID().toString()
        isActive = true

        Log.d(TAG, "PathSense session started: $sessionId")

        // Start periodic logging
        startPeriodicLogging()
    }

    /**
     * Stop the current navigation session.
     * Call this when navigation ends (when GuidanceService stops).
     */
    fun stopSession() {
        isActive = false
        loggingJob?.cancel()
        loggingJob = null
        sessionId = null

        Log.d(TAG, "PathSense session stopped")
    }

    /**
     * Update the current navigation state.
     * Call this whenever detections are processed (from CameraAnalyzer).
     *
     * @param token Current ActionToken
     * @param detections Current YOLO detections
     */
    fun updateState(token: ActionToken, detections: List<Detection>) {
        latestToken = token
        latestDetections = detections
    }

    /**
     * Start sending logs to PathSense every 3 seconds.
     */
    private fun startPeriodicLogging() {
        loggingJob = scope.launch {
            while (isActive) {
                try {
                    sendCurrentState()
                } catch (e: Exception) {
                    Log.e(TAG, "Error sending log to PathSense", e)
                }
                delay(LOG_INTERVAL_MS)
            }
        }
    }

    /**
     * Send current navigation state to PathSense backend.
     */
    private fun sendCurrentState() {
        val currentClientId = clientId ?: run {
            Log.w(TAG, "Cannot send log: client_id not initialized")
            return
        }

        val currentSessionId = sessionId ?: run {
            Log.w(TAG, "Cannot send log: session not active")
            return
        }

        // Extract event strings from ActionToken
        val events = listOf(latestToken.name)

        // Extract detected class names
        val classes = latestDetections.map { it.label }

        // Calculate average confidence (or use max confidence if available)
        val confidence = if (latestDetections.isNotEmpty()) {
            latestDetections.map { it.conf }.average().toFloat()
        } else {
            0.0f
        }

        PathSenseAPI.sendLog(
            clientId = currentClientId,
            sessionId = currentSessionId,
            events = events,
            classes = classes,
            confidence = confidence
        )

        Log.d(TAG, "Sent log: events=$events, classes=$classes, confidence=$confidence")
    }

    /**
     * Check if PathSense is currently active.
     */
    fun isSessionActive(): Boolean = isActive

    /**
     * Get current session ID (for debugging).
     */
    fun getCurrentSessionId(): String? = sessionId
}
