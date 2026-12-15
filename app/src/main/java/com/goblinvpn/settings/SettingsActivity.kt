package com.goblinvpn.settings

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.goblinvpn.ProfileStore
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix
import com.journeyapps.barcodescanner.BarcodeEncoder
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt

private val DeepGreen = Color(0xFF07110C)
private val CardGreen = Color(0xFF101C15)
private val Lime = Color(0xFF9EFF5A)
private val Muted = Color(0xFFADB8AE)
private val OutlineGreen = Color(0xFF26382C)

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: SettingsViewModel = viewModel()
            val state by vm.state.collectAsState()
            GoblinSettingsTheme(state) {
                val nav = rememberNavController()
                SettingsNav(nav, vm, state)
            }
        }
    }
}

@Composable
private fun GoblinSettingsTheme(state: SettingsUiState, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = state.theme != "Светлая"
    val scheme = when {
        state.materialYou && Build.VERSION.SDK_INT >= 31 && dark ->
            dynamicDarkColorScheme(context)
        state.materialYou && Build.VERSION.SDK_INT >= 31 ->
            dynamicLightColorScheme(context)
        state.amoledBlack && dark ->
            darkColorScheme(
                background = Color.Black,
                surface = Color(0xFF080C09),
                primary = Lime,
                onPrimary = Color.Black
            )
        dark -> darkColorScheme(
            background = DeepGreen,
            surface = CardGreen,
            surfaceVariant = CardGreen,
            primary = Lime,
            onPrimary = Color(0xFF10200F),
            outline = OutlineGreen
        )
        else -> lightColorScheme(
            primary = Color(0xFF4AAE30),
            background = Color(0xFFF5F8F4),
            surface = Color.White
        )
    }
    androidx.compose.material3.MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
private fun SettingsNav(nav: NavHostController, vm: SettingsViewModel, state: SettingsUiState) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = "settings",
            modifier = Modifier.padding(padding)
        ) {
            composable("settings") { SettingsHome(nav, vm, state) }
            composable("proxy_apps") { ProxyAppsScreen(nav, vm, state) }
            composable("appearance") { AppearanceScreen(nav, vm, state) }
            composable("app_icon") { AppIconScreen(nav, vm, state) }
            composable("connection") { ConnectionScreen(nav, vm, state) }
            composable("tunnel") { TunnelScreen(nav, vm, state) }
            composable("providers") { ProviderScreen(nav, vm, state, "provider") }
            composable("ping") { ProviderScreen(nav, vm, state, "ping") }
            composable("about") { AboutScreen(nav) }
            composable("schemes") { SchemesScreen(nav, snackbar) }
            composable("backup") { BackupScreen(nav, vm) }
            composable("advanced") { AdvancedScreen(nav, vm, state) }
            composable("language") { LanguageScreen(nav, vm, state) }
        }
    }
}

