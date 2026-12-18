package com.goblinvpn

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.service.quicksettings.TileService
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

private val GoblinColors = darkColorScheme(
    primary = Color(0xFF9AFF5A),
    onPrimary = Color(0xFF14200D),
    secondary = Color(0xFFB7D99A),
    background = Color(0xFF0B100D),
    surface = Color(0xFF151D17),
    surfaceVariant = Color(0xFF202A22),
    onBackground = Color(0xFFE7EEE7),
    onSurface = Color(0xFFE7EEE7),
    onSurfaceVariant = Color(0xFFB6C2B7),
    error = Color(0xFFFF6B6B)
)
private val LocalSettingVibration = compositionLocalOf { true }

class SettingsActivity : androidx.activity.ComponentActivity() {
    private val settingsViewModel by viewModels<SettingsViewModel> {
        SettingsViewModelFactory(SettingsRepository(applicationContext))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val state by settingsViewModel.uiState.collectAsState()
            CompositionLocalProvider(LocalSettingVibration provides state.vibration) {
                MaterialTheme(colorScheme = settingsColorScheme(state, this)) {
                    AppLockGate { SettingsNavigation(settingsViewModel, state) }
                }
            }
        }
    }
}

@Composable
private fun SettingsNavigation(viewModel: SettingsViewModel, state: SettingsUiState) {
    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = "settings") {
        composable("settings") {
            SettingsHome(navController, state, viewModel)
        }
        composable("proxy") { ProxySettings(navController, state, viewModel) }
        composable("appearance") { AppearanceSettings(navController, state, viewModel) }
        composable("connection") { ConnectionSettings(navController, state, viewModel) }
        composable("tunnel") { TunnelSettings(navController, state, viewModel) }
        composable("providers") { ProviderSettings(navController, state, viewModel) }
        composable("ping") { PingSettings(navController, state, viewModel) }
        composable("about") { AboutSettings(navController) }
        composable("schemes") { SchemeSettings(navController) }
        composable("backup") { BackupSettings(navController) }
        composable("rate") { RateSettings(navController) }
        composable("advanced") { AdvancedSettings(navController, state, viewModel) }
        composable("logs") { LogSettings(navController, state, viewModel) }
        composable("icons") { AppIconSettings(navController, state, viewModel) }
        composable("language") { LanguageSettings(navController, state, viewModel) }
        composable("excluded-routes") { ExcludedRoutesSettings(navController, state, viewModel) }
    }
}

@Composable
private fun settingsColorScheme(state: SettingsUiState, context: Context) =
    when {
        state.materialYou && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (state.theme == "Светлая" || (state.theme == "Авто" && !isSystemInDarkTheme())) {
                dynamicLightColorScheme(context)
            } else {
                dynamicDarkColorScheme(context)
            }
        state.theme == "Светлая" -> lightColorScheme(
            primary = Color(0xFF426B35),
            secondary = Color(0xFF526B48),
            background = Color(0xFFF4F7F1),
            surface = Color.White,
            surfaceVariant = Color(0xFFE6EBE1),
            onBackground = Color(0xFF172016),
            onSurface = Color(0xFF172016),
            onSurfaceVariant = Color(0xFF536151)
        )
        state.theme == "Тёмная" -> darkColorScheme(primary = Color(0xFF80D8FF))
        state.theme == "Авто" && !isSystemInDarkTheme() -> lightColorScheme()
        else -> GoblinColors
    }.let { colors ->
        if (state.amoledBlack && (state.theme != "Светлая") &&
            !(state.theme == "Авто" && !isSystemInDarkTheme())
        ) {
            colors.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceVariant = Color(0xFF101010)
            )
        } else {
            colors
        }
    }

