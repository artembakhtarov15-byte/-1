package com.goblinvpn

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.graphics.BitmapFactory
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.MultiFormatReader
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLDecoder
import java.util.concurrent.Executors
import android.util.Base64
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.os.Build

class MainActivity : AppCompatActivity() {
    private lateinit var profileStore: ProfileStore
    private lateinit var profileSpinner: Spinner
    private lateinit var statusText: TextView
    private lateinit var vlessInput: EditText
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val httpClient = OkHttpClient()
    private val vpnStatusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val connected = intent?.getBooleanExtra(GoblinVpnService.EXTRA_CONNECTED, false) == true
            val message = intent?.getStringExtra(GoblinVpnService.EXTRA_STATUS)
            if (connected) {
                statusText.text = "Подключено"
                findViewById<Button>(R.id.connectButton).text = "Отключить"
            } else {
                statusText.text = message?.takeIf { it != "Отсоединён" } ?: "Отсоединён"
                findViewById<Button>(R.id.connectButton).text = "Подключить"
            }
        }
    }

    private val vpnPermission = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            startPreparedVpn()
        } else {
            Toast.makeText(this, "Разрешение VPN отклонено", Toast.LENGTH_SHORT).show()
        }
    }

    private val qrScanner = registerForActivityResult(ScanContract()) { result ->
        val value = result.contents
        if (!value.isNullOrBlank()) {
            vlessInput.setText(value)
            importProfile(value)
        }
    }

    private val qrFilePicker = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        try {
            val bitmap = contentResolver.openInputStream(uri)?.use(BitmapFactory::decodeStream)
            if (bitmap == null) {
                Toast.makeText(this, "Не удалось прочитать изображение", Toast.LENGTH_LONG).show()
                return@registerForActivityResult
            }
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            val source = RGBLuminanceSource(bitmap.width, bitmap.height, pixels)
            val result = runCatching {
                MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(source)))
            }.getOrNull()
            bitmap.recycle()
            if (result?.text.isNullOrBlank()) {
                Toast.makeText(this, "QR-код не найден на изображении", Toast.LENGTH_LONG).show()
            } else {
                vlessInput.setText(result.text)
                importProfile(result.text)
            }
        } catch (_: Exception) {
            Toast.makeText(this, "Не удалось распознать QR-код", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        profileStore = ProfileStore(this)
        profileSpinner = findViewById(R.id.profileSpinner)
        statusText = findViewById(R.id.statusText)
        vlessInput = findViewById(R.id.vlessInput)

        findViewById<Button>(R.id.importButton).setOnClickListener {
            importProfile(vlessInput.text.toString())
        }
        findViewById<Button>(R.id.scanButton).setOnClickListener {
            qrScanner.launch(
                ScanOptions()
                    .setPrompt("Наведите камеру на QR-код VLESS")
                    .setBeepEnabled(true)
                    .setOrientationLocked(true)
            )
        }
        findViewById<Button>(R.id.scanFileButton).setOnClickListener {
            qrFilePicker.launch(arrayOf("image/*"))
        }
        findViewById<Button>(R.id.subscriptionButton).setOnClickListener {
            importSubscription(findViewById<EditText>(R.id.subscriptionInput).text.toString())
        }
        findViewById<Button>(R.id.connectButton).setOnClickListener {
            if (XrayEngine.isRunning) {
                stopVpn()
            } else {
                requestVpnPermission()
            }
        }

        refreshProfiles()
        refreshStatus()
        val filter = IntentFilter(GoblinVpnService.ACTION_STATUS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(vpnStatusReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(vpnStatusReceiver, filter)
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(vpnStatusReceiver) }
        ioExecutor.shutdown()
        super.onDestroy()
    }

    private fun importProfile(value: String) {
        val profile = VlessProfile.parse(value)
        if (profile == null) {
            Toast.makeText(this, "Некорректная VLESS-ссылка", Toast.LENGTH_LONG).show()
            return
        }

        profileStore.add(profile)
        vlessInput.text.clear()
        refreshProfiles()
        Toast.makeText(this, "Профиль добавлен: ${profile.name}", Toast.LENGTH_SHORT).show()
    }

    private fun importSubscription(url: String) {
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            Toast.makeText(this, "Введите URL подписки", Toast.LENGTH_LONG).show()
            return
        }

        ioExecutor.execute {
            try {
                val response = httpClient.newCall(
                    Request.Builder().url(trimmed).build()
                ).execute()
                val body = response.body.string()
                if (!response.isSuccessful) {
                    runOnUiThread {
                        Toast.makeText(this, "Ошибка подписки: ${response.code}", Toast.LENGTH_LONG).show()
                    }
                    return@execute
                }

                val decoded = runCatching {
                    String(Base64.decode(body.trim(), Base64.DEFAULT), Charsets.UTF_8)
                }.getOrDefault(body)
                val links = decoded.lines()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .mapNotNull { VlessProfile.parse(it) }

                links.forEach(profileStore::add)
                runOnUiThread {
                    refreshProfiles()
                    if (links.isEmpty()) {
                        Toast.makeText(this, "В подписке не найдено поддерживаемых профилей", Toast.LENGTH_LONG).show()
                    } else {
                        findViewById<EditText>(R.id.subscriptionInput).text.clear()
                        Toast.makeText(this, "Импортировано профилей: ${links.size}", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (error: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "Не удалось загрузить подписку", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun refreshProfiles() {
        val profiles = profileStore.all()
        val names = if (profiles.isEmpty()) {
            listOf("Нет сохранённых профилей")
        } else {
            profiles.map { "${it.name} · ${it.host}:${it.port}" }
        }
        profileSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, names)
    }

    private fun selectedProfile(): VlessProfile? {
        val profiles = profileStore.all()
        if (profiles.isEmpty() || profileSpinner.selectedItemPosition >= profiles.size) return null
        return profiles[profileSpinner.selectedItemPosition]
    }

    private fun requestVpnPermission() {
        val profile = selectedProfile()
        if (profile == null) {
            Toast.makeText(this, "Сначала добавьте VLESS-профиль", Toast.LENGTH_SHORT).show()
            return
        }

        val permissionIntent = VpnService.prepare(this)
        if (permissionIntent != null) {
            vpnPermission.launch(permissionIntent)
        } else {
            startPreparedVpn()
        }
    }

    private fun startPreparedVpn() {
        val profile = selectedProfile() ?: return
        val intent = Intent(this, GoblinVpnService::class.java)
            .putExtra(GoblinVpnService.EXTRA_PROFILE, profile.rawUri)
        startService(intent)
        findViewById<Button>(R.id.connectButton).text = "Отключить"
        statusText.text = "Подключение..."
    }

    private fun stopVpn() {
        val intent = Intent(this, GoblinVpnService::class.java)
            .setAction(GoblinVpnService.ACTION_STOP)
        startService(intent)
        findViewById<Button>(R.id.connectButton).text = "Подключить"
        statusText.text = "Отсоединён"
    }

    private fun refreshStatus() {
        if (XrayEngine.isRunning) {
            statusText.text = "Подключено"
            findViewById<Button>(R.id.connectButton).text = "Отключить"
        } else {
            statusText.text = "Отсоединён"
            findViewById<Button>(R.id.connectButton).text = "Подключить"
        }
    }
}