@Composable
private fun SettingsHome(nav: NavHostController, vm: SettingsViewModel, state: SettingsUiState) {
    val context = LocalContext.current
    var resetDialog by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp)
            .navigationBarsPadding()
    ) {
        Text(
            text = "Настройки",
            modifier = Modifier.padding(top = 18.dp, bottom = 12.dp),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        SectionTitle("ПРОКСИ ПО ПРИЛОЖЕНИЯМ")
        SettingsCard {
            SettingsRow(
                title = "Прокси по приложениям",
                status = if (state.proxyAppsEnabled) "Вкл" else "Выкл",
                onClick = { nav.navigate("proxy_apps") }
            )
        }
        SectionTitle("ОФОРМЛЕНИЕ")
        SettingsCard {
            SettingsRow("Оформление", "${state.theme} >", onClick = { nav.navigate("appearance") })
        }
        SectionTitle("СОЕДИНЕНИЕ")
        SettingsCard { SettingsRow("Соединение", "Настроить >", onClick = { nav.navigate("connection") }) }
        SectionTitle("ТУННЕЛЬ")
        SettingsCard { SettingsRow("Туннель", "Настроить >", onClick = { nav.navigate("tunnel") }) }
        SectionTitle("ПРОВАЙДЕРЫ")
        SettingsCard {
            SettingsRow("Настройки провайдеров", "${state.providerMode} >", onClick = { nav.navigate("providers") })
            HorizontalDivider(color = OutlineGreen)
            SettingsRow("Настройки пинга", "${state.pingMode} >", onClick = { nav.navigate("ping") })
        }
        SectionTitle("ПРИЛОЖЕНИЕ")
        SettingsCard {
            SettingsRow("О приложении", "INCY >", onClick = { nav.navigate("about") })
            HorizontalDivider(color = OutlineGreen)
            SettingsRow("Схемы URL-адресов", "incy:// >", onClick = { nav.navigate("schemes") })
            HorizontalDivider(color = OutlineGreen)
            SettingsRow("Резервное копирование", ">", onClick = { nav.navigate("backup") })
            HorizontalDivider(color = OutlineGreen)
            SettingsRow("Оценить приложение", ">", onClick = {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${context.packageName}"))
                runCatching { context.startActivity(intent) }.onFailure {
                    context.startActivity(Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://play.google.com/store/apps/details?id=${context.packageName}")))
                }
            })
        }
        SectionTitle("ПРОИЗВОДИТЕЛЬНОСТЬ")
        SettingsCard {
            SettingsRow("Расширенные настройки", "Xray Core >", onClick = { nav.navigate("advanced") })
            HorizontalDivider(color = OutlineGreen)
            SettingsToggle(
                title = "Отключать при блокировке",
                subtitle = "Разрывать при блокировке экрана",
                checked = state.disableOnScreenLock,
                onCheckedChange = vm::setDisableOnScreenLock
            )
            HorizontalDivider(color = OutlineGreen)
            SettingsToggle(
                title = "Мониторинг памяти",
                subtitle = "Показывать на главном экране",
                checked = state.memoryMonitor,
                onCheckedChange = vm::setMemoryMonitor
            )
        }
        SectionTitle("ОТЛАДКА")
        SettingsCard {
            SettingsRow("Логи туннеля", "None • ${state.logPeriod} >", onClick = { nav.navigate("advanced") })
        }
        Spacer(Modifier.height(18.dp))
        OutlinedButton(
            onClick = { resetDialog = true },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFF6B6B)),
            border = BorderStroke(1.dp, Color(0xFF6B2A2A)),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("Сбросить настройки", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(28.dp))
    }
    if (resetDialog) {
        AlertDialog(
            onDismissRequest = { resetDialog = false },
            title = { Text("Сбросить настройки?") },
            text = { Text("Все параметры будут возвращены к значениям по умолчанию.") },
            confirmButton = {
                TextButton(onClick = { vm.reset(); resetDialog = false }) { Text("Сбросить", color = Color(0xFFFF6B6B)) }
            },
            dismissButton = { TextButton(onClick = { resetDialog = false }) { Text("Отмена") } }
        )
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        title,
        modifier = Modifier.padding(top = 14.dp, bottom = 7.dp),
        color = Lime,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.2.sp
    )
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardGreen),
        border = BorderStroke(1.dp, OutlineGreen),
        content = content
    )
}

@Composable
private fun SettingsRow(
    title: String,
    status: String = "",
    subtitle: String? = null,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            if (subtitle != null) Text(subtitle, color = Muted, fontSize = 12.sp)
        }
        if (status.isNotEmpty()) Text(status, color = Lime, fontSize = 13.sp)
        if (onClick != null) {
            Spacer(Modifier.width(4.dp))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Muted, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun SettingsToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(subtitle, color = Muted, fontSize = 12.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onCheckedChange(it)
            },
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = Lime,
                uncheckedThumbColor = Muted,
                uncheckedTrackColor = OutlineGreen
            )
        )
    }
}

@Composable
private fun SubscreenScaffold(
    title: String,
    nav: NavHostController,
    doneLabel: Boolean = true,
    close: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val context = LocalContext.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = {
                        if (close) (context as? Activity)?.finish() else nav.popBackStack()
                    }) {
                        Icon(
                            if (close) Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null
                        )
                    }
                },
                actions = {
                    if (doneLabel) {
                        TextButton(onClick = {
                            if (close) (context as? Activity)?.finish() else nav.popBackStack()
                        }) { Text("Готово", color = Lime, fontWeight = FontWeight.Bold) }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding(),
            content = content
        )
    }
}

@Composable
private fun ProxyAppsScreen(nav: NavHostController, vm: SettingsViewModel, state: SettingsUiState) {
    SubscreenScaffold("Прокси по приложениям", nav) {
        Spacer(Modifier.height(8.dp))
        SettingsCard {
            SettingsToggle(
                "Включить прокси по приложениям",
                "Маршрутизация трафика по приложениям",
                state.proxyAppsEnabled,
                vm::setProxyApps
            )
        }
        Spacer(Modifier.height(12.dp))
        if (state.proxyAppsEnabled) {
            val context = LocalContext.current
            val apps = remember {
                context.packageManager.getInstalledApplications(0)
                    .sortedBy { it.loadLabel(context.packageManager).toString() }
                    .take(40)
            }
            SectionTitle("УСТАНОВЛЕННЫЕ ПРИЛОЖЕНИЯ")
            SettingsCard {
                apps.forEachIndexed { index, app ->
                    val name = app.loadLabel(context.packageManager).toString()
                    SettingsToggle(name, app.packageName, false) {}
                    if (index != apps.lastIndex) HorizontalDivider(color = OutlineGreen)
                }
            }
        }
    }
}