@Composable
private fun SettingsHome(
    navController: NavHostController,
    state: SettingsUiState,
    viewModel: SettingsViewModel
) {
    val context = LocalContext.current
    var showResetDialog by rememberSaveable { mutableStateOf(false) }
    var appLockEnabled by remember { mutableStateOf(SecureSettings.hasAppPin(context)) }
    var showCreatePinDialog by remember { mutableStateOf(false) }
    var showDisablePinDialog by remember { mutableStateOf(false) }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var currentPin by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }
    SettingsPage(stringResource(R.string.settings_title), navController, showBack = false) {
        SettingsSection(stringResource(R.string.settings_proxy_section)) {
            SettingsItem(
                title = stringResource(R.string.settings_proxy_apps),
                summary = stringResource(
                    if (state.appProxyEnabled) R.string.settings_connected_app_proxy
                    else R.string.settings_disabled_app_proxy
                ) + "  ›",
                onClick = { navController.navigate("proxy") }
            )
        }
        SettingsSection(stringResource(R.string.settings_appearance_section)) {
            SettingsItem(
                title = stringResource(R.string.settings_appearance),
                summary = "${state.theme}  ›",
                onClick = { navController.navigate("appearance") }
            )
        }
        SettingsSection(stringResource(R.string.settings_connection_section)) {
            SettingsItem(
                title = stringResource(R.string.settings_connection),
                summary = "${stringResource(R.string.settings_short_configure)}  ›",
                onClick = { navController.navigate("connection") }
            )
        }
        SettingsSection(stringResource(R.string.settings_tunnel_section)) {
            SettingsItem(
                title = stringResource(R.string.settings_tunnel),
                summary = "${stringResource(R.string.settings_short_configure)}  ›",
                onClick = { navController.navigate("tunnel") }
            )
        }
        SettingsSection(stringResource(R.string.settings_providers_section)) {
            SettingsItem(
                title = stringResource(R.string.settings_providers),
                summary = "${state.provider}  ›",
                onClick = { navController.navigate("providers") }
            )
            SettingsItem(
                title = stringResource(R.string.settings_ping),
                summary = "${state.pingProvider}  ›",
                onClick = { navController.navigate("ping") }
            )
        }
        SettingsSection(stringResource(R.string.settings_app_section)) {
            SettingsItem(
                title = stringResource(R.string.settings_about),
                summary = "Goblin VPN  ›",
                onClick = { navController.navigate("about") }
            )
            SettingsItem(
                title = stringResource(R.string.settings_url_schemes),
                summary = "goblin://  ›",
                onClick = { navController.navigate("schemes") }
            )
            SettingsItem(
                title = stringResource(R.string.settings_backup),
                summary = "›",
                onClick = { navController.navigate("backup") }
            )
            SettingsItem(
                title = stringResource(R.string.settings_rate),
                summary = "›",
                onClick = { navController.navigate("rate") }
            )
        }
        SettingsSection(stringResource(R.string.app_lock_section)) {
            SettingsToggle(
                title = stringResource(R.string.app_lock_toggle),
                subtitle = stringResource(R.string.app_lock_summary),
                checked = appLockEnabled,
                onCheckedChange = { enabled ->
                    pinError = false
                    if (enabled) {
                        newPin = ""
                        confirmPin = ""
                        showCreatePinDialog = true
                    } else {
                        currentPin = ""
                        showDisablePinDialog = true
                    }
                }
            )
        }
        SettingsSection(stringResource(R.string.settings_performance_section)) {
            SettingsItem(
                title = stringResource(R.string.settings_advanced),
                summary = "${state.core}  ›",
                onClick = { navController.navigate("advanced") }
            )
            SettingsToggle(
                title = "Отключать при блокировке",
                subtitle = "Разрывать при блокировке экрана",
                checked = state.disconnectOnLock,
                onCheckedChange = viewModel::setDisconnectOnLock
            )
            SettingsToggle(
                title = "Мониторинг памяти",
                subtitle = "Показывать на главном экране",
                checked = state.memoryMonitoring,
                onCheckedChange = viewModel::setMemoryMonitoring
            )
        }
        SettingsSection(stringResource(R.string.settings_debug_section)) {
            SettingsItem(
                title = stringResource(R.string.settings_logs),
                summary = "${state.logLevel} • ${state.logDuration}  ›",
                onClick = { navController.navigate("logs") }
            )
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { showResetDialog = true },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                containerColor = Color(0xFF512522),
                contentColor = Color(0xFFFFB4AB)
            )
        ) {
            Text(stringResource(R.string.settings_reset))
        }
        Spacer(Modifier.height(20.dp))
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Сбросить настройки?") },
            text = { Text("Все параметры настроек будут возвращены к значениям по умолчанию. Профили VPN не будут удалены.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.reset()
                    AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
                    showResetDialog = false
                }) {
                    Text("Сбросить", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Отмена")
                }
            }
        )
    }
    if (showCreatePinDialog) {
        AlertDialog(
            onDismissRequest = { showCreatePinDialog = false },
            title = { Text(stringResource(R.string.app_lock_create_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.app_lock_create_help))
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { value ->
                            if (value.length <= 6 && value.all { it in '0'..'9' }) {
                                newPin = value
                                pinError = false
                            }
                        },
                        label = { Text(stringResource(R.string.app_lock_pin)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { value ->
                            if (value.length <= 6 && value.all { it in '0'..'9' }) {
                                confirmPin = value
                                pinError = false
                            }
                        },
                        label = { Text(stringResource(R.string.app_lock_confirm_pin)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    if (pinError) {
                        Text(
                            stringResource(R.string.app_lock_pin_mismatch),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newPin.length !in 4..6 || newPin != confirmPin) {
                        pinError = true
                    } else {
                        SecureSettings.setAppPin(context, newPin)
                        appLockEnabled = true
                        showCreatePinDialog = false
                        newPin = ""
                        confirmPin = ""
                        AppLockSession.pinEnabled()
                    }
                }) { Text(stringResource(R.string.app_lock_enable)) }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePinDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
    if (showDisablePinDialog) {
        AlertDialog(
            onDismissRequest = { showDisablePinDialog = false },
            title = { Text(stringResource(R.string.app_lock_disable_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = currentPin,
                        onValueChange = { value ->
                            if (value.length <= 6 && value.all { it in '0'..'9' }) {
                                currentPin = value
                                pinError = false
                            }
                        },
                        label = { Text(stringResource(R.string.app_lock_pin)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    if (pinError) {
                        Text(
                            stringResource(R.string.app_lock_invalid_pin),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (SecureSettings.verifyAppPin(context, currentPin)) {
                        SecureSettings.clearAppPin(context)
                        appLockEnabled = false
                        showDisablePinDialog = false
                        currentPin = ""
                        AppLockSession.pinDisabled()
                    } else {
                        currentPin = ""
                        pinError = true
                    }
                }) { Text(stringResource(R.string.app_lock_disable)) }
            },
            dismissButton = {
                TextButton(onClick = { showDisablePinDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun ProxySettings(
    navController: NavHostController,
    state: SettingsUiState,
    viewModel: SettingsViewModel
) {
    val context = LocalContext.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val apps = remember(context) {
        context.packageManager.getInstalledApplications(0)
            .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 && it.packageName != context.packageName }
            .distinctBy { it.packageName }
            .sortedBy { it.loadLabel(context.packageManager).toString().lowercase() }
    }
    SettingsPage("Прокси по приложениям", navController) {
        SettingsToggle(
            title = "Включить прокси по приложениям",
            subtitle = "Маршрутизация трафика по приложениям",
            checked = state.appProxyEnabled,
            onCheckedChange = viewModel::setAppProxyEnabled
        )
        if (state.appProxyEnabled) {
            InfoCard("Выбрано приложений: ${state.proxiedApps.size}. Изменения маршрутизации применятся при следующем подключении.")
            SettingsSection("ПРИЛОЖЕНИЯ") {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Поиск приложений") },
                    singleLine = true
                )
                apps.filter { app ->
                    app.loadLabel(context.packageManager).toString().contains(searchQuery, ignoreCase = true) ||
                        app.packageName.contains(searchQuery, ignoreCase = true)
                }.forEach { app ->
                    val label = app.loadLabel(context.packageManager).toString()
                    val checked = app.packageName in state.proxiedApps
                    val icon = remember(app.packageName) {
                        app.loadIcon(context.packageManager).toBitmap(48, 48).asImageBitmap()
                    }
                    AppSelectionItem(label, icon, checked) { selected ->
                        val packages = state.proxiedApps.toMutableSet()
                        if (selected) packages.add(app.packageName) else packages.remove(app.packageName)
                        viewModel.setProxiedApps(packages)
                    }
                }
            }
        } else {
            InfoCard("Включите режим, чтобы выбрать приложения, трафик которых будет направляться через VPN.")
        }
    }
}

@Composable
private fun AppearanceSettings(
    navController: NavHostController,
    state: SettingsUiState,
    viewModel: SettingsViewModel
) {
    SettingsPage("Оформление", navController, doneButton = true) {
        AppearancePreview()
        SettingsSection("ТЕМА") {
            listOf(
                Triple("Авто", "Следует за системной темой", Color(0xFF778079)),
                Triple("Зелёная", "Тёмный лес с зелёным акцентом", Color(0xFF9AFF5A)),
                Triple("Светлая", "Светлый режим с мягкими цветами", Color(0xFFF4F7F1)),
                Triple("Тёмная", "Чистый тёмный с голубым акцентом", Color(0xFF80D8FF))
            ).forEach { (name, description, color) ->
                ThemeOptionItem(name, description, color, state.theme == name) {
                    viewModel.setTheme(name)
                }
            }
        }
        SettingsSection("ДОПОЛНИТЕЛЬНО") {
            SettingsToggle(
                "Material You",
                "Использовать цвета обоев системы",
                state.materialYou
            ) { viewModel.setBooleanOption(SettingsKeys.MATERIAL_YOU, it) }
            SettingsToggle(
                "AMOLED чёрный",
                "Чистый чёрный фон — экономит заряд на OLED",
                state.amoledBlack
            ) { viewModel.setBooleanOption(SettingsKeys.AMOLED_BLACK, it) }
        }
        SettingsSection("РАЗМЕР ТЕКСТА") {
            Text(
                "Съешь ещё этих мягких французских булок",
                fontSize = (12 + state.textSize * 2).sp,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
            )
            Slider(
                value = state.textSize.toFloat(),
                onValueChange = { viewModel.setIntOption(SettingsKeys.TEXT_SIZE, it.toInt()) },
                valueRange = 0f..2f,
                steps = 1
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Меньше", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                Text("Обычный", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                Text("Больше", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }
        }
        SettingsSection("СТИЛЬ ПОДКЛЮЧЕНИЯ") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("Классический", "Компактный").forEach { style ->
                    ChoiceCard(
                        title = style,
                        selected = state.connectionStyle == style,
                        modifier = Modifier.weight(1f)
                    ) {
                        viewModel.setStringOption(SettingsKeys.CONNECTION_STYLE, style)
                    }
                }
            }
            SettingsToggle(
                "Закрепить кнопку подключения",
                "В классическом режиме прокручивается только список серверов. Выключите, чтобы прокручивать весь экран.",
                state.pinConnectButton
            ) { viewModel.setBooleanOption(SettingsKeys.PIN_CONNECT_BUTTON, it) }
        }
        SettingsSection("ПЕРСОНАЛИЗАЦИЯ") {
            SettingsItem("Язык", "${state.language}  ›") {
                navController.navigate("language")
            }
            SettingsItem("Иконка приложения", "${state.appIcon}  ›") {
                navController.navigate("icons")
            }
            SettingsToggle(
                "Вибрация",
                "Виброотклик при нажатиях и действиях",
                state.vibration
            ) { viewModel.setBooleanOption(SettingsKeys.VIBRATION, it) }
        }
    }
}

@Composable
private fun ConnectionSettings(
    navController: NavHostController,
    state: SettingsUiState,
    viewModel: SettingsViewModel
) {
    val context = LocalContext.current
    SettingsPage("Соединение", navController, doneButton = true) {
        SettingsSection("ПЛИТКА В ШТОРКЕ") {
            SettingsItem(
                "Добавить Goblin VPN в шторку",
                "Подключение и отключение без открытия приложения  ›"
            ) {
                requestQuickSettingsTile(context)
            }
            SettingsToggle(
                "Сервер и статус",
                "Выключите, чтобы оставить только название Goblin VPN в плитке",
                state.tileShowStatus
            ) {
                viewModel.setBooleanOption(SettingsKeys.TILE_SHOW_STATUS, it)
                TileService.requestListeningState(
                    context,
                    ComponentName(context, GoblinTileService::class.java)
                )
            }
        }
        SettingsSection("ПОВЕДЕНИЕ ПРИЛОЖЕНИЯ") {
            SettingsToggle(
                "Автоподключение",
                "Подключаться при запуске приложения",
                state.autoConnect,
                viewModel::setAutoConnect
            )
            SettingsToggle(
                "Автоподключение при загрузке устройства",
                "Подключаться после включения устройства",
                state.autoConnectOnBoot
            ) { viewModel.setBooleanOption(SettingsKeys.AUTO_CONNECT_ON_BOOT, it) }
            SettingsToggle(
                "Kill Switch",
                "Блокировать интернет без туннеля",
                state.killSwitch
            ) { viewModel.setBooleanOption(SettingsKeys.KILL_SWITCH, it) }
            if (state.killSwitch) {
                InfoCard("Включите «Always-on VPN» и «Блокировать подключения без VPN» в системных настройках Android. Kill Switch контролируется системой.")
                SettingsItem("Настроить Kill Switch Android", "Открыть системные настройки  ›") {
                    runCatching { context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS)) }
                        .onFailure {
                            Toast.makeText(context, "Не удалось открыть настройки VPN", Toast.LENGTH_LONG).show()
                        }
                }
            }
            SettingsItem("Исключить из оптимизации батареи", "Открыть настройки  ›") {
                val powerManager = context.getSystemService(android.os.PowerManager::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                    powerManager?.isIgnoringBatteryOptimizations(context.packageName) != true
                ) {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:${context.packageName}")
                            )
                        )
                    }.onFailure {
                        Toast.makeText(context, "Не удалось открыть настройки батареи", Toast.LENGTH_LONG).show()
                    }
                } else {
                    Toast.makeText(context, "Исключение уже разрешено", Toast.LENGTH_SHORT).show()
                }
            }
            SettingsToggle(
                "Разрешить LAN подключения",
                "Исключить локальную сеть из туннеля",
                state.allowLan
            ) { viewModel.setBooleanOption(SettingsKeys.ALLOW_LAN, it) }
            SettingsToggle(
                "Доступ через хотспот",
                "Привязать SOCKS5/HTTP прокси к 0.0.0.0",
                state.hotspotAccess
            ) { viewModel.setBooleanOption(SettingsKeys.HOTSPOT_ACCESS, it) }
            SettingsToggle(
                "LAN через прокси",
                "Направить локальный трафик через прокси",
                state.lanViaProxy
            ) { viewModel.setBooleanOption(SettingsKeys.LAN_VIA_PROXY, it) }
        }
        SettingsSection("ДОПОЛНИТЕЛЬНО") {
            SettingsToggle(
                "Автообновление подписки",
                "Периодически обновлять подписку",
                state.autoRefreshSubscription,
                viewModel::setAutoRefreshSubscription
            )
            if (state.autoRefreshSubscription) {
                SettingsSection("ИНТЕРВАЛ ОБНОВЛЕНИЯ") {
                    listOf(1, 6, 12, 24).forEach { hours ->
                        ChoiceItem(
                            title = "Каждые $hours ч",
                            selected = state.subscriptionRefreshHours == hours
                        ) {
                            viewModel.setSubscriptionRefreshHours(hours)
                        }
                    }
                }
            }
        }
        SettingsSection("ДИАГНОСТИКА") {
            SettingsItem("Проверить IP и утечки", "Проверить  ›") {
                openMainScreen(context, MainActivity.ACTION_CHECK_IP)
            }
        }
        SettingsSection("ПРОВАЙДЕРЫ") {
            SettingsItem(
                "Настройки провайдеров",
                "${state.provider}  ›",
                onClick = { navController.navigate("providers") }
            )
            SettingsItem(
                "Настройки пинга",
                "${state.pingProvider}  ›",
                onClick = { navController.navigate("ping") }
            )
        }
    }
}

@Composable
private fun TunnelSettings(
    navController: NavHostController,
    state: SettingsUiState,
    viewModel: SettingsViewModel
) {
    val context = LocalContext.current
    SettingsPage("Туннель", navController, doneButton = true) {
        SettingsSection("РЕЖИМ ТУННЕЛЯ") {
            DropdownSetting("Режим туннеля", state.tunnelMode, listOf("TUN + Proxy", "TUN", "Proxy-only")) {
                viewModel.setStringOption(SettingsKeys.TUNNEL_MODE, it)
            }
            SettingsToggle(
                "Профили маршрутизации",
                "Включить расширенные настройки маршрутизации",
                state.routingProfilesEnabled
            ) { viewModel.setBooleanOption(SettingsKeys.ROUTING_PROFILES_ENABLED, it) }
            SettingsToggle(
                "Скорость в уведомлении",
                "Показывать скорость загрузки/отдачи в уведомлении",
                state.notificationSpeed
            ) { viewModel.setBooleanOption(SettingsKeys.NOTIFICATION_SPEED, it) }
            SettingsToggle(
                "Держать устройство активным",
                "Удерживать wakelock во время работы. Нужно на Xiaomi/HyperOS",
                state.keepAwake
            ) { viewModel.setBooleanOption(SettingsKeys.KEEP_AWAKE, it) }
            SettingsToggle(
                "Фрагментирование",
                "Обход DPI через фрагментацию пакетов",
                state.fragmentation
            ) { viewModel.setBooleanOption(SettingsKeys.FRAGMENTATION, it) }
            SettingsToggle(
                "Мультиплексирование (Mux)",
                "Объединение соединений в один канал",
                state.mux
            ) { viewModel.setBooleanOption(SettingsKeys.MUX, it) }
        }
        SettingsSection("СЕТЬ") {
            DropdownSetting("Тип IP", state.ipType, listOf("Авто", "IPv4", "IPv6")) {
                viewModel.setStringOption(SettingsKeys.IP_TYPE, it)
            }
            DropdownSetting(
                "DNS",
                state.dnsMode,
                listOf("Внутренний (скрытый)", "Cloudflare", "Google", "Quad9")
            ) { mode ->
                viewModel.setStringOption(SettingsKeys.DNS_MODE, mode)
                when (mode) {
                    "Cloudflare" -> viewModel.setDns("1.1.1.1", "1.0.0.1")
                    "Google" -> viewModel.setDns("8.8.8.8", "8.8.4.4")
                    "Quad9" -> viewModel.setDns("9.9.9.9", "149.112.112.112")
                }
            }
            DropdownSetting("MTU туннеля", state.tunnelMtu, listOf("Авто", "1280", "1400", "1500")) {
                viewModel.setStringOption(SettingsKeys.TUNNEL_MTU, it)
            }
            SettingsToggle(
                "Блокировать IPv6",
                "Не пропускать IPv6-трафик вне туннеля",
                state.blockIpv6,
                viewModel::setBlockIpv6
            )
        }
        SettingsSection("ПАМЯТЬ") {
            Text("Предел ${if (state.unlimitedMemory) "без ограничений" else "${state.memoryLimit} MB"}")
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(40, 60, 80, 100, 128, 256).forEach { limit ->
                    FilterChip(
                        selected = state.memoryLimit == limit && !state.unlimitedMemory,
                        onClick = { viewModel.setIntOption(SettingsKeys.MEMORY_LIMIT, limit) },
                        label = { Text("$limit MB") }
                    )
                }
            }
            SettingsToggle(
                "Снять ограничение",
                "Для мощных устройств. Больше памяти — стабильнее при высокой нагрузке.",
                state.unlimitedMemory
            ) { viewModel.setBooleanOption(SettingsKeys.UNLIMITED_MEMORY, it) }
        }
        SettingsSection("ПРОКСИ") {
            SettingsToggle(
                "Скрыть значок (proxy-only)",
                "Запускать локальный HTTP/SOCKS5 прокси без туннеля",
                state.proxyOnly
            ) { viewModel.setBooleanOption(SettingsKeys.PROXY_ONLY, it) }
        }
        SettingsSection("SOCKS5 АВТОРИЗАЦИЯ") {
            SettingsToggle(
                "Включить авторизацию",
                "Требовать логин и пароль для SOCKS5",
                state.socksAuthEnabled
            ) { viewModel.setBooleanOption(SettingsKeys.SOCKS_AUTH_ENABLED, it) }
            CopyValueItem("Логин", state.socksUsername, context)
            Column {
                OutlinedTextField(
                    value = state.socksPassword,
                    onValueChange = {
                        if ('\n' !in it && '\r' !in it && it.length <= 128) {
                            viewModel.setStringOption(SettingsKeys.SOCKS_PASSWORD, it)
                        }
                    },
                    label = { Text("Пароль") },
                    visualTransformation = PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = {
                            copyToClipboard(context, "SOCKS5 password", state.socksPassword)
                        }) { Text("Копировать") }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
            CopyValueItem("Адрес", state.socksAddress, context)
            SocksPortField(state.socksPort, viewModel)
        }
        SettingsSection("DNS-СЕРВЕР VPN") {
            listOf(
                Triple("Cloudflare", "1.1.1.1", "1.0.0.1"),
                Triple("Google", "8.8.8.8", "8.8.4.4"),
                Triple("Quad9", "9.9.9.9", "149.112.112.112")
            ).forEach { (name, primary, secondary) ->
                ChoiceItem("$name · $primary", state.primaryDns == primary) {
                    viewModel.setDns(primary, secondary)
                }
            }
        }
        SettingsSection("МАРШРУТИЗАЦИЯ") {
            SettingsItem("Исключённые маршруты", "IP диапазоны  ›") {
                navController.navigate("excluded-routes")
            }
        }
    }
}

@Composable
private fun ProviderSettings(
    navController: NavHostController,
    state: SettingsUiState,
    viewModel: SettingsViewModel
) {
    SettingsPage("Настройки провайдеров", navController) {
        SettingsSection("ПРОВАЙДЕР") {
            listOf("Авто", "Ручной").forEach { provider ->
                ChoiceItem(provider, state.provider == provider) {
                    viewModel.setProvider(provider)
                }
            }
        }
    }
}

@Composable
private fun PingSettings(
    navController: NavHostController,
    state: SettingsUiState,
    viewModel: SettingsViewModel
) {
    SettingsPage("Настройки пинга", navController) {
        SettingsSection("СЕРВИС ПИНГА") {
            listOf("Cloudflare", "Google").forEach { provider ->
                ChoiceItem(provider, state.pingProvider == provider) {
                    viewModel.setPingProvider(provider)
                }
            }
        }
    }
}

@Composable
private fun AboutSettings(navController: NavHostController) {
    val context = LocalContext.current
    val version = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull()
            ?: "—"
    }
    val androidId = remember(context) {
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
    }
    val hwid = remember(androidId) {
        MessageDigest.getInstance("SHA-256")
            .digest(androidId.toByteArray())
            .take(12)
            .joinToString("") { "%02X".format(it) }
            .chunked(4)
            .joinToString("-")
    }
    SettingsPage(stringResource(R.string.settings_about), navController) {
        SettingsSection(stringResource(R.string.about_links_section)) {
            val repositoryUrl = "https://github.com/artembakhtarov15-byte/-1"
            SettingsItem(stringResource(R.string.about_terms), "GitHub  ›") {
                openExternal(context, Intent(Intent.ACTION_VIEW, Uri.parse(repositoryUrl)))
            }
            SettingsItem(stringResource(R.string.about_privacy), "GitHub  ›") {
                openExternal(
                    context,
                    Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("$repositoryUrl/blob/main/PRIVACY.md")
                    )
                )
            }
            SettingsItem(stringResource(R.string.about_licenses), "GitHub  ›") {
                openExternal(context, Intent(Intent.ACTION_VIEW, Uri.parse(repositoryUrl)))
            }
            SettingsItem("GitHub профиль", "artembakhtarov15-byte") {
                openExternal(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/artembakhtarov15-byte")))
            }
            SettingsItem(stringResource(R.string.about_repository), "artembakhtarov15-byte/-1") {
                openExternal(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/artembakhtarov15-byte/-1/issues")))
            }
        }
        Text(
            stringResource(R.string.about_description),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 22.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        SettingsSection(stringResource(R.string.about_device_section)) {
            SettingsItem(stringResource(R.string.about_os_version), Build.VERSION.RELEASE ?: "—")
            SettingsItem(stringResource(R.string.about_device_model), "${Build.MANUFACTURER} ${Build.MODEL}")
            CopyValueItem("HWID", hwid, context)
            SettingsItem(stringResource(R.string.about_app_version), version)
            SettingsItem(stringResource(R.string.about_support), "${stringResource(R.string.action_open)}  ›") {
                openMainScreen(context, MainActivity.ACTION_OPEN_SUPPORT)
            }
            SettingsItem(stringResource(R.string.about_check_updates), "›") {
                openMainScreen(context, MainActivity.ACTION_CHECK_UPDATES)
            }
        }
    }
}

@Composable
private fun SchemeSettings(navController: NavHostController) {
    val context = LocalContext.current
    SettingsPage("Схемы URL-адресов", navController, closeButton = true) {
        InfoCard("Примечание\nИспользуйте эти схемы для автоматизации через Shortcuts, Tasker или другие приложения. Нажмите на схему, чтобы скопировать.")
        val commands = listOf(
            "ЗАПУСТИТЬ ТУННЕЛЬ" to listOf(
                "goblin://connect" to "",
                "goblin://open" to ""
            ),
            "ОСТАНОВИТЬ СОЕДИНЕНИЕ" to listOf("goblin://disconnect" to "", "goblin://dose" to ""),
            "ПЕРЕКЛЮЧИТЬ СОЕДИНЕНИЕ" to listOf("goblin://toggle" to ""),
            "ДОБАВИТЬ КОНФИГУРАЦИЮ" to listOf(
                "goblin://import/{base64}" to "Импорт (автоопределение типа)",
                "goblin://add/{url}" to "Добавить по URL"
            ),
            "МАРШРУТИЗАЦИЯ" to listOf(
                "goblin://routing/add/{base64}" to "Добавить маршруты",
                "goblin://routing/onadd/{base64}" to "Добавить и применить"
            )
        )
        commands.forEach { (section, links) ->
            SettingsSection(section) {
                links.forEach { (scheme, description) ->
                    val title = if (description.isBlank()) scheme else "$scheme\n$description"
                    SettingsItem(title, "⧉") {
                        copyToClipboard(context, "URL-схема", scheme)
                    }
                }
            }
        }
    }
}

@Composable
private fun BackupSettings(navController: NavHostController) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var pendingExport by remember { mutableStateOf("{}") }
    var pendingImport by remember { mutableStateOf<String?>(null) }
    var importPreview by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showExtraOptions by rememberSaveable { mutableStateOf(false) }
    var includeSettings by rememberSaveable { mutableStateOf(true) }
    var includeRoutes by rememberSaveable { mutableStateOf(true) }
    var encryptBackup by rememberSaveable { mutableStateOf(false) }
    var showExportPasswordDialog by rememberSaveable { mutableStateOf(false) }
    var showImportPasswordDialog by rememberSaveable { mutableStateOf(false) }
    var exportPassword by remember { mutableStateOf("") }
    var exportPasswordConfirmation by remember { mutableStateOf("") }
    var importPassword by remember { mutableStateOf("") }
    var backupPasswordError by rememberSaveable { mutableStateOf(false) }
    var encryptedPendingImport by remember { mutableStateOf<String?>(null) }
    val prepareImport: (String) -> Unit = { raw ->
        runCatching {
            val root = JSONObject(raw)
            val profileCount = root.optJSONArray("profiles")?.let { array ->
                (0 until array.length()).count { index ->
                    VlessProfile.parse(array.optJSONObject(index)?.optString("rawUri").orEmpty()) != null
                }
            } ?: 0
            val settingsCount = (root.optJSONObject("settings")?.length() ?: 0) +
                (if (root.has("routing")) 1 else 0) +
                (if (root.has("serverMemory")) 1 else 0)
            if (profileCount == 0 && settingsCount == 0) {
                error("Backup contains no profiles or settings")
            }
            pendingImport = raw
            importPreview = profileCount to settingsCount
        }.onFailure {
            Toast.makeText(context, context.getString(R.string.backup_import_failure), Toast.LENGTH_LONG).show()
        }
    }
    val exportBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { output ->
                    output.write(pendingExport.toByteArray(Charsets.UTF_8))
                } ?: error("Не удалось открыть файл для записи")
            }.onSuccess {
                Toast.makeText(context, context.getString(R.string.backup_export_success), Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, context.getString(R.string.backup_export_failure), Toast.LENGTH_LONG).show()
            }
        }
    }
    val importBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.use {
                    it.bufferedReader(Charsets.UTF_8).readText()
                } ?: error("Не удалось открыть файл")
                if (BackupCrypto.isEncrypted(raw)) {
                    encryptedPendingImport = raw
                    importPassword = ""
                    backupPasswordError = false
                    showImportPasswordDialog = true
                } else {
                    prepareImport(raw)
                }
            }.onFailure {
                Toast.makeText(context, context.getString(R.string.backup_import_failure), Toast.LENGTH_LONG).show()
            }
        }
    }
    SettingsPage("Резервное копирование", navController, doneButton = true) {
        SettingsSection("СОЗДАТЬ РЕЗЕРВНУЮ КОПИЮ") {
            InfoCard("Сохранит всех провайдеров, серверы, профили маршрутизации, избранное и настройки в один файл.")
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingsItem("Дополнительные параметры", if (showExtraOptions) "⌃" else "⌄") {
                        showExtraOptions = !showExtraOptions
                    }
                    if (showExtraOptions) {
                        CheckOption("Настройки приложения", includeSettings) { includeSettings = it }
                        CheckOption("Профили маршрутизации", includeRoutes) { includeRoutes = it }
                    }
                    CheckOption(
                        stringResource(R.string.encrypted_backup),
                        encryptBackup
                    ) { encryptBackup = it }
                    if (encryptBackup) {
                        Text(
                            stringResource(R.string.backup_encryption_warning),
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp
                        )
                    }
                    Button(
                        onClick = {
                            if (encryptBackup) {
                                exportPassword = ""
                                exportPasswordConfirmation = ""
                                backupPasswordError = false
                                showExportPasswordDialog = true
                            } else {
                                pendingExport = createBackupJson(context, includeSettings, includeRoutes)
                                exportBackup.launch("goblin-vpn-backup.json")
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Text("⇧  Экспортировать")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                runCatching {
                                    createQrBitmap(createBackupJson(context, includeSettings, includeRoutes))
                                }.onSuccess { qrBitmap = it }
                                    .onFailure {
                                        Toast.makeText(context, "Не удалось создать QR-код резервной копии", Toast.LENGTH_LONG).show()
                                    }
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.outlinedButtonColors()
                        ) {
                            Text("▦  Показать QR")
                        }
                        Button(
                            onClick = {
                                val backup = createBackupJson(context, includeSettings, includeRoutes)
                                val encoded = android.util.Base64.encodeToString(
                                    backup.toByteArray(Charsets.UTF_8),
                                    android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
                                )
                                copyToClipboard(context, "Backup link", "goblin://import/$encoded")
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.outlinedButtonColors()
                        ) {
                            Text("⧉  Копировать ссылку")
                        }
                    }
                }
            }
        }
        SettingsSection("ВОССТАНОВИТЬ") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Выберите файл резервной копии. Перед применением вы увидите, что именно будет восстановлено.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { importBackup.launch(arrayOf("application/json")) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors()
                    ) {
                        Text("⇩  Выбрать файл")
                    }
                }
            }
        }
        InfoCard("ⓘ  Файл не содержит пароли SOCKS5 и разрешения — они регенерируются автоматически на новом устройстве.")
    }

    if (showExportPasswordDialog) {
        AlertDialog(
            onDismissRequest = { showExportPasswordDialog = false },
            title = { Text(stringResource(R.string.encrypted_backup)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = exportPassword,
                        onValueChange = { exportPassword = it; backupPasswordError = false },
                        label = { Text(stringResource(R.string.backup_password)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = exportPasswordConfirmation,
                        onValueChange = { exportPasswordConfirmation = it; backupPasswordError = false },
                        label = { Text(stringResource(R.string.backup_password_confirm)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true
                    )
                    if (backupPasswordError) {
                        Text(
                            stringResource(R.string.backup_password_mismatch),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (exportPassword.length < 8 || exportPassword != exportPasswordConfirmation) {
                        backupPasswordError = true
                    } else {
                        val plainText = createBackupJson(context, includeSettings, includeRoutes)
                        val password = exportPassword
                        coroutineScope.launch {
                            try {
                                val encrypted = withContext(Dispatchers.Default) {
                                    BackupCrypto.encrypt(plainText, password)
                                }
                                pendingExport = encrypted
                                showExportPasswordDialog = false
                                exportPassword = ""
                                exportPasswordConfirmation = ""
                                exportBackup.launch("goblin-vpn-backup.encrypted.json")
                            } catch (error: Exception) {
                                if (error is CancellationException) throw error
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.backup_export_failure),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                }) { Text(stringResource(R.string.backup_encrypt_and_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showExportPasswordDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showImportPasswordDialog) {
        AlertDialog(
            onDismissRequest = { showImportPasswordDialog = false },
            title = { Text(stringResource(R.string.backup_password)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = importPassword,
                        onValueChange = { importPassword = it; backupPasswordError = false },
                        label = { Text(stringResource(R.string.backup_password)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true
                    )
                    if (backupPasswordError) {
                        Text(
                            stringResource(R.string.backup_wrong_password),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val encrypted = encryptedPendingImport
                    if (encrypted != null) {
                        val password = importPassword
                        coroutineScope.launch {
                            try {
                                val plain = withContext(Dispatchers.Default) {
                                    BackupCrypto.decrypt(encrypted, password)
                                }
                                showImportPasswordDialog = false
                                encryptedPendingImport = null
                                importPassword = ""
                                prepareImport(plain)
                            } catch (error: Exception) {
                                if (error is CancellationException) throw error
                                backupPasswordError = true
                            }
                        }
                    }
                }) { Text(stringResource(R.string.backup_decrypt)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showImportPasswordDialog = false
                    encryptedPendingImport = null
                }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    importPreview?.let { (profiles, settings) ->
        AlertDialog(
            onDismissRequest = {
                importPreview = null
                pendingImport = null
            },
            title = { Text("Восстановить резервную копию?") },
            text = { Text("Будет импортировано профилей: $profiles. Параметров настроек: $settings. Текущие профили с такими же ссылками будут обновлены.") },
            confirmButton = {
                TextButton(onClick = {
                    val raw = pendingImport
                    val importedProfiles = if (raw != null) ProfileStore(context).importJson(raw) else 0
                    if (raw != null) restoreBackupSettings(context, raw)
                    Toast.makeText(context, "Импортировано профилей: $importedProfiles", Toast.LENGTH_LONG).show()
                    importPreview = null
                    pendingImport = null
                }) { Text("Восстановить") }
            },
            dismissButton = {
                TextButton(onClick = {
                    importPreview = null
                    pendingImport = null
                }) { Text("Отмена") }
            }
        )
    }
    qrBitmap?.let { bitmap ->
        AlertDialog(
            onDismissRequest = { qrBitmap = null },
            title = { Text("QR-код резервной копии") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "QR-код резервной копии",
                        modifier = Modifier.size(280.dp)
                    )
                    Text("Сканируйте код, чтобы импортировать копию через goblin://")
                }
            },
            confirmButton = {
                TextButton(onClick = { qrBitmap = null }) { Text("Закрыть") }
            }
        )
    }
}

@Composable
private fun RateSettings(navController: NavHostController) {
    val context = LocalContext.current
    SettingsPage("Оценить приложение", navController) {
        SettingsSection("GOBLIN VPN") {
            SettingsItem("Открыть страницу приложения", summary = "›") {
                val marketIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("market://details?id=${context.packageName}")
                )
                val webIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/details?id=${context.packageName}")
                )
                runCatching { context.startActivity(marketIntent) }
                    .recoverCatching { context.startActivity(webIntent) }
                    .onFailure {
                        Toast.makeText(context, "Не удалось открыть страницу приложения", Toast.LENGTH_LONG).show()
                    }
            }
        }
    }
}

@Composable
private fun AdvancedSettings(
    navController: NavHostController,
    state: SettingsUiState,
    viewModel: SettingsViewModel
) {
    SettingsPage("Расширенные настройки", navController, doneButton = true) {
        SettingsSection("СОЕДИНЕНИЯ") {
            StepperSetting(
                title = "Таймаут простоя",
                subtitle = "Время ожидания для неактивных соединений",
                value = state.idleTimeout,
                unit = "сек",
                min = 30,
                max = 3600
            ) { viewModel.setIntOption(SettingsKeys.IDLE_TIMEOUT, it) }
            StepperSetting(
                title = "TCP соединений",
                subtitle = "Максимум одновременных TCP",
                value = state.maxTcpConnections,
                min = 1,
                max = 4096
            ) { viewModel.setIntOption(SettingsKeys.MAX_TCP_CONNECTIONS, it) }
            StepperSetting(
                title = "UDP соединений",
                subtitle = "Максимум одновременных UDP",
                value = state.maxUdpConnections,
                min = 1,
                max = 2048
            ) { viewModel.setIntOption(SettingsKeys.MAX_UDP_CONNECTIONS, it) }
        }
        SettingsSection("СЕТЬ") {
            SettingsToggle(
                "◉  Анализ трафика",
                "Sniffing для определения протоколов",
                state.sniffing
            ) { viewModel.setBooleanOption(SettingsKeys.SNIFFING, it) }
        }
        SettingsSection("ИСКЛЮЧЁННЫЕ МАРШРУТЫ") {
            SettingsItem(
                "⊘  Исключённые маршруты",
                "IP диапазоны, исключённые из туннеля  ›"
            ) { navController.navigate("excluded-routes") }
        }
        SettingsSection("ОТЛАДКА") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Хранение логов", fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("1 час", "6 часов", "24 часа", "7 дней", "Всегда").forEach { duration ->
                            FilterChip(
                                selected = state.logDuration == duration,
                                onClick = { viewModel.setLogDuration(duration) },
                                label = { Text(duration) }
                            )
                        }
                    }
                }
            }
        }
        SettingsSection("ЯДРО") {
            ChoiceItem("Xray Core", state.core == "Xray Core") {
                viewModel.setCore("Xray Core")
            }
        }
    }
}

@Composable
private fun LogSettings(
    navController: NavHostController,
    state: SettingsUiState,
    viewModel: SettingsViewModel
) {
    val context = LocalContext.current
    var logs by remember { mutableStateOf("") }
    val logScrollState = rememberScrollState()
    LaunchedEffect(state.logDuration) {
        while (true) {
            logs = withContext(Dispatchers.IO) { TunnelLogStore.read(context) }
            delay(1000)
        }
    }
    LaunchedEffect(logs) {
        logScrollState.animateScrollTo(logScrollState.maxValue)
    }
    SettingsPage(stringResource(R.string.tunnel_logs_title), navController) {
        SettingsSection(stringResource(R.string.tunnel_logs_section)) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 420.dp)
                        .verticalScroll(logScrollState)
                        .padding(12.dp)
                ) {
                    Text(
                        text = logs.ifBlank { stringResource(R.string.tunnel_logs_empty) },
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (logs.isNotBlank()) {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("Goblin VPN logs", logs))
                        }
                    },
                    modifier = Modifier.weight(1f),
                    enabled = logs.isNotBlank()
                ) { Text(stringResource(R.string.tunnel_logs_copy)) }
                Button(
                    onClick = {
                        runCatching { TunnelLogStore.clear(context) }
                            .onSuccess { logs = "" }
                            .onFailure {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.tunnel_logs_clear_failure),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.tunnel_logs_clear)) }
                Button(
                    onClick = {
                        if (logs.isNotBlank()) {
                            context.startActivity(
                                Intent.createChooser(
                                    Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, logs)
                                    },
                                    context.getString(R.string.tunnel_logs_share)
                                )
                            )
                        }
                    },
                    modifier = Modifier.weight(1f),
                    enabled = logs.isNotBlank()
                ) { Text(stringResource(R.string.tunnel_logs_share)) }
            }
        }
        SettingsSection(stringResource(R.string.crash_logs_section)) {
            val crash = remember { CrashReporter.lastCrash(context).orEmpty() }
            if (crash.isBlank()) {
                Text(stringResource(R.string.crash_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("Goblin VPN crash", crash))
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text(stringResource(R.string.crash_copy_latest)) }
                    Button(
                        onClick = {
                            context.startActivity(
                                Intent.createChooser(
                                    Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, crash)
                                    },
                                    context.getString(R.string.crash_share_latest)
                                )
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text(stringResource(R.string.crash_share_latest)) }
                }
            }
        }
        SettingsSection("УРОВЕНЬ ЛОГИРОВАНИЯ") {
            listOf("None", "Error", "Warning", "Info", "Debug").forEach { level ->
                ChoiceItem(level, state.logLevel == level) { viewModel.setLogLevel(level) }
            }
        }
        SettingsSection("ХРАНИТЬ") {
            listOf("1 час", "6 часов", "24 часа", "7 дней", "Всегда").forEach { duration ->
                ChoiceItem(duration, state.logDuration == duration) {
                    viewModel.setLogDuration(duration)
                }
            }
        }
    }
}

