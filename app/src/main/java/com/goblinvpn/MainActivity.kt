package com.goblinvpn

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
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
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.gson.JsonParser
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.net.InetSocketAddress
import java.net.Socket
import android.widget.AdapterView
import android.os.Handler
import android.os.Looper
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit
import android.content.ClipData
import android.content.ClipboardManager
import android.Manifest
import androidx.core.content.ContextCompat
import androidx.activity.viewModels
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect

class MainActivity : AppCompatActivity() {
    private class UpdateDownloadFailure(
        val messageResource: Int,
        val argument: String? = null
    ) : Exception()

    companion object {
        const val ACTION_OPEN_SUPPORT = "com.goblinvpn.action.OPEN_SUPPORT"
        const val ACTION_CHECK_UPDATES = "com.goblinvpn.action.CHECK_UPDATES"
        const val ACTION_CHECK_IP = "com.goblinvpn.action.CHECK_IP"
    }

    private lateinit var profileStore: ProfileStore
    private var pendingIntentForUnlock: Intent? = null
    private var pendingAutoConnectForUnlock = false
    private var pendingCrashConsent = false
    private val mainViewModel: MainViewModel by viewModels()
    private val settingsViewModel: SettingsViewModel by viewModels {
        SettingsViewModelFactory(SettingsRepository(applicationContext))
    }
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val serverFailureCounts = mutableMapOf<String, Int>()
    private val httpClient = OkHttpClient()
    private val trafficHistory by lazy { TrafficHistory(applicationContext) }
    private val serverMemory by lazy { ServerMemory(applicationContext) }
    private val exportBackup = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        try {
            contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(profileStore.exportJson().toByteArray(Charsets.UTF_8))
            }
            Toast.makeText(this, "Резервная копия сохранена", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(this, "Не удалось сохранить резервную копию", Toast.LENGTH_LONG).show()
        }
    }
    private val importBackup = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        try {
            val raw = contentResolver.openInputStream(uri)?.use {
                it.bufferedReader(Charsets.UTF_8).readText()
            }.orEmpty()
            val imported = profileStore.importJson(raw)
            refreshProfiles()
            Toast.makeText(this, "Импортировано профилей: $imported", Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            Toast.makeText(this, "Не удалось прочитать резервную копию", Toast.LENGTH_LONG).show()
        }
    }
    private val uiHandler = Handler(Looper.getMainLooper())
    private val trafficTask = object : Runnable {
        override fun run() {
            if (XrayEngine.isRunning) {
                val stats = XrayEngine.trafficStats()
                val trafficText = if (stats.isBlank()) "Трафик: обновляется..." else "Трафик: $stats"
                val memoryEnabled = getSharedPreferences("goblin_app", MODE_PRIVATE)
                    .getBoolean("memory_monitoring", false)
                val memoryText = if (memoryEnabled) {
                    val runtime = Runtime.getRuntime()
                    val usedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)
                    "\nПамять: $usedMb МБ"
                } else {
                    ""
                }
                mainViewModel.setTraffic(trafficText + memoryText)
            }
            uiHandler.postDelayed(this, 3000)
        }
    }
    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            enableUpdateNotifications()
        } else {
            Toast.makeText(this, "Разрешение на уведомления отклонено", Toast.LENGTH_LONG).show()
        }
    }
    private val vpnStatusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val connected = intent?.getBooleanExtra(GoblinVpnService.EXTRA_CONNECTED, false) == true
            val message = intent?.getStringExtra(GoblinVpnService.EXTRA_STATUS)
            mainViewModel.setVpnStatus(connected, message.orEmpty())
            if (connected) {
                uiHandler.postDelayed({ checkVpnPing() }, 1200)
            }
        }
    }
    private val subscriptionUpdateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            mainViewModel.reloadSubscriptions()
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
                importProfile(result.text)
            }
        } catch (_: Exception) {
            Toast.makeText(this, "Не удалось распознать QR-код", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val mainState by mainViewModel.uiState.collectAsState()
            val settingsState by settingsViewModel.uiState.collectAsState()
            val compact = settingsState.connectionStyle == "Компактный"
            GoblinHomeTheme {
                AppLockGate(onUnlocked = ::processPendingIntentAfterUnlock) {
                    HomeScreen(
                        state = mainState,
                        compact = compact,
                        amoled = settingsState.amoledBlack,
                        onOpenSettings = ::showSettings,
                        onOpenAdd = { },
                        onToggleVpn = {
                            if (XrayEngine.isRunning) stopVpn() else requestVpnPermission()
                        },
                        onClipboardImport = ::importFromClipboard,
                        onScanQr = {
                            qrScanner.launch(
                                ScanOptions()
                                    .setPrompt("Наведите камеру на QR-код VLESS")
                                    .setBeepEnabled(true)
                                    .setOrientationLocked(true)
                            )
                        },
                        onPing = ::checkVpnPing,
                        onPingAll = ::checkAllSubscriptionServers,
                        onRefreshSubscription = ::refreshSavedSubscription,
                        onSelectProfile = mainViewModel::selectProfile,
                        onToggleSubscription = mainViewModel::toggleSubscriptionExpand,
                        onCollapseSubscriptions = mainViewModel::collapseAllSubscriptions,
                        onSelectServer = mainViewModel::selectServer,
                        onToggleServerSort = mainViewModel::toggleServerSort,
                        onToggleServerFavorite = mainViewModel::toggleServerFavorite,
                        onCopyServerConfig = ::copyServerConfig,
                        onShareServerConfig = ::shareServerConfig,
                        onDeleteServer = { profileId, serverId ->
                            if (mainViewModel.deleteSubscriptionServer(profileId, serverId)) stopVpn()
                        },
                        onDeleteProfile = ::deleteSelectedProfile,
                        onUpdateNow = {
                            val update = mainState
                            mainViewModel.dismissUpdate()
                            startVerifiedApkDownload(update.updateUrl, update.updateSha256, update.updateTag)
                        },
                        onDismissUpdate = mainViewModel::dismissUpdate,
                        onSkipUpdate = mainViewModel::skipUpdate,
                        onResetProfile = {
                            getSharedPreferences("goblin_app", MODE_PRIVATE).edit()
                                .remove("selected_profile_uri")
                                .apply()
                            mainViewModel.refreshProfiles()
                        },
                        onEditProfile = ::importDeepLinkValue
                    )
                }
            }
        }
        if (!ReleaseIntegrity.expectedReleaseCertificateMatches(this)) {
            Toast.makeText(this, "Подпись приложения не соответствует релизному сертификату", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        CrashReporter.install(applicationContext)
        if (!CrashReporter.consentEnabled(this) &&
            getSharedPreferences("goblin_privacy", MODE_PRIVATE).getBoolean("consent_asked", false).not()
        ) {
            if (AppLockSession.locked) pendingCrashConsent = true else showCrashConsent()
        }

        profileStore = ProfileStore(this)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                mainViewModel.vpnRestartRequests.collect(::restartVpnWithConfig)
            }
        }
        mainViewModel.checkForUpdate()

        refreshProfiles()
        refreshStatus()
        if (AppLockSession.locked) {
            pendingIntentForUnlock = intent
            pendingAutoConnectForUnlock = savedInstanceState == null &&
                intent.action == Intent.ACTION_MAIN &&
                getSharedPreferences("goblin_app", MODE_PRIVATE).getBoolean("auto_connect", false)
        } else {
            dispatchAppIntent(intent)
            maybeAutoConnect(savedInstanceState == null && intent.action == Intent.ACTION_MAIN)
        }
        uiHandler.postDelayed(trafficTask, 3000)
        val filter = IntentFilter(GoblinVpnService.ACTION_STATUS)
        ContextCompat.registerReceiver(
            this,
            vpnStatusReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        ContextCompat.registerReceiver(
            this,
            subscriptionUpdateReceiver,
            IntentFilter(SubscriptionStore.ACTION_UPDATED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (AppLockSession.locked) {
            pendingIntentForUnlock = intent
            pendingAutoConnectForUnlock = false
        } else {
            dispatchAppIntent(intent)
        }
    }

    override fun onResume() {
        super.onResume()
        if (::profileStore.isInitialized) mainViewModel.reloadSubscriptions()
    }

    private fun dispatchAppIntent(intent: Intent) {
        handleSettingsAction(intent.action)
        handleIncomingIntent(intent)
    }

    private fun processPendingIntentAfterUnlock() {
        val pendingIntent = pendingIntentForUnlock
        val shouldAutoConnect = pendingAutoConnectForUnlock
        pendingIntentForUnlock = null
        pendingAutoConnectForUnlock = false
        if (pendingCrashConsent) {
            pendingCrashConsent = false
            showCrashConsent()
        }
        pendingIntent?.let(::dispatchAppIntent)
        if (shouldAutoConnect) maybeAutoConnect(true)
    }

    private fun maybeAutoConnect(isInitialLaunch: Boolean) {
        if (isInitialLaunch &&
            getSharedPreferences("goblin_app", MODE_PRIVATE).getBoolean("auto_connect", false) &&
            !XrayEngine.isRunning
        ) {
            uiHandler.post { requestVpnPermission() }
        }
    }

    private fun handleIncomingIntent(intent: Intent) {
        val uri = intent.data ?: return
        if (!uri.scheme.equals("goblin", ignoreCase = true)) return
        val command = uri.host?.lowercase() ?: uri.pathSegments.firstOrNull()?.lowercase().orEmpty()
        val segments = uri.pathSegments
        when (command) {
            "open" -> Unit
            "connect" -> requestVpnPermission()
            "disconnect", "dose" -> stopVpn()
            "toggle" -> if (XrayEngine.isRunning) stopVpn() else requestVpnPermission()
            "add" -> {
                val value = uri.getQueryParameter("url")
                    ?: segments.drop(1).joinToString("/")
                importDeepLinkValue(value)
            }
            "import" -> {
                val payload = uri.getQueryParameter("data") ?: segments.drop(1).firstOrNull().orEmpty()
                importDeepLinkValue(decodeDeepLinkPayload(payload) ?: payload)
            }
            "routing" -> {
                val operation = segments.getOrNull(1)?.lowercase()
                val payload = segments.getOrNull(2).orEmpty()
                val decoded = decodeDeepLinkPayload(payload)
                if (decoded == null) {
                    Toast.makeText(this, "Не удалось декодировать маршруты", Toast.LENGTH_LONG).show()
                } else {
                    importRoutingRules(decoded, applyNow = operation == "onadd")
                }
            }
            else -> Toast.makeText(this, "Неизвестная команда goblin://", Toast.LENGTH_LONG).show()
        }
    }

    private fun importDeepLinkValue(value: String) {
        val payload = value.trim()
        if (payload.isBlank()) {
            Toast.makeText(this, "Ссылка не содержит конфигурацию", Toast.LENGTH_LONG).show()
            return
        }
        if (payload.startsWith("{")) {
            val result = runCatching {
                val root = org.json.JSONObject(payload)
                val imported = ProfileStore(this).importJson(payload)
                val subscriptionCount = mainViewModel.importSubscription(
                    "Импортированная подписка",
                    null,
                    payload
                )
                if (root.has("settings") || root.has("routing") || root.has("serverMemory")) {
                    restoreBackupSettings(this, payload)
                }
                maxOf(imported, subscriptionCount) to (
                    (root.optJSONObject("settings")?.length() ?: 0) +
                        (if (root.has("routing")) 1 else 0) +
                        (if (root.has("serverMemory")) 1 else 0)
                    )
            }.getOrNull()
            val imported = result?.first ?: 0
            val settingsCount = result?.second ?: 0
            if (imported > 0 || settingsCount > 0) {
                refreshProfiles()
                Toast.makeText(
                    this,
                    "Импортировано профилей/серверов: $imported, настроек: $settingsCount",
                    Toast.LENGTH_LONG
                ).show()
            } else {
                Toast.makeText(this, "В резервной копии не найдено данных", Toast.LENGTH_LONG).show()
            }
            return
        }
        val decodedPayload = SubscriptionParser.decodePayload(payload)
        val candidateCount = SubscriptionParser.candidateCount(payload)
        val items = decodedPayload.lineSequence().map(String::trim).filter(String::isNotBlank).toList()
        if (items.size == 1 && (items[0].startsWith("http://", true) || items[0].startsWith("https://", true))) {
            importSubscription(items[0])
            return
        }
        val profiles = items.mapNotNull { VlessProfile.parse(it) }
        val isSubscription = decodedPayload != payload || candidateCount > 1 || profiles.isEmpty()
        if (isSubscription) {
            val imported = mainViewModel.importSubscription("Импортированная подписка", null, payload)
            if (candidateCount > 0) {
                refreshProfiles()
                Toast.makeText(
                    this,
                    "Импортировано $imported из $candidateCount (пропущено ${candidateCount - imported})",
                    Toast.LENGTH_LONG
                ).show()
                return
            }
            Toast.makeText(this, "Не найдены поддерживаемые профили", Toast.LENGTH_LONG).show()
            return
        }
        profiles.forEach { mainViewModel.importProfile(it.rawUri) }
        refreshProfiles()
        Toast.makeText(this, "Импортировано профилей: ${profiles.size}", Toast.LENGTH_LONG).show()
    }

    private fun importRoutingRules(payload: String, applyNow: Boolean) {
        val routes = payload.lineSequence()
            .flatMap { it.split(',', ';').asSequence() }
            .map(String::trim)
            .filter(String::isNotBlank)
            .mapNotNull { range ->
                normalizeCidrForRoute(range)
            }
            .distinct()
            .toList()
        if (routes.isEmpty()) {
            Toast.makeText(this, "В сообщении нет корректных CIDR-маршрутов", Toast.LENGTH_LONG).show()
            return
        }
        SettingsRepository(this).addExcludedRoutes(routes, applyNow)
        Toast.makeText(
            this,
            if (applyNow) "Маршруты сохранены. Переподключите VPN для применения."
            else "Маршруты добавлены",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun decodeDeepLinkPayload(payload: String): String? {
        if (payload.isBlank()) return null
        val flags = android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
        val bytes = runCatching { android.util.Base64.decode(payload, flags) }
            .recoverCatching { android.util.Base64.decode(payload, android.util.Base64.DEFAULT) }
            .getOrNull() ?: return null
        return String(bytes, Charsets.UTF_8).takeIf { it.isNotBlank() }
    }

    private fun normalizeCidrForRoute(value: String): String? {
        val trimmed = value.trim()
        val address = trimmed.substringBefore("/", "")
        val prefix = trimmed.substringAfter("/", "").toIntOrNull()
        if (address.isBlank() || prefix == null) return null
        val maxPrefix = if (address.contains(":")) 128 else 32
        if (prefix !in 0..maxPrefix) return null
        val validAddress = if (address.contains(":")) {
            runCatching { java.net.InetAddress.getByName(address).hostAddress != null }.getOrDefault(false)
        } else {
            address.split(".").size == 4 &&
                address.split(".").all { part ->
                    part.all(Char::isDigit) && part.toIntOrNull()?.let { it in 0..255 } == true
                }
        }
        return if (validAddress) "$address/$prefix" else null
    }

    private fun handleSettingsAction(action: String?) {
        when (action) {
            ACTION_OPEN_SUPPORT -> showSupport()
            ACTION_CHECK_UPDATES -> mainViewModel.checkForUpdate(true)
            ACTION_CHECK_IP -> checkIpForLeaks()
        }
    }

    private fun checkIpForLeaks() {
        if (!XrayEngine.isRunning) {
            Toast.makeText(this, "Для сравнения IP сначала подключите VPN", Toast.LENGTH_LONG).show()
            return
        }
        Toast.makeText(this, "Проверяем IP напрямую и через VPN...", Toast.LENGTH_SHORT).show()
        ioExecutor.execute {
            val connectivity = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val directNetwork = connectivity.allNetworks.firstOrNull { network ->
                connectivity.getNetworkCapabilities(network)?.let { caps ->
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                        !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                } == true
            }
            val result = runCatching {
                val directIp = directNetwork?.let { network -> fetchPublicIp(network) }
                    ?: throw IllegalStateException("Не удалось определить прямую сеть")
                val tunnelIp = fetchPublicIp(null)
                Triple(directIp, tunnelIp, directIp == tunnelIp)
            }
            runOnUiThread {
                result.fold(
                    onSuccess = { (directIp, tunnelIp, leaked) ->
                        MaterialAlertDialogBuilder(this)
                            .setTitle(if (leaked) "Возможна утечка IP" else "VPN скрывает IP")
                            .setMessage("Прямое соединение: $directIp\nЧерез VPN: $tunnelIp\n\n" +
                                if (leaked) "Адреса совпадают. Проверьте конфигурацию и DNS." else "Адреса различаются.")
                            .setPositiveButton("Готово", null)
                            .show()
                    },
                    onFailure = { error ->
                        Toast.makeText(this, "Проверка IP не удалась: ${error.message}", Toast.LENGTH_LONG).show()
                    }
                )
            }
        }
    }

    private fun fetchPublicIp(network: Network?): String {
        val clientBuilder = OkHttpClient.Builder()
            .callTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
            .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
        if (network != null) clientBuilder.socketFactory(network.socketFactory)
        val client = clientBuilder.build()
        return client.newCall(
            Request.Builder()
                .url("https://www.cloudflare.com/cdn-cgi/trace")
                .header("Cache-Control", "no-cache")
                .build()
        ).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
            response.body.string().lineSequence()
                .firstOrNull { it.startsWith("ip=") }
                ?.substringAfter("ip=")
                ?.takeIf(String::isNotBlank)
                ?: throw IllegalStateException("Сервер проверки не вернул IP")
        }
    }

    override fun onDestroy() {
        uiHandler.removeCallbacks(trafficTask)
        runCatching { unregisterReceiver(vpnStatusReceiver) }
        runCatching { unregisterReceiver(subscriptionUpdateReceiver) }
        ioExecutor.shutdown()
        super.onDestroy()
    }

    private fun importFromClipboard() {
        val value = (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
            .primaryClip
            ?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)
            ?.text
            ?.toString()
            ?.trim()
            .orEmpty()
        if (value.isBlank()) {
            Toast.makeText(this, "Буфер обмена пуст", Toast.LENGTH_LONG).show()
            return
        }

        private fun copyServerConfig(server: ServerItem) {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Goblin VPN server config", server.rawConfig))
            Toast.makeText(this, getString(R.string.server_config_copied), Toast.LENGTH_SHORT).show()
        }

        private fun shareServerConfig(server: ServerItem) {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, server.rawConfig)
            }
            startActivity(Intent.createChooser(shareIntent, getString(R.string.server_share_config)))
        }
        importDeepLinkValue(value)
    }

    private fun importProfile(value: String) {
        val profile = VlessProfile.parse(value)
        if (profile == null) {
            Toast.makeText(
                this,
                "Ссылка не распознана или протокол не поддерживается",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        mainViewModel.importProfile(value)
        refreshProfiles()
        Toast.makeText(this, "Профиль добавлен: ${profile.name}", Toast.LENGTH_SHORT).show()
    }

    private fun importSubscription(url: String) {
        val trimmed = url.trim()
        val parsedUrl = runCatching { java.net.URI(trimmed).toURL() }.getOrNull()
        if (parsedUrl?.protocol != "https" || parsedUrl.host.isBlank()) {
            Toast.makeText(this, "Введите URL подписки", Toast.LENGTH_LONG).show()
            return
        }
        getSharedPreferences("goblin_app", MODE_PRIVATE)
            .edit()
            .putString("subscription_url", trimmed)
            .apply()

        ioExecutor.execute {
            try {
                val response = httpClient.newCall(
                    Request.Builder().url(trimmed).build()
                ).execute()
                val responseCode = response.code
                val successful = response.isSuccessful
                val subscriptionUsage = SubscriptionParser.parseUserInfo(response.header("Subscription-Userinfo"))
                val body = response.use { it.body.string() }
                if (!successful) {
                    runOnUiThread {
                        Toast.makeText(this, "Ошибка подписки: $responseCode", Toast.LENGTH_LONG).show()
                    }
                    return@execute
                }

                val decoded = SubscriptionParser.decodePayload(body)
                val subscriptionName = getSharedPreferences("goblin_app", MODE_PRIVATE)
                    .getString("subscription_name", "Подписка") ?: "Подписка"
                val importedCount = mainViewModel.importSubscription(
                    subscriptionName,
                    trimmed,
                    decoded,
                    usage = subscriptionUsage
                )
                val candidateCount = SubscriptionParser.candidateCount(decoded)
                getSharedPreferences("goblin_app", MODE_PRIVATE).edit()
                    .putLong("last_subscription_refresh_millis", System.currentTimeMillis())
                    .apply()
                runOnUiThread {
                    refreshProfiles()
                    if (importedCount == 0) {
                        Toast.makeText(this, "В подписке не найдено поддерживаемых профилей", Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(
                            this,
                            "Импортировано $importedCount из $candidateCount (пропущено ${candidateCount - importedCount})",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            } catch (error: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "Не удалось загрузить подписку", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun showCrashConsent() {
        getSharedPreferences("goblin_privacy", MODE_PRIVATE)
            .edit()
            .putBoolean("consent_asked", true)
            .apply()

        MaterialAlertDialogBuilder(this)
            .setTitle("Отправка отчетов об ошибках")
            .setMessage(
                "Приложение может автоматически отправлять обезличенные отчеты об сбоях, " +
                    "версию приложения и модель сбоя. Ключи VPN, подписки, UUID и IP-адреса очищаются.\n\n" +
                    "Разрешить отправку?"
            )
            .setNegativeButton("Нет") { _, _ ->
                CrashReporter.setConsent(this, false)
            }
            .setPositiveButton("Разрешить") { _, _ ->
                CrashReporter.setConsent(this, true)
                showCrashEndpointDialog()
            }
            .setCancelable(false)
            .show()
    }

    private fun showCrashEndpointDialog() {
        val input = EditText(this)
        input.hint = "https://server.example/api/reports"
        input.setText(CrashReporter.endpoint(this))
        MaterialAlertDialogBuilder(this)
            .setTitle("Адрес сервера отчетов")
            .setMessage("Укажите HTTPS endpoint сервера-приемника")
            .setView(input)
            .setNegativeButton("Позже", null)
            .setPositiveButton("Сохранить") { _, _ ->
                val endpoint = input.text.toString().trim()
                if (endpoint.startsWith("https://", ignoreCase = true)) {
                    CrashReporter.setEndpoint(this, endpoint)
                    Toast.makeText(this, "Endpoint отчетов сохранен", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Нужен HTTPS адрес", Toast.LENGTH_LONG).show()
                }
            }
            .show()
    }

    private fun showSettings() {
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    private fun showSessionHistory() {
        val history = SessionHistory(this).all()
        if (history.isEmpty()) {
            Toast.makeText(this, "История подключений пустa", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = history.take(30).map { record ->
            val start = java.text.SimpleDateFormat(
                "dd.MM HH:mm",
                java.util.Locale.getDefault()
            ).format(java.util.Date(record.startedAt))
            val duration = record.endedAt?.let {
                ((it - record.startedAt) / 1000).coerceAtLeast(0)
            } ?: 0
            "$start · ${record.profileName} · ${duration}s · ${record.status}"
        }.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle("История подключений")
            .setItems(labels, null)
            .setNegativeButton("Закрыть", null)
            .show()
    }

    private fun showTrafficHistory(days: Int) {
        val totals = trafficHistory.totals(days)
        val upload = formatBytes(totals.uploadBytes)
        val download = formatBytes(totals.downloadBytes)
        MaterialAlertDialogBuilder(this)
            .setTitle("Трафик за $days ${if (days == 1) "день" else "дн."}")
            .setMessage("Загрузка: $upload\nСкачивание: $download")
            .setNegativeButton("Закрыть", null)
            .show()
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        if (bytes < 1024 * 1024) return "${bytes / 1024} KB"
        if (bytes < 1024 * 1024 * 1024) return "${bytes / (1024 * 1024)} MB"
        return "${bytes / (1024 * 1024 * 1024)} GB"
    }

    private fun runLeakDiagnostics() {
        Toast.makeText(this, "Проверка DNS и интернет-маршрута...", Toast.LENGTH_SHORT).show()
        ioExecutor.execute {
            val dns = runCatching {
                java.net.InetAddress.getAllByName("cloudflare.com")
                    .take(3)
                    .joinToString(", ") { it.hostAddress ?: "unknown" }
            }.getOrElse { "Ошибка: ${it.message}" }

            val http = runCatching {
                val response = httpClient.newBuilder()
                    .callTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
                    .build()
                    .newCall(Request.Builder().url("https://www.cloudflare.com/cdn-cgi/trace").build())
                    .execute()
                val body = response.body.string()
                val ip = body.lineSequence().firstOrNull { it.startsWith("ip=") }
                    ?.substringAfter("ip=")
                "HTTP ${response.code}" + if (!ip.isNullOrBlank()) " · IP $ip" else ""
            }.getOrElse { "Ошибка: ${it.message}" }

            runOnUiThread {
                val report = "DNS:\n$dns\n\nИнтернет:\n$http"
                MaterialAlertDialogBuilder(this)
                    .setTitle("Проверка утечек")
                    .setMessage(report)
                    .setNegativeButton("Закрыть", null)
                    .setPositiveButton("Скопировать") { _, _ ->
                        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Goblin VPN leak test", report))
                        Toast.makeText(this, "Результат скопирован", Toast.LENGTH_SHORT).show()
                    }
                    .show()
            }
        }
    }

    private fun showSupport() {
        val actions = arrayOf(
            "Копировать диагностику",
            "Сообщить о проблеме на GitHub",
            "Отправить диагностику серверу",
            "Настроить адрес отчетов",
            "Экспорт резервной копии",
            "Импорт резервной копии",
            "История подключений",
            "Проверка DNS и утечек",
            "Трафик за день",
            "Трафик за 7 дней",
            "Трафик за 30 дней",
            "VPN-настройки"
        )
        MaterialAlertDialogBuilder(this)
            .setTitle("Техподдержка Goblin VPN")
            .setItems(actions) { _, index ->
                when (index) {
                    0 -> copyDiagnostics()
                    1 -> openGitHubSupport()
                    2 -> sendManualDiagnostic()
                    3 -> showCrashEndpointDialog()
                    4 -> exportBackup.launch("goblin-vpn-backup.json")
                    5 -> importBackup.launch(arrayOf("application/json"))
                    6 -> showSessionHistory()
                    7 -> runLeakDiagnostics()
                    8 -> showTrafficHistory(1)
                    9 -> showTrafficHistory(7)
                    10 -> showTrafficHistory(30)
                    11 -> showVpnSettings()
                }
            }
            .setNegativeButton("Закрыть", null)
            .show()
    }

    private fun diagnosticText(): String {
        val version = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName
        }.getOrDefault("unknown")
        val status = mainViewModel.uiState.value.status
        val ping = mainViewModel.uiState.value.ping
        val xrayError = XrayEngine.lastError
        val body = buildString {
            append("Goblin VPN $version\n")
            append("Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})\n")
            append("Статус: $status\n")
            append("Проверка: $ping\n")
            if (xrayError.isNotBlank()) append("Ошибка ядра: ${CrashReporter.sanitize(xrayError)}\n")
        }
        return body
    }

    private fun copyDiagnostics() {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Goblin VPN диагностика", diagnosticText()))
        Toast.makeText(this, "Диагностика скопирована", Toast.LENGTH_SHORT).show()
    }

    private fun openGitHubSupport() {
        val issueText = Uri.encode(
            "${diagnosticText()}\n\nОпишите проблему:\n"
        )
        val uri = Uri.parse(
            "https://github.com/artembakhtarov15-byte/-1/issues/new?title=" +
                Uri.encode("Goblin VPN проблема") +
                "&body=$issueText"
        )
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
            .onFailure {
                Toast.makeText(this, "Не удалось открыть поддержку", Toast.LENGTH_LONG).show()
            }
    }

    private fun sendManualDiagnostic() {
        if (!CrashReporter.consentEnabled(this)) {
            Toast.makeText(this, "Сначала разрешите отчеты об ошибках", Toast.LENGTH_LONG).show()
            return
        }
        if (CrashReporter.endpoint(this).isBlank()) {
            showCrashEndpointDialog()
            return
        }
        CrashReporter.send(this, "manual_support", diagnosticText())
        Toast.makeText(this, "Диагностика отправлена", Toast.LENGTH_SHORT).show()
    }

    private fun showVpnSettings() {
        val prefs = getSharedPreferences("goblin_app", MODE_PRIVATE)
        val labels = arrayOf(
            "Автоподключение после запуска",
            "Блокировать IPv6",
            "Автообновление подписки",
            "Настроить обход приложений",
            "Показать историю QR",
            "Уведомления об обновлениях",
            "Отправлять отчеты об ошибках",
            "Отправить диагностику сейчас"
        )
        val checked = booleanArrayOf(
            prefs.getBoolean("auto_connect", false),
            prefs.getBoolean("block_ipv6", true),
            prefs.getBoolean("subscription_auto_refresh", false),
            false,
            false,
            prefs.getBoolean("update_notifications", false),
            CrashReporter.consentEnabled(this),
            false
        )

        MaterialAlertDialogBuilder(this)
            .setTitle("VPN-настройки")
            .setMultiChoiceItems(labels, checked) { _, index, value ->
                checked[index] = value
            }
            .setNegativeButton("Отмена", null)
            .setNeutralButton("DNS") { _, _ ->
                showDnsSettings()
            }
            .setPositiveButton("Сохранить") { _, _ ->
                prefs.edit()
                    .putBoolean("auto_connect", checked[0])
                    .putBoolean("block_ipv6", checked[1])
                    .putBoolean("subscription_auto_refresh", checked[2])
                    .apply()
                if (checked[2]) {
                    val request = PeriodicWorkRequestBuilder<SubscriptionRefreshWorker>(6, TimeUnit.HOURS)
                        .setConstraints(
                            Constraints.Builder()
                                .setRequiredNetworkType(NetworkType.CONNECTED)
                                .build()
                        )
                        .build()
                    WorkManager.getInstance(this)
                        .enqueueUniquePeriodicWork(
                            "subscription_refresh",
                            ExistingPeriodicWorkPolicy.UPDATE,
                            request
                        )
                } else {
                    WorkManager.getInstance(this).cancelUniqueWork("subscription_refresh")
                }
                Toast.makeText(this, "Настройки VPN сохранены", Toast.LENGTH_SHORT).show()
                if (checked[3]) showExcludedAppsDialog()
                if (checked[4]) showQrHistory()
                if (checked[5]) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        enableUpdateNotifications()
                    }
                } else {
                    disableUpdateNotifications()
                }
                if (checked[6]) {
                    CrashReporter.setConsent(this, true)
                    if (CrashReporter.endpoint(this).isBlank()) {
                        showCrashEndpointDialog()
                    }
                } else {
                    CrashReporter.setConsent(this, false)
                }
                if (checked[7]) {
                    if (CrashReporter.consentEnabled(this) &&
                        CrashReporter.endpoint(this).isNotBlank()
                    ) {
                        CrashReporter.send(
                            this,
                            "manual_diagnostic",
                            "User requested diagnostic report",
                            null
                        )
                        Toast.makeText(this, "Диагностика отправлена", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(
                            this,
                            "Нужны согласие и HTTPS endpoint приемника отчетов",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
            .show()
    }

    private fun showQrHistory() {
        val history = profileStore.qrHistory()
        if (history.isEmpty()) {
            Toast.makeText(this, "История QR пуста", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = history.mapIndexed { index, value ->
            val profile = VlessProfile.parse(value)
            "${index + 1}. ${profile?.name ?: value.take(48)}"
        }.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle("История QR")
            .setItems(labels) { _, index ->
                importProfile(history[index])
                importProfile(history[index])
            }
            .setNegativeButton("Закрыть", null)
            .show()
    }

    private fun showExcludedAppsDialog() {
        val prefs = getSharedPreferences("goblin_app", MODE_PRIVATE)
        val saved = prefs.getStringSet("excluded_apps", emptySet()) ?: emptySet()
        val apps = packageManager.getInstalledApplications(0)
            .filter { (it.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) == 0 }
            .distinctBy { it.packageName }
            .sortedBy { it.loadLabel(packageManager).toString().lowercase() }
        val labels = apps.map { it.loadLabel(packageManager).toString() }.toTypedArray()
        val packageNames = apps.map { it.packageName }
        val checked = packageNames.map { saved.contains(it) }.toBooleanArray()

        MaterialAlertDialogBuilder(this)
            .setTitle("Не пропускать через VPN")
            .setMultiChoiceItems(labels, checked) { _, index, value ->
                checked[index] = value
            }
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Сохранить") { _, _ ->
                val excluded = packageNames.filterIndexed { index, _ -> checked[index] }.toSet()
                prefs.edit().putStringSet("excluded_apps", excluded).apply()
                Toast.makeText(this, "Приложения сохранены", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun enableUpdateNotifications() {
        getSharedPreferences("goblin_app", MODE_PRIVATE)
            .edit()
            .putBoolean("update_notifications", true)
            .apply()

        val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(12, TimeUnit.HOURS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "update_check",
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
        Toast.makeText(this, "Уведомления об обновлениях включены", Toast.LENGTH_SHORT).show()
    }

    private fun disableUpdateNotifications() {
        getSharedPreferences("goblin_app", MODE_PRIVATE)
            .edit()
            .putBoolean("update_notifications", false)
            .apply()
        WorkManager.getInstance(this).cancelUniqueWork("update_check")
        Toast.makeText(this, "Уведомления об обновлениях выключены", Toast.LENGTH_SHORT).show()
    }

    private fun showDnsSettings() {
        val prefs = getSharedPreferences("goblin_app", MODE_PRIVATE)
        val options = arrayOf("Cloudflare 1.1.1.1", "Google 8.8.8.8", "Quad9 9.9.9.9")
        val primary = prefs.getString("dns_primary", "1.1.1.1")
        val selected = when (primary) {
            "8.8.8.8" -> 1
            "9.9.9.9" -> 2
            else -> 0
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("DNS-сервер")
            .setSingleChoiceItems(options, selected) { dialog, index ->
                val dns = when (index) {
                    1 -> "8.8.8.8" to "8.8.4.4"
                    2 -> "9.9.9.9" to "149.112.112.112"
                    else -> "1.1.1.1" to "1.0.0.1"
                }
                prefs.edit()
                    .putString("dns_primary", dns.first)
                    .putString("dns_secondary", dns.second)
                    .apply()
                dialog.dismiss()
                Toast.makeText(this, "DNS сохранён", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun startVerifiedApkDownload(url: String, expectedSha256: String, tag: String) {
        if (url.isBlank() || !expectedSha256.matches(Regex("(?i)[0-9a-f]{64}"))) {
            Toast.makeText(this, R.string.update_invalid_link, Toast.LENGTH_LONG).show()
            return
        }
        Toast.makeText(this, getString(R.string.update_downloading, tag), Toast.LENGTH_LONG).show()
        ioExecutor.execute {
            val updateDirectory = File(cacheDir, "updates").apply { mkdirs() }
            val temporaryFile = File(updateDirectory, "Goblin-VPN-$tag.apk.part")
            val apkFile = File(updateDirectory, "Goblin-VPN-$tag.apk")
            try {
                val response = httpClient.newCall(Request.Builder().url(url).build()).execute()
                response.use { result ->
                    if (!result.isSuccessful) {
                        throw UpdateDownloadFailure(R.string.update_http_error, result.code.toString())
                    }
                    val body = result.body
                    val contentLength = body.contentLength()
                    if (contentLength > 500L * 1024 * 1024) {
                        throw UpdateDownloadFailure(R.string.update_size_error)
                    }
                    val digest = MessageDigest.getInstance("SHA-256")
                    var written = 0L
                    body.byteStream().use { input ->
                        FileOutputStream(temporaryFile).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                written += count
                                if (written > 500L * 1024 * 1024) {
                                    throw UpdateDownloadFailure(R.string.update_size_error)
                                }
                                digest.update(buffer, 0, count)
                                output.write(buffer, 0, count)
                            }
                        }
                    }
                    val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
                    if (!actualSha256.equals(expectedSha256, ignoreCase = true)) {
                        throw UpdateDownloadFailure(R.string.update_checksum_mismatch)
                    }
                    if (!ReleaseIntegrity.downloadedApkCertificateMatches(this, temporaryFile)) {
                        throw UpdateDownloadFailure(R.string.update_signature_mismatch)
                    }
                }
                if (apkFile.exists()) apkFile.delete()
                if (!temporaryFile.renameTo(apkFile)) {
                    throw UpdateDownloadFailure(R.string.update_save_error)
                }
                val apkUri = FileProvider.getUriForFile(this, "$packageName.fileprovider", apkFile)
                runOnUiThread { openApkInstaller(apkUri) }
            } catch (error: Exception) {
                temporaryFile.delete()
                apkFile.delete()
                runOnUiThread {
                    val message = if (error is UpdateDownloadFailure) {
                        error.argument?.let { getString(error.messageResource, it) }
                            ?: getString(error.messageResource)
                    } else {
                        getString(R.string.update_verification_error, error.message ?: error.javaClass.simpleName)
                    }
                    Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun openApkInstaller(uri: Uri) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, R.string.update_installer_error, Toast.LENGTH_LONG).show()
        }
    }

    private fun selectBestServer() {
        val profiles = profileStore.all()
        if (profiles.isEmpty()) {
            mainViewModel.setPing("Пинг: нет сохранённых серверов")
            return
        }
        mainViewModel.setPing("Поиск лучшего сервера...")
        ioExecutor.execute {
            var best: VlessProfile? = null
            var bestLatency = Long.MAX_VALUE
            profiles.forEach { profile ->
                val started = System.nanoTime()
                val latency = runCatching {
                    Socket().use { socket ->
                        socket.connect(InetSocketAddress(profile.host, profile.port), 3000)
                        ((System.nanoTime() - started) / 1_000_000).coerceAtLeast(1)
                    }
                }.getOrNull()
                if (latency != null && latency < bestLatency) {
                    bestLatency = latency
                    best = profile
                }
            }
            runOnUiThread {
                val selected = best
                if (selected == null) {
                    mainViewModel.setPing("Пинг: доступных серверов нет")
                } else {
                    val index = profiles.indexOf(selected)
                    mainViewModel.selectProfile(selected.rawUri)
                    mainViewModel.setPing("Лучший сервер: ${selected.name} · ${bestLatency} мс")
                }
            }
        }
    }

    private fun checkVpnPing() {
        mainViewModel.setPing("Проверка реального интернета...")

        ioExecutor.execute {
            val started = System.nanoTime()
            val result = runCatching {
                val response = httpClient.newBuilder()
                    .callTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
                    .connectTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
                    .readTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
                    .build()
                    .newCall(
                        Request.Builder()
                            .url("https://www.cloudflare.com/cdn-cgi/trace")
                            .header("Cache-Control", "no-cache")
                            .build()
                    )
                    .execute()
                if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
                val body = response.body.string()
                val latency = ((System.nanoTime() - started) / 1_000_000).coerceAtLeast(1)
                latency to body
            }
            runOnUiThread {
                result.fold(
                    onSuccess = { (milliseconds, body) ->
                        val ip = body.lineSequence()
                            .firstOrNull { it.startsWith("ip=") }
                            ?.substringAfter("ip=")
                        mainViewModel.setPing("VPN работает: $milliseconds мс${if (ip.isNullOrBlank()) "" else " · IP $ip"}")
                    },
                    onFailure = {
                        mainViewModel.setPing("VPN не даёт интернет · проверьте профиль")
                        mainViewModel.setVpnStatus(false, "Нет интернет-доступа")
                    }
                )
            }
        }
    }

    private fun checkAllSubscriptionServers(subscriptionId: String) {
        val subscription = mainViewModel.uiState.value.subscriptionProfiles
            .firstOrNull { it.id == subscriptionId }
        if (subscription == null || subscription.servers.isEmpty()) {
            Toast.makeText(this, "В подписке нет серверов для проверки", Toast.LENGTH_SHORT).show()
            return
        }
        mainViewModel.setPing("Проверяем ${subscription.servers.size} серверов...")
        ioExecutor.execute {
            val results = subscription.servers.map { server ->
                val started = System.nanoTime()
                val ping = runCatching {
                    Socket().use { socket ->
                        socket.connect(InetSocketAddress(server.host, server.port), 2500)
                        ((System.nanoTime() - started) / 1_000_000).toInt().coerceAtLeast(1)
                    }
                }.getOrNull()
                server.id to ping
            }
            runOnUiThread {
                mainViewModel.updateServerPings(
                    subscriptionId,
                    results.associate { (id, ping) -> id to (ping ?: -1) }
                )
                val refreshed = mainViewModel.uiState.value.subscriptionProfiles
                    .firstOrNull { it.id == subscriptionId } ?: return@runOnUiThread
                results.forEach { (id, ping) ->
                    serverFailureCounts[id] = if (ping == null) {
                        (serverFailureCounts[id] ?: 0) + 1
                    } else 0
                }
                val active = refreshed.servers.firstOrNull { it.id == refreshed.activeServerId }
                val available = refreshed.servers
                    .filter { results.firstOrNull { result -> result.first == it.id }?.second != null }
                    .sortedBy { server -> results.first { it.first == server.id }.second }
                val best = available.firstOrNull()

                when {
                    active?.name.equals("Автовыбор", ignoreCase = true) && best != null -> {
                        mainViewModel.selectServer(subscriptionId, best.id)
                        mainViewModel.setPing("Автовыбор: ${best.name}, ${best.pingMs ?: "?"} ms")
                    }
                    active != null && (serverFailureCounts[active.id] ?: 0) >= 3 && best != null -> {
                        mainViewModel.selectServer(subscriptionId, best.id)
                        serverFailureCounts[active.id] = 0
                        Toast.makeText(this, "Сервер недоступен. Переключено на ${best.name}", Toast.LENGTH_LONG).show()
                        mainViewModel.setPing("Failover: ${best.name} · ${best.pingMs} ms")
                    }
                    else -> mainViewModel.setPing("Проверено серверов: ${results.size}, доступно: ${available.size}")
                }
            }
        }
    }

    private fun refreshProfiles() {
        mainViewModel.refreshProfiles()
    }

    private fun deleteSelectedProfile() {
        val profile = selectedProfile()
        if (profile == null) {
            Toast.makeText(this, "Нет профиля для удаления", Toast.LENGTH_SHORT).show()
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Удалить профиль?")
            .setMessage(profile.name)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Удалить") { _, _ ->
                mainViewModel.deleteSelectedProfile()
                refreshProfiles()
                getSharedPreferences("goblin_app", MODE_PRIVATE)
                    .edit()
                    .remove("selected_profile_uri")
                    .apply()
                Toast.makeText(this, "Профиль удалён", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun restartVpnWithConfig(rawConfig: String) {
        val profile = VlessProfile.parse(rawConfig) ?: return
        if (VpnService.prepare(this) != null) {
            requestVpnPermission()
            return
        }
        val restart = {
            startService(
                Intent(this, GoblinVpnService::class.java)
                    .putExtra(GoblinVpnService.EXTRA_PROFILE, profile.rawUri)
            )
            mainViewModel.setVpnStatus(false, "Подключение...")
        }
        if (XrayEngine.isRunning) {
            startService(Intent(this, GoblinVpnService::class.java).setAction(GoblinVpnService.ACTION_STOP))
            uiHandler.postDelayed(restart, 300)
        } else {
            restart()
        }
    }

    private fun refreshSavedSubscription() {
        val url = getSharedPreferences("goblin_app", MODE_PRIVATE)
            .getString("subscription_url", "")
            .orEmpty()
        if (url.isBlank()) {
            Toast.makeText(this, "Сначала импортируйте подписку по URL", Toast.LENGTH_LONG).show()
            return
        }
        importSubscription(url)
    }

    private fun selectedProfile(): VlessProfile? {
        val viewModelProfile = mainViewModel.selectedProfile()
        if (viewModelProfile != null) return viewModelProfile
        val profiles = profileStore.all()
        if (profiles.isEmpty()) return null
        return mainViewModel.selectedProfile() ?: profiles.firstOrNull()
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
        mainViewModel.setVpnStatus(false, "Подключение...")
    }

    private fun stopVpn() {
        val intent = Intent(this, GoblinVpnService::class.java)
            .setAction(GoblinVpnService.ACTION_STOP)
        startService(intent)
        mainViewModel.setVpnStatus(false, "Отсоединён")
    }

    private fun refreshStatus() {
        mainViewModel.setVpnStatus(XrayEngine.isRunning, if (XrayEngine.isRunning) "Подключено" else "Отсоединён")
        mainViewModel.setVpnStatus(XrayEngine.isRunning, if (XrayEngine.isRunning) "Подключено" else "Отсоединён")
    }
}