@Composable
private fun AppearanceScreen(nav: NavHostController, vm: SettingsViewModel, state: SettingsUiState) {
    SubscreenScaffold("Оформление", nav) {
        Spacer(Modifier.height(8.dp))
        AppearancePreview()
        SectionTitle("ТЕМА")
        val themes = listOf(
            "Авто" to "Следует за системной темой",
            "Зелёная" to "Тёмный лес с зелёным акцентом",
            "Светлая" to "Светлый режим с мягкими цветами",
            "Тёмная" to "Тёмный режим с голубым акцентом"
        )
        SettingsCard {
            themes.forEachIndexed { index, (name, subtitle) ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { vm.setTheme(name) }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ThemeColor(name)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name, fontWeight = FontWeight.Bold)
                        Text(subtitle, color = Muted, fontSize = 12.sp)
                    }
                    if (state.theme == name) Text("✓", color = Lime, fontWeight = FontWeight.Bold)
                }
                if (index != themes.lastIndex) HorizontalDivider(color = OutlineGreen)
            }
        }
        SectionTitle("ДОПОЛНИТЕЛЬНО")
        SettingsCard {
            SettingsToggle("Material You", "Использовать цвета обоев системы", state.materialYou, vm::setMaterialYou)
            HorizontalDivider(color = OutlineGreen)
            SettingsToggle("AMOLED чёрный", "Чистый чёрный фон — экономит заряд на OLED", state.amoledBlack, vm::setAmoled)
        }
        SectionTitle("РАЗМЕР ТЕКСТА")
        SettingsCard {
            Text(
                "Съешь ещё этих мягких французских булок",
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                fontSize = (14 + state.textSize * 2).sp,
                textAlign = TextAlign.Center
            )
            androidx.compose.material3.Slider(
                value = state.textSize.toFloat(),
                onValueChange = { vm.setTextSize(it.roundToInt()) },
                valueRange = 0f..2f,
                steps = 1,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text("Меньше", color = Muted, fontSize = 12.sp)
                Spacer(Modifier.weight(1f))
                Text("Обычный", color = Muted, fontSize = 12.sp)
                Spacer(Modifier.weight(1f))
                Text("Больше", color = Muted, fontSize = 12.sp)
            }
        }
        SectionTitle("СТИЛЬ ПОДКЛЮЧЕНИЯ")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Классический", "Компактный").forEach { style ->
                Card(
                    modifier = Modifier.weight(1f).clickable { vm.setConnectionStyle(style) },
                    colors = CardDefaults.cardColors(
                        containerColor = if (state.connectionStyle == style) Color(0xFF1E3A29) else CardGreen
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (state.connectionStyle == style) Lime else OutlineGreen
                    )
                ) {
                    Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            if (style == "Классический") Icons.Default.Security else Icons.Default.Speed,
                            null,
                            tint = Lime,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(style)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        SettingsCard {
            SettingsToggle(
                "Закрепить кнопку подключения",
                "В классическом режиме прокручивается только список серверов",
                state.pinConnectionButton,
                vm::setPinConnection
            )
            HorizontalDivider(color = OutlineGreen)
            SettingsRow("Язык", "${state.language} >", onClick = { nav.navigate("language") })
            HorizontalDivider(color = OutlineGreen)
            SettingsRow("Иконка приложения", "${state.appIcon} >", onClick = { nav.navigate("app_icon") })
            HorizontalDivider(color = OutlineGreen)
            SettingsToggle("Вибрация", "Виброотклик при нажатиях и действиях", state.vibration, vm::setVibration)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SelectionRow(
    title: String,
    value: String,
    options: List<String>,
    onSelect: (String) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    SettingsRow(title, "$value >", onClick = { open = true })
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(title) },
            text = {
                Column {
                    options.forEachIndexed { index, option ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                onSelect(option)
                                open = false
                            }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(option, Modifier.weight(1f))
                            if (option == value) Text("✓", color = Lime)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { open = false }) { Text("Отмена") } }
        )
    }
}