@Composable
private fun AppIconSettings(
    navController: NavHostController,
    state: SettingsUiState,
    viewModel: SettingsViewModel
) {
    val icons = listOf(
        "default" to "◉", "leaf" to "❧", "shield" to "⬟", "bolt" to "ϟ",
        "moon" to "☾", "star" to "✦", "wave" to "≈", "fire" to "♨",
        "eye" to "◉", "flower" to "✿", "diamond" to "◆", "circle" to "●",
        "comet" to "☄", "sun" to "☼", "cloud" to "☁", "spark" to "✧"
    )
    val selected = icons.firstOrNull { it.first == state.appIcon } ?: icons.first()
    SettingsPage("Иконка приложения", navController) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                modifier = Modifier.size(92.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(selected.second, color = MaterialTheme.colorScheme.primary, fontSize = 42.sp)
                }
            }
            Text(selected.first.replaceFirstChar { it.uppercase() }, modifier = Modifier.padding(top = 8.dp))
        }
        SettingsSection("ВАРИАНТЫ ИКОНОК") {
            icons.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (id, icon) ->
                        ChoiceCard(
                            title = icon,
                            selected = state.appIcon == id,
                            modifier = Modifier.weight(1f)
                        ) {
                            viewModel.setStringOption(SettingsKeys.APP_ICON, id)
                        }
                    }
                }
            }
        }
        InfoCard("Выбор ID сохраняется в настройках. Чтобы система показывала выбранный значок в лаунчере, для него нужно добавить ресурс и activity-alias.")
    }
}

