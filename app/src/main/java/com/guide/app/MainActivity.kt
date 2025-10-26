package com.guide.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.guide.app.camera.CameraAnalyzer
import com.guide.app.pathsense.PathSenseManager
import com.guide.app.ui.theme.GuideAppTheme
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var isServiceRunning by mutableStateOf(false)
    private var showDebugScreen by mutableStateOf(false)
    private var showRegistrationScreen by mutableStateOf(false)
    private var hasOnboarded by mutableStateOf(false)
    private var isRegistered by mutableStateOf(false)

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            startGuidanceService()
        } else {
            tts?.speak("Camera permission is required for guidance", TextToSpeech.QUEUE_FLUSH, null, "permission")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        tts = TextToSpeech(this, this)

        // Check if user is already registered
        val prefs = getSharedPreferences("pathsense_prefs", MODE_PRIVATE)
        isRegistered = prefs.getBoolean("is_registered", false)

        // Initialize PathSense
        PathSenseManager.initialize(this)

        setContent {
            GuideAppTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    when {
                        showRegistrationScreen -> {
                            RegistrationScreen(
                                onRegister = { phone, name -> registerWithPathSense(phone, name) },
                                onBack = { showRegistrationScreen = false }
                            )
                        }
                        showDebugScreen -> {
                            DebugScreen(
                                onBack = { showDebugScreen = false }
                            )
                        }
                        else -> {
                            MainScreen(
                                isServiceRunning = isServiceRunning,
                                isRegistered = isRegistered,
                                onToggle = { toggleService() },
                                onTitleLongPress = { showDebugScreen = true },
                                onRegisterClick = { showRegistrationScreen = true }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.US
            if (!hasOnboarded) {
                hasOnboarded = true
                tts?.speak(
                    "Welcome to Guide. Use the large toggle button to start or stop guidance.",
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    "onboarding"
                )
            }
        }
    }

    private fun toggleService() {
        if (isServiceRunning) {
            stopGuidanceService()
        } else {
            checkPermissionsAndStart()
        }
    }

    private fun checkPermissionsAndStart() {
        when {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED -> {
                startGuidanceService()
            }
            else -> {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }
    }

    private fun startGuidanceService() {
        val intent = Intent(this, GuidanceService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        isServiceRunning = true
        CameraAnalyzer.resetStats()
        tts?.speak("Guidance started", TextToSpeech.QUEUE_FLUSH, null, "start")
    }

    private fun stopGuidanceService() {
        val intent = Intent(this, GuidanceService::class.java)
        stopService(intent)
        isServiceRunning = false
        tts?.speak("Guidance stopped", TextToSpeech.QUEUE_FLUSH, null, "stop")
    }

    private fun registerWithPathSense(phone: String, name: String) {
        PathSenseManager.registerUser(
            context = this,
            emergencyPhone = phone,
            emergencyName = name
        ) { success, message ->
            runOnUiThread {
                if (success) {
                    // Save registration status
                    val prefs = getSharedPreferences("pathsense_prefs", MODE_PRIVATE)
                    prefs.edit().putBoolean("is_registered", true).apply()
                    isRegistered = true
                    showRegistrationScreen = false

                    tts?.speak(
                        "Emergency contact registered successfully",
                        TextToSpeech.QUEUE_FLUSH,
                        null,
                        "registration_success"
                    )
                } else {
                    tts?.speak(
                        "Registration failed. Please check your network connection and try again",
                        TextToSpeech.QUEUE_FLUSH,
                        null,
                        "registration_failed"
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        tts?.stop()
        tts?.shutdown()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MainScreen(
    isServiceRunning: Boolean,
    isRegistered: Boolean,
    onToggle: () -> Unit,
    onTitleLongPress: () -> Unit,
    onRegisterClick: () -> Unit
) {
    val buttonLabel = if (isServiceRunning) {
        "Pause Guidance"
    } else {
        "Start Guidance"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Guide",
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier
                .combinedClickable(
                    onClick = {},
                    onLongClick = onTitleLongPress
                )
                .padding(bottom = 48.dp)
        )

        Button(
            onClick = onToggle,
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .semantics {
                    contentDescription = buttonLabel
                }
        ) {
            Text(
                text = buttonLabel,
                style = MaterialTheme.typography.headlineMedium
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // PathSense registration button
        OutlinedButton(
            onClick = onRegisterClick,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = if (isRegistered) "Update Emergency Contact" else "Register Emergency Contact",
                style = MaterialTheme.typography.bodyLarge
            )
        }

        if (isRegistered) {
            Text(
                text = "Emergency contact registered",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
fun DebugScreen(onBack: () -> Unit) {
    val frameCount by remember {
        derivedStateOf { CameraAnalyzer.frameCount }
    }
    val stopCount by remember {
        derivedStateOf { CameraAnalyzer.stopCount }
    }
    val veerCount by remember {
        derivedStateOf { CameraAnalyzer.veerCount }
    }
    val lastToken by remember {
        derivedStateOf { CameraAnalyzer.lastToken }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        Text(
            text = "Debug Info",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(bottom = 24.dp)
        )

        Text("Frames: $frameCount", style = MaterialTheme.typography.bodyLarge)
        Spacer(modifier = Modifier.height(8.dp))
        Text("Stops: $stopCount", style = MaterialTheme.typography.bodyLarge)
        Spacer(modifier = Modifier.height(8.dp))
        Text("Veers: $veerCount", style = MaterialTheme.typography.bodyLarge)
        Spacer(modifier = Modifier.height(8.dp))
        Text("Last Token: $lastToken", style = MaterialTheme.typography.bodyLarge)

        Spacer(modifier = Modifier.weight(1f))

        Button(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Back")
        }
    }
}

@Composable
fun RegistrationScreen(
    onRegister: (String, String) -> Unit,
    onBack: () -> Unit
) {
    var phone by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var isRegistering by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Emergency Contact",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(bottom = 32.dp)
        )

        Text(
            text = "PathSense will monitor your navigation and send SMS alerts to this contact if you appear to be stuck or in danger.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(bottom = 24.dp)
        )

        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text("Phone Number") },
            placeholder = { Text("+1234567890") },
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Emergency contact phone number" },
            singleLine = true
        )

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Contact Name (Optional)") },
            placeholder = { Text("Emergency Contact") },
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Emergency contact name" },
            singleLine = true
        )

        Spacer(modifier = Modifier.height(32.dp))

        Button(
            onClick = {
                if (phone.isNotBlank()) {
                    isRegistering = true
                    val contactName = name.ifBlank { "Emergency Contact" }
                    onRegister(phone, contactName)
                }
            },
            enabled = phone.isNotBlank() && !isRegistering,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (isRegistering) "Registering..." else "Register")
        }

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth(),
            enabled = !isRegistering
        ) {
            Text("Cancel")
        }
    }
}