@Composable
private fun TunnelScreen(nav: NavHostController, vm: SettingsViewModel, state: SettingsUiState) {
    var portText by remember(state.socksPort) { mutableStateOf(state.socksPort.toString()) }
    var loginText by remember(state.socksLogin) { mutableStateOf(state.socksLogin) }
    var passwordVisible by remember { mutableStateOf(false) }
    SubscreenScaffold("Туннель", nav) {
        SectionTitle("РЕЖИМ")
        SettingsCard {
            SelectionRow("Режим туннеля", state.tunnelMode, listOf("TUN + Proxy", "TUN", "Proxy-only")) {
                vm.setString("tunnel_mode", it)
            }
        }
        Spacer(Modifier.height(10.dp))
        SettingsCard {
            SettingsToggle("Профили маршрутизации", "Включить расширенные настройки маршрутизации", state.routingProfiles) {
                vm.setBoolean("routing_profiles", it)
            }
            HorizontalDivider(color = OutlineGreen)
            SettingsToggle("Скорость в уведомлении", "Показывать скорость загрузки/отдачи", state.notificationSpeed) {
                vm.setBoolean("notification_speed", it)
            }
            HorizontalDivider(color = OutlineGreen)
            SettingsToggle("Держать устройство активным", "Удерживать wakelock во время работы", state.wakelock) {
                vm.setBoolean("wakelock", it)
            }
            HorizontalDivider(color = OutlineGreen)
            SettingsToggle("Фрагментирование", "Обход DPI через фрагментацию пакетов", state.fragmentation) {
                vm.setBoolean("fragmentation", it)
            }
            HorizontalDivider(color = OutlineGreen)
            SettingsToggle("Мультиплексирование (Mux)", "Объединение соединений в один канал", state.multiplexing) {
                vm.setBoolean("multiplexing", it)
            }
        }
        SectionTitle("СЕТЬ")
        SettingsCard {
            SelectionRow("Тип IP", state.ipType, listOf("Авто", "IPv4", "IPv6")) { vm.setString("ip_type", it) }
            HorizontalDivider(color = OutlineGreen)
            SelectionRow("DNS", state.dnsMode, listOf("Внутренний (скрытый)", "Cloudflare", "Google", "Системный")) {
                vm.setString("dns_mode", it)
            }
            HorizontalDivider(color = OutlineGreen)
            SelectionRow("MTU туннеля", state.mtu, listOf("Авто", "1280", "1500")) { vm.setString("mtu", it) }
        }
        SectionTitle("ПАМЯТЬ")
        SettingsCard {
            Text(
                "Предел ${if (state.unlimitedMemory) "без ограничения" else "${state.memoryLimit} MB"}",
                modifier = Modifier.padding(start = 16.dp, top = 12.dp),
                color = Lime,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(40, 60, 80, 100, 160).forEach { limit ->
                    val selected = state.memoryLimit == limit
                    Surface(
                        modifier = Modifier.clickable { vm.setInt("memory_limit", limit) },
                        shape = RoundedCornerShape(18.dp),
                        color = if (selected) Lime else CardGreen,
                        border = BorderStroke(1.dp, if (selected) Lime else OutlineGreen)
                    ) { Text("$limit MB", Modifier.padding(horizontal = 14.dp, vertical = 8.dp), color = if (selected) Color.Black else Muted) }
                }
            }
            SettingsToggle("Снять ограничение", "Больше памяти — стабильнее при высокой нагрузке", state.unlimitedMemory) {
                vm.setBoolean("unlimited_memory", it)
            }
        }
        Spacer(Modifier.height(10.dp))
        SettingsCard {
            SettingsToggle("Скрыть значок (proxy-only)", "Запускать локальный HTTP/SOCKS5 прокси без туннеля", state.hideProxyIcon) {
                vm.setBoolean("hide_proxy_icon", it)
            }
        }
        SectionTitle("SOCKS5 АВТОРИЗАЦИЯ")
        SettingsCard {
            SettingsToggle("Авторизация SOCKS5", "Использовать логин и пароль для локального прокси", state.socksAuthEnabled) {
                vm.setBoolean("socks_auth", it)
            }
            if (state.socksAuthEnabled) {
                HorizontalDivider(color = OutlineGreen)
                CopyField("Логин", loginText) {
                    loginText = it
                    vm.setString("socks_login", it)
                }
                HorizontalDivider(color = OutlineGreen)
                CopyField("Пароль", state.socksPassword, password = true) {
                    vm.setString("socks_password", it)
                }
                HorizontalDivider(color = OutlineGreen)
                CopyField("Адрес", state.socksAddress) { vm.setString("socks_address", it) }
                HorizontalDivider(color = OutlineGreen)
                var portError by remember { mutableStateOf(false) }
                OutlinedTextField(
                    value = portText,
                    onValueChange = {
                        portText = it
                        val port = it.toIntOrNull()
                        portError = port == null || port !in 1024..65535
                        if (!portError && port != null) vm.setInt("socks_port", port)
                    },
                    label = { Text("Порт") },
                    isError = portError,
                    supportingText = if (portError) ({ Text("Допустимый диапазон: 1024..65535", color = Color(0xFFFF6B6B)) }) else null,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Lime,
                        unfocusedBorderColor = OutlineGreen
                    )
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun CopyField(title: String, value: String, password: Boolean = false, onValueChange: (String) -> Unit) {
    val context = LocalContext.current
    var visible by remember { mutableStateOf(!password) }
    var text by remember(value) { mutableStateOf(value) }
    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = text,
            onValueChange = {
                text = it
                onValueChange(it)
            },
            label = { Text(title) },
            visualTransformation = if (visible) androidx.compose.ui.text.input.VisualTransformation.None
            else androidx.compose.ui.text.input.PasswordVisualTransformation(),
            trailingIcon = if (password) ({
                IconButton(onClick = { visible = !visible }) {
                    Icon(Icons.Default.Visibility, null)
                }
            }) else null,
            modifier = Modifier.weight(1f),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Lime,
                unfocusedBorderColor = OutlineGreen
            )
        )
        IconButton(onClick = { copyText(context, text) }) {
            Icon(Icons.Default.ContentCopy, "Копировать", tint = Lime)
        }
    }
}

private fun copyText(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("INCY", text))
    Toast.makeText(context, "Скопировано", Toast.LENGTH_SHORT).show()
}