@Composable
private fun LanguageSettings(
    navController: NavHostController,
    state: SettingsUiState,
    viewModel: SettingsViewModel
) {
    SettingsPage(stringResource(R.string.language_title), navController) {
        SettingsSection(stringResource(R.string.language_section)) {
            listOf("Русский", "English").forEach { language ->
                ChoiceItem(language, state.language == language) {
                    viewModel.setStringOption(SettingsKeys.LANGUAGE, language)
                    AppCompatDelegate.setApplicationLocales(
                        LocaleListCompat.forLanguageTags(if (language == "English") "en" else "ru")
                    )
                }
            }
        }
        InfoCard(stringResource(R.string.language_partial_translation))
    }
}

@Composable
private fun ExcludedRoutesSettings(
    navController: NavHostController,
    state: SettingsUiState,
    viewModel: SettingsViewModel
) {
    var input by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    SettingsPage("Исключённые маршруты", navController) {
        InfoCard("Укажите CIDR-диапазоны, например 192.168.0.0/16. Android применяет исключённые маршруты на версиях 13 и новее.")
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            label = { Text("IP-диапазоны (по одному на строку)") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3
        )
        Button(onClick = {
            val parsed = input.lineSequence()
                .map(String::trim)
                .filter(String::isNotEmpty)
                .mapNotNull { range -> normalizeCidrForRoute(range) }
                .distinct()
                .toList()
            val invalidCount = input.lineSequence().count { it.isNotBlank() } - parsed.size
            if (parsed.isEmpty()) {
                Toast.makeText(context, "Введите корректные CIDR-диапазоны", Toast.LENGTH_LONG).show()
            } else {
                viewModel.addExcludedRoutes(parsed, state.routingProfilesEnabled)
                input = ""
                Toast.makeText(
                    context,
                    if (invalidCount > 0) "Сохранены корректные диапазоны; неверные пропущены" else "Маршруты сохранены",
                    Toast.LENGTH_LONG
                ).show()
            }
        }) {
            Text("Добавить маршруты")
        }
        SettingsSection("СОХРАНЁННЫЕ ДИАПАЗОНЫ") {
            state.excludedRoutes.lineSequence().filter(String::isNotBlank).forEach { route ->
                SettingsItem(route, "−") {
                    val remaining = state.excludedRoutes.lineSequence()
                        .filter { it.isNotBlank() && it != route }
                        .toList()
                    viewModel.setStringOption(SettingsKeys.EXCLUDED_ROUTES, remaining.joinToString("\n"))
                }
            }
        }
    }
}

