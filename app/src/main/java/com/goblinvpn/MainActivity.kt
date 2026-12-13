package com.goblinvpn

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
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

class MainActivity : AppCompatActivity() {
    private lateinit var profileStore: ProfileStore
    private lateinit var profileSpinner: Spinner
    private lateinit var statusText: TextView
    private lateinit var vlessInput: EditText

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
        findViewById<Button>(R.id.connectButton).setOnClickListener {
            if (XrayEngine.isRunning) {
                stopVpn()
            } else {
                requestVpnPermission()
            }
        }

        refreshProfiles()
        refreshStatus()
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
        statusText.text = "Disconnected"
    }

    private fun refreshStatus() {
        if (XrayEngine.isRunning) {
            statusText.text = "Connected"
            findViewById<Button>(R.id.connectButton).text = "Отключить"
        } else {
            statusText.text = "Disconnected"
            findViewById<Button>(R.id.connectButton).text = "Подключить"
        }
    }
}