@Composable
private fun ThemeColor(name: String) {
    val color = when (name) {
        "Светлая" -> Color(0xFFF2F5EF)
        "Тёмная" -> Color(0xFF4A7B92)
        "Авто" -> Color(0xFF87958B)
        else -> Lime
    }
    Box(
        modifier = Modifier.size(34.dp).background(color, CircleShape).border(1.dp, Color.White.copy(0.35f), CircleShape)
    )
}

@Composable
private fun AppearancePreview() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF102016)),
        border = BorderStroke(1.dp, OutlineGreen)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).background(Lime, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) { Text("INCY", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 10.sp) }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("INCY", fontWeight = FontWeight.Bold)
                    Text("Protected", color = Lime, fontSize = 12.sp)
                }
                Surface(color = Color(0xFF1E4A2D), shape = RoundedCornerShape(20.dp)) {
                    Text("  Connected  ", color = Lime, modifier = Modifier.padding(vertical = 5.dp), fontSize = 11.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().background(Color(0xFF09140E), RoundedCornerShape(12.dp)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("🇳🇱", fontSize = 22.sp)
                Spacer(Modifier.width(8.dp))
                Text("Netherlands #1", fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun AppIconScreen(nav: NavHostController, vm: SettingsViewModel, state: SettingsUiState) {
    val icons = listOf(
        "Default", "Forest", "Neon", "Dark", "Cyan", "Gold", "Purple", "Red",
        "Shield", "Ghost", "Wolf", "Fox", "Bolt", "Cube", "Orb", "Minimal"
    )
    SubscreenScaffold("Иконка приложения", nav) {
        Spacer(Modifier.height(14.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = CardGreen),
            border = BorderStroke(1.dp, OutlineGreen),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(88.dp).background(Lime, RoundedCornerShape(22.dp)),
                    contentAlignment = Alignment.Center
                ) { Text("I", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 36.sp) }
                Spacer(Modifier.height(8.dp))
                Text(state.appIcon, color = Lime, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(14.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.height(360.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(icons.size) { index ->
                val name = icons[index]
                val selected = state.appIcon == name
                Card(
                    modifier = Modifier
                        .size(72.dp)
                        .clickable { vm.setAppIcon(name) },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (selected) Color(0xFF274B34) else CardGreen
                    ),
                    border = BorderStroke(
                        if (selected) 2.dp else 1.dp,
                        if (selected) Lime else OutlineGreen
                    )
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Apps, null, tint = if (selected) Lime else Muted)
                        if (selected) {
                            Text("✓", modifier = Modifier.align(Alignment.TopEnd).padding(6.dp), color = Lime)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ConnectionScreen(nav: NavHostController, vm: SettingsViewModel, state: SettingsUiState) {
    SubscreenScaffold("Соединение", nav) {
        SectionTitle("ПЛИТКА В ШТОРКЕ")
        SettingsCard {
            val context = LocalContext.current
            SettingsRow("Добавить INCY в шторку", "Открыть настройки плитки") {
                context.startActivity(Intent(AndroidSettings.ACTION_STATUS_BAR_SETTINGS))
            }
            HorizontalDivider(color = OutlineGreen)
            SettingsToggle(
                "Сервер и статус",
                "Выключите, чтобы оставить только логотип INCY",
                true
            ) {}
        }
        SectionTitle("ПОДКЛЮЧЕНИЕ")
        SettingsCard {
            SettingsToggle("Автоподключение", "Подключаться при запуске приложения", state.autoConnect) {
                vm.setBoolean("auto_connect", it)
            }
            HorizontalDivider(color = OutlineGreen)
            SettingsToggle("Автоподключение при загрузке устройства", "Подключаться после включения устройства", state.bootAutoConnect) {
                vm.setBoolean("boot_auto_connect", it)
            }
            HorizontalDivider(color = OutlineGreen)
            SettingsToggle("Kill Switch", "Блокировать интернет без туннеля", state.killSwitch) {
                vm.setBoolean("kill_switch", it)
            }
            HorizontalDivider(color = OutlineGreen)
            SettingsToggle("Разрешить LAN подключения", "Исключить локальную сеть из туннеля", state.allowLan) {
                vm.setBoolean("allow_lan", it)
            }
            HorizontalDivider(color = OutlineGreen)
            SettingsToggle("Доступ через хотспот", "Привязать SOCKS5/HTTP прокси к 0.0.0.0", state.hotspotProxy) {
                vm.setBoolean("hotspot_proxy", it)
            }
            HorizontalDivider(color = OutlineGreen)
            SettingsToggle("LAN через прокси", "Направить локальный трафик через прокси", state.lanViaProxy) {
                vm.setBoolean("lan_via_proxy", it)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ProviderScreen(nav: NavHostController, vm: SettingsViewModel, state: SettingsUiState, kind: String) {
    val title = if (kind == "provider") "Настройки провайдеров" else "Настройки пинга"
    SubscreenScaffold(title, nav) {
        Spacer(Modifier.height(8.dp))
        SettingsCard {
            if (kind == "provider") {
                SelectionRow("Режим провайдера", state.providerMode, listOf("Авто", "Основной", "Резервный")) {
                    vm.setString("provider_mode", it)
                }
            } else {
                SelectionRow("Режим пинга", state.pingMode, listOf("incy", "HTTP", "TCP", "Отключён")) {
                    vm.setString("ping_mode", it)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun LanguageScreen(nav: NavHostController, vm: SettingsViewModel, state: SettingsUiState) {
    SubscreenScaffold("Язык", nav) {
        Spacer(Modifier.height(8.dp))
        SettingsCard {
            listOf("Русский", "English", "Deutsch", "Español", "Системный").forEachIndexed { index, language ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { vm.setLanguage(language) }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(language, modifier = Modifier.weight(1f))
                    if (state.language == language) Text("✓", color = Lime)
                }
                if (index != 4) HorizontalDivider(color = OutlineGreen)
            }
        }
    }
}

@Composable
private fun AboutScreen(nav: NavHostController) {
    val context = LocalContext.current
    val hwid = remember {
        AndroidSettings.Secure.getString(context.contentResolver, AndroidSettings.Secure.ANDROID_ID)
            ?.uppercase(Locale.US)
            ?.chunked(8)
            ?.joinToString("-")
            ?: "Неизвестно"
    }
    SubscreenScaffold("О приложении", nav) {
        SectionTitle("ССЫЛКИ")
        SettingsCard {
            SettingsRow("Условия использования", ">") { openBrowser(context, "https://incy.cc/terms") }
            HorizontalDivider(color = OutlineGreen)
            SettingsRow("Политика конфиденциальности", ">") { openBrowser(context, "https://incy.cc/privacy") }
            HorizontalDivider(color = OutlineGreen)
            SettingsRow("Лицензии третьих сторон", ">") { openBrowser(context, "https://incy.cc/licenses") }
            HorizontalDivider(color = OutlineGreen)
            SettingsRow("Эл. почта", "main@incy.cc") {
                context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:main@incy.cc")))
            }
            HorizontalDivider(color = OutlineGreen)
            SettingsRow("Telegram", "@incy_public") {
                openBrowser(context, "https://t.me/incy_public")
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "Это приложение представляет собой только инструмент для прокси. Мы не собираем личные данные и не предоставляем услуги прокси.",
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            color = Muted,
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
        SectionTitle("УСТРОЙСТВО")
        SettingsCard {
            SettingsRow("Версия ОС", Build.VERSION.RELEASE)
            HorizontalDivider(color = OutlineGreen)
            SettingsRow("Название модели", "${Build.MANUFACTURER} ${Build.MODEL}")
            HorizontalDivider(color = OutlineGreen)
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("HWID", modifier = Modifier.weight(1f))
                Text(hwid, color = Lime, fontSize = 12.sp, textAlign = TextAlign.End)
                IconButton(onClick = { copyText(context, hwid) }) {
                    Icon(Icons.Default.ContentCopy, "Копировать", tint = Lime)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

private fun openBrowser(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

@Composable
private fun SchemesScreen(nav: NavHostController, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sections = listOf(
        "ЗАПУСТИТЬ ТУННЕЛЬ" to listOf(
            "incy://connect" to null,
            "incy://open" to null
        ),
        "ОСТАНОВИТЬ СОЕДИНЕНИЕ" to listOf(
            "incy://disconnect" to null,
            "incy://dose" to null
        ),
        "ПЕРЕКЛЮЧИТЬ СОЕДИНЕНИЕ" to listOf(
            "incy://toggle" to null
        ),
        "ДОБАВИТЬ КОНФИГУРАЦИЮ" to listOf(
            "incy://import/{base64}" to "Импорт (автоопределение типа)",
            "incy://add/{url}" to "Добавить по URL"
        ),
        "МАРШРУТИЗАЦИЯ" to listOf(
            "incy://routing/add/{base64}" to "Добавить маршруты",
            "incy://routing/onadd/{base64}" to "Добавить и применить"
        )
    )
    SubscreenScaffold("Схемы URL-адресов", nav, doneLabel = false, close = true) {
        Spacer(Modifier.height(8.dp))
        SettingsCard {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Default.Info, null, tint = Lime)
                Spacer(Modifier.width(10.dp))
                Text(
                    "Используйте эти схемы для автоматизации через Shortcuts, Tasker или другие приложения. Нажмите на схему, чтобы скопировать.",
                    color = Muted,
                    fontSize = 13.sp
                )
            }
        }
        sections.forEach { (title, rows) ->
            SectionTitle(title)
            SettingsCard {
                rows.forEachIndexed { index, (scheme, subtitle) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable {
                            copyText(context, scheme)
                            scope.launch { snackbar.showSnackbar("Схема скопирована") }
                        }.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(scheme, color = Lime, fontSize = 13.sp)
                            if (subtitle != null) Text(subtitle, color = Muted, fontSize = 12.sp)
                        }
                        Icon(Icons.Default.ContentCopy, "Копировать", tint = Lime)
                    }
                    if (index != rows.lastIndex) HorizontalDivider(color = OutlineGreen)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun BackupScreen(nav: NavHostController, vm: SettingsViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var expanded by remember { mutableStateOf(false) }
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var restorePreview by remember { mutableStateOf<Pair<String, Int>?>(null) }
    val backupJson = remember {
        JSONObject(ProfileStore(context).exportJson())
            .put("settings", JSONObject(vm.repository.exportJson()))
            .toString(2)
    }
    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(backupJson.toByteArray(Charsets.UTF_8)) }
            }.onSuccess { scope.launch { snackbar.showSnackbar("Резервная копия сохранена") } }
                .onFailure { scope.launch { snackbar.showSnackbar("Не удалось сохранить резервную копию") } }
        }
    }
    val restoreBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val raw = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.bufferedReader(Charsets.UTF_8).readText() }
            }.getOrNull().orEmpty()
            val previewCount = runCatching {
                JSONObject(raw).optJSONArray("profiles")?.length() ?: 0
            }.getOrDefault(0)
            if (raw.isNotBlank()) restorePreview = raw to previewCount
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Резервное копирование", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
                    }
                },
                actions = {
                    TextButton(onClick = { nav.popBackStack() }) {
                        Text("Готово", color = Lime, fontWeight = FontWeight.Bold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState())
        ) {
            SettingsCard {
                Column(Modifier.padding(16.dp)) {
                    Text("Создать резервную копию", fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Сохранит всех провайдеров, серверы, профили маршрутизации, избранное и настройки в один файл.",
                        color = Muted,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Дополнительные параметры", modifier = Modifier.weight(1f))
                        Text(if (expanded) "⌃" else "⌄", color = Lime)
                    }
                    AnimatedVisibility(expanded) {
                        Text("В экспорт включаются профили и настройки Goblin VPN.", color = Muted, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { createBackup.launch("goblin-vpn-backup.json") },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Color.Black),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.Upload, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Экспортировать", fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                qrBitmap = runCatching {
                                    BarcodeEncoder().encodeBitmap(
                                        backupJson,
                                        BarcodeFormat.QR_CODE,
                                        700,
                                        700
                                    )
                                }.getOrNull()
                            },
                            modifier = Modifier.weight(1f)
                        ) { Icon(Icons.Default.QrCode, null); Spacer(Modifier.width(6.dp)); Text("Показать QR") }
                        OutlinedButton(
                            onClick = { copyText(context, "incy://backup/" + android.util.Base64.encodeToString(backupJson.toByteArray(), android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP)) },
                            modifier = Modifier.weight(1f)
                        ) { Icon(Icons.Default.ContentCopy, null); Spacer(Modifier.width(6.dp)); Text("Копировать") }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            SettingsCard {
                Column(Modifier.padding(16.dp)) {
                    Text("Восстановить", fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Выберите файл резервной копии. Перед применением вы увидите, что именно будет восстановлено.",
                        color = Muted,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { restoreBackup.launch(arrayOf("application/json")) },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        border = BorderStroke(1.dp, Lime)
                    ) {
                        Icon(Icons.Default.Download, null, tint = Lime)
                        Spacer(Modifier.width(8.dp))
                        Text("Выбрать файл", color = Lime)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF10281A)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Default.Info, null, tint = Lime)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Файл не содержит пароли SOCKS5 и разрешения — они регенерируются автоматически на новом устройстве.",
                        color = Muted,
                        fontSize = 12.sp
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (qrBitmap != null) {
        AlertDialog(
            onDismissRequest = { qrBitmap = null },
            title = { Text("Резервная копия QR") },
            text = {
                androidx.compose.foundation.Image(
                    bitmap = qrBitmap!!.asImageBitmap(),
                    contentDescription = "QR резервной копии",
                    modifier = Modifier.fillMaxWidth().height(300.dp)
                )
            },
            confirmButton = { TextButton(onClick = { qrBitmap = null }) { Text("Закрыть") } }
        )
    }
    restorePreview?.let { (raw, profileCount) ->
        AlertDialog(
            onDismissRequest = { restorePreview = null },
            title = { Text("Применить резервную копию?") },
            text = {
                Text(
                    "Будут восстановлены: $profileCount профилей и настройки приложения.\n\n" +
                        "Пароли SOCKS5 и системные разрешения не применяются."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val root = runCatching { JSONObject(raw) }.getOrNull()
                    if (root != null) {
                        root.optJSONObject("settings")?.let {
                            vm.repository.importJson(it.toString())
                        }
                        val count = ProfileStore(context).importJson(raw)
                        restorePreview = null
                        scope.launch { snackbar.showSnackbar("Восстановлено профилей: $count") }
                    } else {
                        restorePreview = null
                        scope.launch { snackbar.showSnackbar("Недопустимый файл резервной копии") }
                    }
                }) { Text("Восстановить", color = Lime) }
            },
            dismissButton = {
                TextButton(onClick = { restorePreview = null }) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun AdvancedScreen(nav: NavHostController, vm: SettingsViewModel, state: SettingsUiState) {
    var routesDialog by remember { mutableStateOf(false) }
    var routeText by remember(state.excludedRoutes) {
        mutableStateOf(state.excludedRoutes.joinToString("\n"))
    }
    SubscreenScaffold("Расширенные настройки", nav) {
        SectionTitle("СОЕДИНЕНИЯ")
        SettingsCard {
            StepperRow("Таймаут простоя", "Время ожидания для неактивных соединений", state.idleTimeout, 60, 3600, 60) {
                vm.setInt("idle_timeout", it)
            }
            HorizontalDivider(color = OutlineGreen)
            StepperRow("TCP соединений", "Максимум одновременных TCP", state.tcpConnections, 16, 1024, 16) {
                vm.setInt("tcp_connections", it)
            }
            HorizontalDivider(color = OutlineGreen)
            StepperRow("UDP соединений", "Максимум одновременных UDP", state.udpConnections, 16, 512, 16) {
                vm.setInt("udp_connections", it)
            }
        }
        SectionTitle("СЕТЬ")
        SettingsCard {
            SettingsToggle(
                "Анализ трафика",
                "Sniffing для определения протоколов",
                state.trafficAnalysis
            ) { vm.setBoolean("traffic_analysis", it) }
        }
        SectionTitle("ИСКЛЮЧЁННЫЕ МАРШРУТЫ")
        SettingsCard {
            SettingsRow(
                "Исключённые маршруты",
                ">",
                "IP диапазоны, исключённые из туннеля"
            ) { routesDialog = true }
        }
        SectionTitle("ОТЛАДКА")
        SettingsCard {
            Text("Хранение логов", modifier = Modifier.padding(16.dp), fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("1 час", "6 часов", "24 часа", "7 дней", "Всегда").forEach { period ->
                    val selected = state.logPeriod == period
                    Surface(
                        modifier = Modifier.clickable { vm.setString("log_period", period) },
                        shape = RoundedCornerShape(18.dp),
                        color = if (selected) Color(0xFF315A40) else CardGreen,
                        border = BorderStroke(1.dp, if (selected) Lime else OutlineGreen)
                    ) {
                        Text(
                            period,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            color = if (selected) Lime else Muted,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
    if (routesDialog) {
        AlertDialog(
            onDismissRequest = { routesDialog = false },
            title = { Text("Исключённые маршруты") },
            text = {
                OutlinedTextField(
                    value = routeText,
                    onValueChange = { routeText = it },
                    label = { Text("Один IP или CIDR на строку") },
                    placeholder = { Text("10.0.0.0/8\n192.168.0.0/16") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Lime,
                        unfocusedBorderColor = OutlineGreen
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.repository.setStringSet(
                        "excluded_routes",
                        routeText.lineSequence().map(String::trim).filter(String::isNotBlank).toSet()
                    )
                    routesDialog = false
                }) { Text("Сохранить", color = Lime) }
            },
            dismissButton = { TextButton(onClick = { routesDialog = false }) { Text("Отмена") } }
        )
    }
}

@Composable
private fun StepperRow(
    title: String,
    subtitle: String,
    value: Int,
    min: Int,
    max: Int,
    step: Int,
    onValueChange: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontWeight = FontWeight.Medium)
                Spacer(Modifier.width(8.dp))
                Text(value.toString(), color = Lime, fontWeight = FontWeight.Bold)
            }
            Text(subtitle, color = Muted, fontSize = 12.sp)
        }
        OutlinedIconButton(
            enabled = value > min,
            onClick = { onValueChange((value - step).coerceAtLeast(min)) }
        ) {
            Icon(Icons.Default.Remove, null)
        }
        Spacer(Modifier.width(6.dp))
        OutlinedIconButton(
            enabled = value < max,
            onClick = { onValueChange((value + step).coerceAtMost(max)) }
        ) {
            Icon(Icons.Default.Add, null)
        }
    }
}

@Composable
private fun OutlinedIconButton(
    enabled: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    androidx.compose.material3.OutlinedIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(40.dp),
        border = BorderStroke(1.dp, if (enabled) OutlineGreen else OutlineGreen.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(12.dp),
        content = content
    )
}