@Composable
private fun AppearancePreview() {
    Card(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("GOBLIN VPN", fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primary) {
                    Text(
                        "Protected",
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Connected", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    Text("🇳🇱  Netherlands #1", fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun ThemeOptionItem(
    name: String,
    description: String,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(28.dp),
                shape = RoundedCornerShape(50),
                color = accent
            ) {}
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(name, fontWeight = FontWeight.SemiBold)
                Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }
            if (selected) Text("✓", color = MaterialTheme.colorScheme.primary, fontSize = 22.sp)
        }
    }
}

@Composable
private fun ChoiceCard(
    title: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier
            .then(if (selected) Modifier.border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)) else Modifier)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(title, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            if (selected) Text(" ✓", color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun DropdownSetting(
    title: String,
    value: String,
    options: List<String>,
    onSelected: (String) -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Box {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { expanded = true }
                    .padding(horizontal = 16.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, modifier = Modifier.weight(1f))
                Text("$value  ▾", color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option) },
                        onClick = {
                            onSelected(option)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun StepperSetting(
    title: String,
    subtitle: String,
    value: Int,
    unit: String = "",
    min: Int,
    max: Int,
    onValueChange: (Int) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Medium)
                Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }
            Text("$value${if (unit.isBlank()) "" else " $unit"}", color = MaterialTheme.colorScheme.primary)
            TextButton(onClick = { onValueChange((value - 1).coerceAtLeast(min)) }) { Text("−") }
            TextButton(onClick = { onValueChange((value + 1).coerceAtMost(max)) }) { Text("+") }
        }
    }
}

