package com.azhar.aiassistant

import android.Manifest
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    private lateinit var tts: TextToSpeech
    private var torchCameraId: String? = null

    var lastReply by mutableStateOf("")
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this) { if (it == TextToSpeech.SUCCESS) tts.language = Locale.US }
        setContent { AzharApp() }
    }

    override fun onDestroy() { tts.stop(); tts.shutdown(); super.onDestroy() }

    fun speak(s: String) {
        lastReply = s
        tts.speak(s, TextToSpeech.QUEUE_FLUSH, null, "azhar")
    }

    fun runCommand(c0: String) {
        val c = c0.trim(); val x = c.lowercase(Locale.getDefault())
        when {
            // ---- WhatsApp message to a contact (pre-filled, you tap Send) ----
            x.contains("whatsapp") && (x.contains("message") || x.contains("send") || x.contains("bhejo") || x.contains("bhejna")) ->
                sendWhatsAppMessage(c)

            // ---- Snapchat ----
            x.contains("snapchat") || x.contains("snap ") || x == "snap" -> openSnapchat()

            // ---- Apps ----
            x.contains("youtube") || x.contains("song") || x.contains("video") -> {
                val q = c.replace(Regex("(?i)^(please\\s+)?(play|open|search|start)\\s*"), "")
                    .replace(Regex("(?i)\\s*(on|from)\\s+youtube\\s*$"), "").trim()
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(if (q.isBlank()) "https://www.youtube.com/" else "https://www.youtube.com/results?search_query=${Uri.encode(q)}")))
                speak("YouTube khol raha hoon.")
            }
            x.contains("whatsapp") -> { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/"))); speak("WhatsApp khol raha hoon.") }
            x.contains("facebook") || x == "fb" -> { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.facebook.com/"))); speak("Facebook khol raha hoon.") }
            x.contains("tiktok") -> { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.tiktok.com/"))); speak("TikTok khol raha hoon.") }
            x.contains("instagram") -> openInstagram()
            x.contains("gmail") || x.contains("email") -> openGmail()
            x.contains("chrome") || x.contains("browser") -> openBrowser()
            x.contains("play store") -> openPlayStore()
            x.contains("maps") || x.contains("google map") -> {
                val q = c.replace(Regex("(?i).*?(maps|google maps)"), "").trim()
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(q.ifBlank { "Bahawalpur" })}")))
                speak("Maps khol raha hoon.")
            }
            x.contains("camera") -> openCamera()
            x.contains("calculator") -> openCalculator()
            x.contains("gallery") || x.contains("photos") -> openGallery()

            // ---- Status queries ----
            x.contains("battery") -> speakBatteryStatus()
            x.contains("wifi status") || x.contains("wifi kitna") -> speakWifiStatus()
            x.contains("storage") -> speakStorageStatus()

            // ---- Torch ----
            x.contains("torch off") || x.contains("flash off") || x.contains("flashlight off") -> toggleTorch(false)
            x.contains("torch") || x.contains("flash") || x.contains("flashlight") -> toggleTorch(true)

            // ---- Brightness ----
            x.contains("brightness down") || x.contains("brightness kam") -> adjustBrightness(false)
            x.contains("brightness") -> adjustBrightness(true)

            // ---- Volume ----
            x.contains("volume down") || x.contains("awaz kam") -> adjustMediaVolume(false)
            x.contains("volume") || x.contains("awaz") -> adjustMediaVolume(true)

            // ---- WiFi / Bluetooth / Airplane ----
            x.contains("wifi") -> openWifiSettings()
            x.contains("bluetooth") -> openBluetoothSettings()
            x.contains("airplane") -> openAirplaneModeSettings()

            // ---- Do Not Disturb ----
            x.contains("dnd off") || x.contains("do not disturb off") -> toggleDnd(false)
            x.contains("dnd") || x.contains("do not disturb") -> toggleDnd(true)

            // ---- Silent mode ----
            x.contains("silent off") || x.contains("normal mode") -> setSilentMode(false)
            x.contains("silent") -> setSilentMode(true)

            // ---- Communication ----
            x.contains("call ") -> callContact(c.substringAfter("call").trim())
            x.contains("message ") -> messageContact(c.substringAfter("message").trim())
            x.contains("sms ") -> messageContact(c.substringAfter("sms").trim())

            // ---- Time / Reminders ----
            x.contains("alarm") -> setAlarm(c)
            x.contains("timer") -> setTimer(c)
            x == "time" || x.startsWith("time ") || x.contains(" time") -> speakCurrentTime()
            x == "date" || x.startsWith("date ") || x.contains(" date") -> speakCurrentDate()

            // ---- Generic settings ----
            x.contains("settings") -> startActivity(Intent(Settings.ACTION_SETTINGS))

            else -> askAI(c)
        }
    }

    // ================= AI =================
    private fun askAI(c: String) {
        speak("Sochta hoon...")
        lifecycleScope.launch {
            val reply = AIHelper.ask(c)
            speak(reply)
        }
    }

    // ================= WhatsApp message (pre-filled) =================
    private fun sendWhatsAppMessage(c: String) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 10)
            speak("Contacts permission chahiye.")
            return
        }
        // Example phrasing: "whatsapp message Ali I am on my way"
        val afterKeyword = c.replace(Regex("(?i).*?(whatsapp)\\s*(message|send)?\\s*"), "").trim()
        val parts = afterKeyword.split(" ", limit = 2)
        if (parts.isEmpty() || parts[0].isBlank()) { speak("Kis ko message karna hai, naam boliye."); return }
        val name = parts[0]
        val text = if (parts.size > 1) parts[1] else ""

        val cur = contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?", arrayOf("%$name%"), null
        )
        val number = cur?.use { if (it.moveToFirst()) it.getString(0) else null }
        if (number == null) { speak("$name contact list mein nahi mila."); return }

        val cleanNumber = number.replace(Regex("[^0-9+]"), "")
        val uri = "https://wa.me/$cleanNumber?text=${Uri.encode(text)}"
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)))
        speak("$name ke liye WhatsApp message tayyar kar diya hai, Send aap khud dabaiye.")
    }

    // ================= Snapchat =================
    private fun openSnapchat() {
        try {
            val intent = packageManager.getLaunchIntentForPackage("com.snapchat.android")
            if (intent != null) startActivity(intent) else startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.snapchat.com/")))
            speak("Snapchat khol raha hoon.")
        } catch (e: Exception) { speak("Snapchat nahi khul saka.") }
    }

    // ================= Contacts =================
    private fun callContact(name: String) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 10)
            speak("Contacts permission chahiye.")
            return
        }
        val cur = contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?", arrayOf("%$name%"), null
        )
        val number = cur?.use { if (it.moveToFirst()) it.getString(0) else null }
        if (number == null) { speak("$name contact list mein nahi mila."); return }
        startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(number)}")))
        speak("$name ka dialer khol diya hai.")
    }

    private fun messageContact(name: String) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 10)
            speak("Contacts permission chahiye.")
            return
        }
        val cur = contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?", arrayOf("%$name%"), null
        )
        val number = cur?.use { if (it.moveToFirst()) it.getString(0) else null }
        if (number == null) { speak("$name contact list mein nahi mila."); return }
        startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number")))
        speak("$name ke liye message app khol diya.")
    }

    // ================= Torch =================
    private fun getTorchCameraId(): String? {
        if (torchCameraId != null) return torchCameraId
        val cm = getSystemService(CAMERA_SERVICE) as CameraManager
        for (id in cm.cameraIdList) {
            val chars = cm.getCameraCharacteristics(id)
            val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            val facing = chars.get(CameraCharacteristics.LENS_FACING)
            if (hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK) { torchCameraId = id; return id }
        }
        return null
    }

    private fun toggleTorch(turnOn: Boolean) {
        try {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.CAMERA), 20)
                speak("Camera permission chahiye torch ke liye.")
                return
            }
            val cm = getSystemService(CAMERA_SERVICE) as CameraManager
            val id = getTorchCameraId()
            if (id == null) { speak("Is phone mein flash nahi mila."); return }
            cm.setTorchMode(id, turnOn)
            speak(if (turnOn) "Torch on kar diya." else "Torch off kar diya.")
        } catch (e: Exception) { speak("Torch control nahi ho saka.") }
    }

    // ================= Volume =================
    private fun adjustMediaVolume(raise: Boolean) {
        try {
            val am = getSystemService(AUDIO_SERVICE) as AudioManager
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (raise) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            speak(if (raise) "Volume barha diya." else "Volume kam kar diya.")
        } catch (e: Exception) { speak("Volume adjust nahi ho saka.") }
    }

    // ================= Brightness =================
    private fun adjustBrightness(raise: Boolean) {
        try {
            if (!Settings.System.canWrite(this)) {
                startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
                speak("Pehle brightness permission dein, phir dobara boliye.")
                return
            }
            val current = Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 125)
            val newVal = (if (raise) current + 40 else current - 40).coerceIn(10, 255)
            Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, newVal)
            speak(if (raise) "Brightness barha di." else "Brightness kam kar di.")
        } catch (e: Exception) { speak("Brightness change nahi ho saki.") }
    }

    // ================= WiFi / Bluetooth / Airplane =================
    private fun openWifiSettings() { startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)); speak("WiFi settings khol raha hoon.") }
    private fun openBluetoothSettings() { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); speak("Bluetooth settings khol raha hoon.") }
    private fun openAirplaneModeSettings() { startActivity(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)); speak("Airplane mode settings khol raha hoon.") }

    private fun speakWifiStatus() {
        try {
            val wm = applicationContext.getSystemService(WIFI_SERVICE) as WifiManager
            speak(if (wm.isWifiEnabled) "WiFi on hai." else "WiFi off hai.")
        } catch (e: Exception) { speak("WiFi status nahi mila.") }
    }

    // ================= Do Not Disturb / Silent =================
    private fun toggleDnd(on: Boolean) {
        try {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            if (!nm.isNotificationPolicyAccessGranted) {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                speak("Pehle Do Not Disturb ki permission dein, phir dobara boliye.")
                return
            }
            nm.setInterruptionFilter(if (on) NotificationManager.INTERRUPTION_FILTER_NONE else NotificationManager.INTERRUPTION_FILTER_ALL)
            speak(if (on) "Do Not Disturb on kar diya." else "Do Not Disturb off kar diya.")
        } catch (e: Exception) { speak("Do Not Disturb control nahi ho saka.") }
    }

    private fun setSilentMode(silent: Boolean) {
        try {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            if (!nm.isNotificationPolicyAccessGranted) {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                speak("Pehle permission dein, phir dobara boliye.")
                return
            }
            val am = getSystemService(AUDIO_SERVICE) as AudioManager
            am.ringerMode = if (silent) AudioManager.RINGER_MODE_SILENT else AudioManager.RINGER_MODE_NORMAL
            speak(if (silent) "Phone silent kar diya." else "Phone normal mode mein kar diya.")
        } catch (e: Exception) { speak("Mode change nahi ho saka.") }
    }

    // ================= Alarm / Timer / Time / Date =================
    private fun setAlarm(c: String) {
        try {
            val match = Regex("(\\d{1,2})[:.](\\d{2})").find(c)
            val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            if (match != null) {
                intent.putExtra(AlarmClock.EXTRA_HOUR, match.groupValues[1].toInt())
                intent.putExtra(AlarmClock.EXTRA_MINUTES, match.groupValues[2].toInt())
            }
            startActivity(intent)
            speak("Alarm app khol diya.")
        } catch (e: Exception) { speak("Alarm set nahi ho saka.") }
    }

    private fun setTimer(c: String) {
        try {
            val minutes = Regex("(\\d+)").find(c)?.groupValues?.get(1)?.toIntOrNull() ?: 5
            val intent = Intent(AlarmClock.ACTION_SET_TIMER)
            intent.putExtra(AlarmClock.EXTRA_LENGTH, minutes * 60)
            intent.putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            startActivity(intent)
            speak("$minutes minute ka timer laga diya.")
        } catch (e: Exception) { speak("Timer set nahi ho saka.") }
    }

    private fun speakCurrentTime() {
        val sdf = SimpleDateFormat("hh:mm a", Locale.getDefault())
        speak("Abhi time hai ${sdf.format(Date())}")
    }

    private fun speakCurrentDate() {
        val sdf = SimpleDateFormat("dd MMMM yyyy", Locale.getDefault())
        speak("Aaj ki date hai ${sdf.format(Date())}")
    }

    // ================= Apps =================
    private fun openCamera() {
        try { startActivity(Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)); speak("Camera khol raha hoon.") }
        catch (e: Exception) { speak("Camera nahi khul saka.") }
    }

    private fun openCalculator() {
        try {
            val intent = Intent(Intent.ACTION_MAIN)
            intent.addCategory(Intent.CATEGORY_APP_CALCULATOR)
            startActivity(intent)
            speak("Calculator khol raha hoon.")
        } catch (e: Exception) { speak("Calculator nahi mila.") }
    }

    private fun openGallery() {
        try {
            val intent = Intent(Intent.ACTION_VIEW)
            intent.type = "image/*"
            startActivity(intent)
            speak("Gallery khol raha hoon.")
        } catch (e: Exception) { speak("Gallery nahi khul saki.") }
    }

    private fun openInstagram() { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.instagram.com/"))); speak("Instagram khol raha hoon.") }

    private fun openGmail() {
        try {
            val intent = packageManager.getLaunchIntentForPackage("com.google.android.gm")
            if (intent != null) startActivity(intent) else startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://mail.google.com/")))
            speak("Gmail khol raha hoon.")
        } catch (e: Exception) { speak("Gmail nahi khul saka.") }
    }

    private fun openBrowser() { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/"))); speak("Browser khol raha hoon.") }
    private fun openPlayStore() { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store"))); speak("Play Store khol raha hoon.") }

    // ================= Status =================
    private fun speakBatteryStatus() {
        try {
            val bm = getSystemService(BATTERY_SERVICE) as BatteryManager
            val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            speak("Battery $level percent hai.")
        } catch (e: Exception) { speak("Battery status nahi mila.") }
    }

    private fun speakStorageStatus() {
        try {
            val stat = StatFs(Environment.getDataDirectory().path)
            val freeGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
            speak("Taqreeban ${"%.1f".format(freeGb)} GB storage free hai.")
        } catch (e: Exception) { speak("Storage status nahi mila.") }
    }
}

@Composable
fun AzharApp() {
    val context = LocalContext.current
    val activity = context as MainActivity
    var command by remember { mutableStateOf("") }

    val micPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val results = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spokenText = results?.get(0)
            if (!spokenText.isNullOrBlank()) {
                command = spokenText
                activity.runCommand(spokenText)
            }
        }
    }

    fun startListening() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ur-PK")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Boliye...")
        }
        speechLauncher.launch(intent)
    }

    MaterialTheme {
        Surface(Modifier.fillMaxSize(), color = Color(0xFF07101E)) {
            LazyColumn(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Text("Azhar AI", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                    Text("Advanced Android assistant", color = Color(0xFF9AAFC9))
                }
                item {
                    Card {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                command, { command = it }, Modifier.fillMaxWidth(),
                                label = { Text("Command") },
                                placeholder = { Text("call Ali / torch on / whatsapp message Ali hi") }
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Button({ activity.runCommand(command) }, Modifier.weight(1f)) {
                                    Text("Run command")
                                }
                                Button({ startListening() }) {
                                    Icon(Icons.Filled.Mic, contentDescription = "Boliye")
                                }
                            }
                        }
                    }
                }
                item {
                    if (activity.lastReply.isNotBlank()) {
                        Card {
                            Column(Modifier.padding(16.dp)) {
                                Text("Azhar ka jawab:", style = MaterialTheme.typography.labelMedium, color = Color(0xFF9AAFC9))
                                Text(activity.lastReply, color = Color.White)
                            }
                        }
                    }
                }
                item {
                    Button({
                        try {
                            val r = context.getSystemService(RoleManager::class.java)
                            context.startActivity(r.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT))
                        } catch (_: Exception) {}
                    }, Modifier.fillMaxWidth()) { Text("Set Azhar as phone assistant") }
                }
                item {
                    Text("Examples", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text(
                        "• Call Ali\n• Message Ali\n• WhatsApp message Ali I am on my way\n• Snapchat\n• Torch on / off\n• Volume up / down\n• Brightness up / down\n• WiFi / Bluetooth settings\n• Do Not Disturb on / off\n• Silent mode on / off\n• Set alarm 7:30\n• Set timer 5 minutes\n• Battery status\n• Storage status\n• What time is it\n• Open camera / calculator / gallery\n• Kuch bhi aur poochein - AI jawab dega",
                        color = Color(0xFFB9C9DC)
                    )
                }
                item {
                    Text(
                        "Security: normal actions can be direct; financial, deletion, purchases and other irreversible actions must use explicit confirmation/biometric approval.",
                        color = Color(0xFF9AAFC9)
                    )
                }
            }
        }
    }
}