@Composable
private fun CheckOption(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().toggleable(
            value = checked,
            role = Role.Checkbox,
            onValueChange = onCheckedChange
        ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked, onCheckedChange = null)
        Text(title)
    }
}

@Composable
private fun CopyValueItem(title: String, value: String, context: Context) {
    SettingsItem(title, "$value  ⧉") {
        copyToClipboard(context, title, value)
    }
}

@Composable
private fun SocksPortField(port: Int, viewModel: SettingsViewModel) {
    var input by rememberSaveable { mutableStateOf(port.toString()) }
    LaunchedEffect(port) { input = port.toString() }
    val valid = input.toIntOrNull()?.let { it in 1024..65535 } == true
    OutlinedTextField(
        value = input,
        onValueChange = { value ->
            if (value.all(Char::isDigit) && value.length <= 5) {
                input = value
                value.toIntOrNull()?.takeIf { it in 1024..65535 }?.let {
                    viewModel.setIntOption(SettingsKeys.SOCKS_PORT, it)
                }
            }
        },
        label = { Text("Порт (1024–65535)") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        isError = !valid,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true
    )
}

private fun requestQuickSettingsTile(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, "Добавьте плитку Goblin VPN через редактор быстрых настроек", Toast.LENGTH_LONG).show()
        return
    }
    runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
        .onFailure {
            Toast.makeText(context, "Откройте редактор быстрых настроек системы", Toast.LENGTH_LONG).show()
        }
}

private fun copyToClipboard(context: Context, label: String, value: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
    Toast.makeText(context, "Скопировано", Toast.LENGTH_SHORT).show()
}

private fun openExternal(context: Context, intent: Intent) {
    runCatching { context.startActivity(intent) }
        .onFailure {
            Toast.makeText(context, "Не найдено приложение для открытия ссылки", Toast.LENGTH_LONG).show()
        }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsPage(
    title: String,
    navController: NavHostController,
    showBack: Boolean = true,
    doneButton: Boolean = false,
    closeButton: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (showBack) {
                        Text(
                            text = if (closeButton) "×" else "‹",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 34.sp,
                            modifier = Modifier
                                .clickable { navController.popBackStack() }
                                .padding(horizontal = 16.dp)
                        )
                    }
                },
                actions = {
                    if (doneButton) {
                        TextButton(onClick = { navController.popBackStack() }) {
                            Text("Готово", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            content = content
        )
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.secondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.1.sp,
                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
            )
            content()
        }
    )
}

@Composable
private fun SettingsItem(title: String, summary: String, onClick: (() -> Unit)? = null) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 16.dp, vertical = 17.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, modifier = Modifier.weight(1f), fontSize = 15.sp)
            Text(
                summary,
                color = MaterialTheme.colorScheme.secondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(start = 12.dp)
            )
        }

    }
}

private fun openMainScreen(context: android.content.Context, action: String) {
    context.startActivity(
        Intent(context, MainActivity::class.java)
            .setAction(action)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    )
}

@Composable
private fun SettingsToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val vibrationEnabled = LocalSettingVibration.current
    val update: (Boolean) -> Unit = { checked ->
        if (vibrationEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        onCheckedChange(checked)
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = checked, role = Role.Switch, onValueChange = update)
                .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontSize = 15.sp)
                Text(
                    subtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
            Switch(checked = checked, onCheckedChange = null)
        }
    }
}

@Composable
private fun ChoiceItem(title: String, selected: Boolean, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, modifier = Modifier.weight(1f), fontSize = 14.sp)
            RadioButton(selected = selected, onClick = null)
        }
    }
}

@Composable
private fun AppSelectionItem(
    title: String,
    appIcon: androidx.compose.ui.graphics.ImageBitmap,
    selected: Boolean,
    onSelected: (Boolean) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = selected, role = Role.Checkbox, onValueChange = onSelected)
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                bitmap = appIcon,
                contentDescription = null,
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(title, modifier = Modifier.weight(1f), fontSize = 14.sp)
            Checkbox(checked = selected, onCheckedChange = null)
        }
    }
}

@Composable
private fun InfoCard(text: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Text(
            text,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp,
            modifier = Modifier.padding(16.dp)
        )
    }
}

private val BackupSettingKeys = setOf(
    "app_proxy_enabled", "proxied_apps", "excluded_apps", "auto_connect",
    SettingsKeys.AUTO_CONNECT_ON_BOOT, SettingsKeys.MATERIAL_YOU, SettingsKeys.AMOLED_BLACK,
    SettingsKeys.TEXT_SIZE, SettingsKeys.CONNECTION_STYLE, SettingsKeys.PIN_CONNECT_BUTTON,
    SettingsKeys.LANGUAGE, SettingsKeys.APP_ICON, SettingsKeys.VIBRATION,
    SettingsKeys.TILE_SHOW_STATUS, SettingsKeys.KILL_SWITCH, SettingsKeys.ALLOW_LAN,
    SettingsKeys.HOTSPOT_ACCESS, SettingsKeys.LAN_VIA_PROXY, SettingsKeys.TUNNEL_MODE,
    SettingsKeys.ROUTING_PROFILES_ENABLED, SettingsKeys.NOTIFICATION_SPEED,
    SettingsKeys.KEEP_AWAKE, SettingsKeys.FRAGMENTATION, SettingsKeys.MUX,
    "block_ipv6", "subscription_auto_refresh", "dns_primary", "dns_secondary",
    SettingsKeys.IP_TYPE, SettingsKeys.DNS_MODE, SettingsKeys.TUNNEL_MTU,
    SettingsKeys.MEMORY_LIMIT, SettingsKeys.UNLIMITED_MEMORY, SettingsKeys.PROXY_ONLY,
    SettingsKeys.SOCKS_AUTH_ENABLED, SettingsKeys.SOCKS_USERNAME,
    SettingsKeys.SOCKS_ADDRESS, SettingsKeys.SOCKS_PORT,
    "provider_mode", "ping_provider", "disconnect_on_lock", "memory_monitoring",
    "core", "log_level", "log_duration", SettingsKeys.IDLE_TIMEOUT,
    SettingsKeys.MAX_TCP_CONNECTIONS, SettingsKeys.MAX_UDP_CONNECTIONS,
    SettingsKeys.SNIFFING, SettingsKeys.EXCLUDED_ROUTES
)

private fun createBackupJson(context: Context, includeSettings: Boolean, includeRoutes: Boolean): String {
    val root = JSONObject(ProfileStore(context).exportJson())
    val preferences = context.getSharedPreferences("goblin_app", Context.MODE_PRIVATE)
    root.put(
        "serverMemory",
        context.getSharedPreferences("goblin_server_memory", Context.MODE_PRIVATE)
            .getString("servers", "[]")
    )
    if (includeSettings) {
        val settings = JSONObject()
        val values = preferences.all
        BackupSettingKeys.forEach { key ->
            if (!includeRoutes && key == SettingsKeys.EXCLUDED_ROUTES) return@forEach
            val value = values[key] ?: return@forEach
            when (value) {
                is Set<*> -> settings.put(key, JSONArray(value.filterIsInstance<String>()))
                else -> settings.put(key, value)
            }
        }
        root.put("settings", settings)
    }
    if (includeRoutes && !includeSettings) {
        root.put("routing", preferences.getString(SettingsKeys.EXCLUDED_ROUTES, "").orEmpty())
    }
    return root.toString(2)
}

internal fun restoreBackupSettings(context: Context, raw: String) {
    val root = JSONObject(raw)
    val settings = root.optJSONObject("settings")
    if (settings == null && !root.has("routing") && !root.has("serverMemory")) return
    val editor = context.getSharedPreferences("goblin_app", Context.MODE_PRIVATE).edit()
    if (settings != null) {
        BackupSettingKeys.forEach { key ->
            if (!settings.has(key)) return@forEach
            when (val value = settings.get(key)) {
                JSONObject.NULL -> editor.remove(key)
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Double -> editor.putFloat(key, value.toFloat())
                is JSONArray -> {
                    val values = buildSet {
                        for (index in 0 until value.length()) {
                            value.optString(index).takeIf { it.isNotBlank() }?.let { add(it) }
                        }
                    }
                    editor.putStringSet(key, values)
                }
                else -> editor.putString(key, value.toString())
            }
        }
    }
    if (root.has("routing")) {
        editor.putString(SettingsKeys.EXCLUDED_ROUTES, root.optString("routing"))
    }
    editor.apply()
    if (root.has("serverMemory")) {
        context.getSharedPreferences("goblin_server_memory", Context.MODE_PRIVATE)
            .edit()
            .putString("servers", root.optString("serverMemory", "[]"))
            .apply()
    }
    if (settings?.has("subscription_auto_refresh") == true) {
        SettingsRepository(context).setAutoRefreshSubscription(
            settings.optBoolean("subscription_auto_refresh", false)
        )
    }
}

private fun createQrBitmap(value: String): Bitmap {
    val matrix = QRCodeWriter().encode(value, BarcodeFormat.QR_CODE, 512, 512)
    val pixels = IntArray(matrix.width * matrix.height) { index ->
        val x = index % matrix.width
        val y = index / matrix.width
        if (matrix[x, y]) AndroidColor.BLACK else AndroidColor.WHITE
    }
    return Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, matrix.width, 0, 0, matrix.width, matrix.height)
    }
}
