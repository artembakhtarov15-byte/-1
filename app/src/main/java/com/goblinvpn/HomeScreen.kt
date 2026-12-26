package com.goblinvpn

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import java.util.Locale

private val HomeDarkColors = darkColorScheme(
    primary = Color(0xFF9AFF5A),
    onPrimary = Color(0xFF102016),
    secondary = Color(0xFFB7D99A),
    background = Color(0xFF070D09),
    surface = Color(0xFF142019),
    surfaceVariant = Color(0xFF1A2B20),
    onBackground = Color(0xFFF2F6F2),
    onSurface = Color(0xFFF2F6F2),
    onSurfaceVariant = Color(0xFF9FB0A1),
    outline = Color(0xFF263A2C),
    error = Color(0xFFFF7474)
)

private enum class HomeActionIcon {
    Clipboard,
    QrCode
}

@Composable
fun GoblinHomeTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = HomeDarkColors, content = content)
}

@Composable
fun HomeScreen(
    state: MainUiState,
    compact: Boolean,
    amoled: Boolean,
    onOpenSettings: () -> Unit,
    onOpenAdd: () -> Unit,
    onToggleVpn: () -> Unit,
    onUpdateNow: () -> Unit,
    onDismissUpdate: () -> Unit,
    onSkipUpdate: () -> Unit,
    onClipboardImport: () -> Unit,
    onScanQr: () -> Unit,
    onPing: () -> Unit,
    onPingAll: (String) -> Unit,
    onRefreshSubscription: () -> Unit,
    onSelectProfile: (String) -> Unit,
    onToggleSubscription: (String) -> Unit,
    onCollapseSubscriptions: () -> Unit,
    onSelectServer: (String, String) -> Unit,
    onToggleServerSort: () -> Unit,
    onToggleServerFavorite: (String, String) -> Unit,
    onDeleteProfile: () -> Unit,
    onResetProfile: () -> Unit,
    onEditProfile: (String) -> Unit,
    onCopyServerConfig: (ServerItem) -> Unit,
    onShareServerConfig: (ServerItem) -> Unit,
    onDeleteServer: (String, String) -> Unit
) {
    var profileMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var addDialogExpanded by rememberSaveable { mutableStateOf(false) }
    var importText by rememberSaveable { mutableStateOf("") }
    var connecting by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.connected, state.status) {
        if (state.connected || state.status != "Отсоединён") connecting = false
    }

    val isConnecting = connecting || state.status == "Подключение..."
    val pingLatency = pingLatency(state.ping)
    val pingLatencyValue = if (pingLatency != null) {
        stringResource(R.string.connection_latency_value, pingLatency)
    } else {
        null
    }
    val pingIp = pingIp(state.ping)
    val pingMessage = pingMessage(state.ping)
    val pingNotChecked = stringResource(R.string.connection_ping_not_checked)
    val connectedLabel = stringResource(R.string.connection_connected)
    val disconnectedLabel = stringResource(R.string.connection_disconnected)
    val connectingLabel = stringResource(R.string.connection_connecting)
    val connectedPing = pingLatencyValue
        ?: stringResource(R.string.connection_ping_value, pingMessage ?: pingNotChecked)
    val connectedIp = if (pingIp == null) null else stringResource(R.string.connection_ip_value, pingIp)
    val disconnectedDetail = when {
        pingLatencyValue != null -> stringResource(R.string.connection_ping_value, pingLatencyValue)
        state.status != "Отсоединён" -> localizedConnectionStatus(state.status)
        pingMessage != null -> stringResource(R.string.connection_ping_value, pingMessage)
        else -> stringResource(R.string.connection_ping_value, pingNotChecked)
    }
    val connectionSummary = when {
        isConnecting -> connectingLabel
        state.connected -> listOfNotNull(
            connectedLabel,
            connectedPing,
            connectedIp
        ).joinToString(" · ")
        else -> listOf(disconnectedLabel, disconnectedDetail).joinToString(" · ")
    }

    val colors = HomeDarkColors.copy(
        background = if (amoled) Color.Black else Color(0xFF070D09),
        surface = if (amoled) Color(0xFF101511) else Color(0xFF142019)
    )

    MaterialTheme(colorScheme = colors) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF12261A), Color(0xFF070D09)),
                        radius = 980f
                    )
                )
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 18.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onOpenSettings) {
                        Text("⚙", color = Color(0xFF9AFF5A), fontSize = 21.sp)
                    }
                    IconButton(onClick = {
                        importText = ""
                        addDialogExpanded = true
                        onOpenAdd()
                    }) {
                        Text("＋", color = Color(0xFFEFF7F0), fontSize = 25.sp, fontWeight = FontWeight.Light)
                    }
                }

                Spacer(modifier = Modifier.height(if (compact) 8.dp else 18.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CentralPowerButton(
                            connected = state.connected,
                            connecting = isConnecting,
                            compact = compact,
                            onClick = {
                                if (!state.connected) connecting = true
                                onToggleVpn()
                            }
                        )
                        Spacer(modifier = Modifier.height(if (compact) 6.dp else 12.dp))
                        Text(
                            text = connectionSummary,
                            color = if (state.connected) Color(0xFF9AFF5A) else Color(0xFFEEF4EF),
                            fontWeight = FontWeight.Bold,
                            fontSize = if (compact) 14.sp else 17.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(if (compact) 8.dp else 14.dp))

                ProfileCard(
                    state = state,
                    compact = compact,
                    profileMenuExpanded = profileMenuExpanded,
                    onProfileMenuExpanded = { profileMenuExpanded = it },
                    onSelectProfile = onSelectProfile,
                    onPingAll = onPingAll,
                    onToggleSubscription = onToggleSubscription,
                    onCollapseSubscriptions = onCollapseSubscriptions,
                    onSelectServer = onSelectServer,
                    onToggleServerSort = onToggleServerSort,
                    onToggleServerFavorite = onToggleServerFavorite,
                    onPing = onPing,
                    onRefreshSubscription = onRefreshSubscription,
                    onDeleteProfile = onDeleteProfile,
                    onResetProfile = onResetProfile,
                    onEditProfile = onEditProfile,
                    onCopyServerConfig = onCopyServerConfig,
                    onShareServerConfig = onShareServerConfig,
                    onDeleteServer = onDeleteServer,
                    onAddSubscription = {
                        importText = ""
                        addDialogExpanded = true
                    }
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BottomActionPill(
                        modifier = Modifier.weight(1f),
                        icon = HomeActionIcon.Clipboard,
                        label = stringResource(R.string.home_clipboard),
                        onClick = onClipboardImport
                    )
                    BottomActionPill(
                        modifier = Modifier.weight(1f),
                        icon = HomeActionIcon.QrCode,
                        label = stringResource(R.string.home_qr),
                        onClick = onScanQr
                    )
                }

                Spacer(modifier = Modifier.height(if (compact) 10.dp else 18.dp))
            }

            if (state.updateAvailable) {
                AlertDialog(
                    onDismissRequest = onDismissUpdate,
                    title = { Text(stringResource(R.string.update_available)) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(stringResource(R.string.update_ready, state.updateTag))
                            if (state.updateChangelog.isNotBlank()) {
                                Text(
                                    state.updateChangelog.take(900),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 13.sp
                                )
                            }
                            if (state.updateSha256.length != 64) {
                                Text(
                                    stringResource(R.string.update_checksum_error),
                                    color = MaterialTheme.colorScheme.error,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(
                            onClick = onUpdateNow,
                            enabled = state.updateSha256.matches(Regex("(?i)[0-9a-f]{64}"))
                        ) { Text(stringResource(R.string.update_install)) }
                    },
                    dismissButton = {
                        Row {
                            TextButton(onClick = onDismissUpdate) { Text(stringResource(R.string.update_later)) }
                            TextButton(onClick = onSkipUpdate) { Text(stringResource(R.string.update_skip)) }
                        }
                    }
                )
            }

            if (addDialogExpanded) {
                AddProfileDialog(
                    value = importText,
                    onValueChange = { importText = it },
                    onDismiss = { addDialogExpanded = false },
                    onImport = {
                        addDialogExpanded = false
                        onEditProfile(importText)
                    },
                    onScanQr = {
                        addDialogExpanded = false
                        onScanQr()
                    }
                )
            }
        }
    }
}

@Composable
private fun CentralPowerButton(
    connected: Boolean,
    connecting: Boolean,
    compact: Boolean,
    onClick: () -> Unit
) {
    val diameter = if (compact) 188.dp else 214.dp
    val transition = rememberInfiniteTransition(label = "power-pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.985f,
        targetValue = 1.015f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val connectingRotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing)),
        label = "connecting-rotation"
    )

    val glowColor by animateColorAsState(
        targetValue = if (connected) Color(0xFF5FE17A) else if (connecting) Color(0xFFB9E86B) else Color(0xFF2E5E3E),
        animationSpec = tween(500),
        label = "glow"
    )

    Box(modifier = Modifier.size(diameter), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(diameter)
                .scale(if (connected || connecting) pulse else 1f)
                .border(1.dp, glowColor.copy(alpha = 0.18f), CircleShape)
                .background(glowColor.copy(alpha = if (connected) 0.10f else 0.05f), CircleShape)
        )
        Box(
            modifier = Modifier
                .size(diameter - 16.dp)
                .border(9.dp, glowColor.copy(alpha = 0.12f), CircleShape)
        )
        Box(
            modifier = Modifier
                .size(diameter - 34.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            if (connected) Color(0xFF4D965F) else Color(0xFF2E5E3E),
                            if (connected) Color(0xFF2D603B) else Color(0xFF1B3826)
                        )
                    )
                )
                .border(1.dp, Color(0xFF82B892).copy(alpha = 0.30f), CircleShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .size(56.dp)
                    .scale(if (connected || connecting) pulse else 1f)
                    .semantics {
                        contentDescription = when {
                            connected -> "VPN подключён"
                            connecting -> "VPN подключается"
                            else -> "Подключить VPN"
                        }
                    }
            ) {
                val strokeWidth = 4.dp.toPx()
                val shield = Path().apply {
                    moveTo(size.width * 0.5f, size.height * 0.05f)
                    lineTo(size.width * 0.88f, size.height * 0.19f)
                    lineTo(size.width * 0.84f, size.height * 0.57f)
                    cubicTo(size.width * 0.81f, size.height * 0.76f, size.width * 0.66f, size.height * 0.91f, size.width * 0.5f, size.height * 0.97f)
                    cubicTo(size.width * 0.34f, size.height * 0.91f, size.width * 0.19f, size.height * 0.76f, size.width * 0.16f, size.height * 0.57f)
                    lineTo(size.width * 0.12f, size.height * 0.19f)
                    close()
                }
                val iconColor = when {
                    connected -> Color(0xFFB8E986)
                    connecting -> Color.White
                    else -> Color(0xFF07140B).copy(alpha = 0.85f)
                }
                drawPath(
                    path = shield,
                    color = iconColor,
                    style = Stroke(strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                if (connected) {
                    val checkmark = Path().apply {
                        moveTo(size.width * 0.32f, size.height * 0.53f)
                        lineTo(size.width * 0.45f, size.height * 0.66f)
                        lineTo(size.width * 0.69f, size.height * 0.39f)
                    }
                    drawPath(
                        checkmark,
                        iconColor,
                        style = Stroke(strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                } else {
                    val arcSize = size.minDimension * 0.34f
                    drawArc(
                        color = iconColor,
                        startAngle = if (connecting) connectingRotation else 135f,
                        sweepAngle = 270f,
                        useCenter = false,
                        topLeft = androidx.compose.ui.geometry.Offset((size.width - arcSize) / 2f, size.height * 0.39f),
                        size = androidx.compose.ui.geometry.Size(arcSize, arcSize),
                        style = Stroke(strokeWidth, cap = StrokeCap.Round)
                    )
                    drawLine(
                        color = iconColor,
                        start = androidx.compose.ui.geometry.Offset(size.width * 0.5f, size.height * 0.32f),
                        end = androidx.compose.ui.geometry.Offset(size.width * 0.5f, size.height * 0.52f),
                        strokeWidth = strokeWidth,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileCard(
    state: MainUiState,
    compact: Boolean,
    profileMenuExpanded: Boolean,
    onProfileMenuExpanded: (Boolean) -> Unit,
    onSelectProfile: (String) -> Unit,
    onPing: () -> Unit,
    onPingAll: (String) -> Unit,
    onRefreshSubscription: () -> Unit,
    onToggleSubscription: (String) -> Unit,
    onCollapseSubscriptions: () -> Unit,
    onSelectServer: (String, String) -> Unit,
    onToggleServerSort: () -> Unit,
    onToggleServerFavorite: (String, String) -> Unit,
    onDeleteProfile: () -> Unit,
    onResetProfile: () -> Unit,
    onEditProfile: (String) -> Unit,
    onCopyServerConfig: (ServerItem) -> Unit,
    onShareServerConfig: (ServerItem) -> Unit,
    onDeleteServer: (String, String) -> Unit,
    onAddSubscription: () -> Unit
) {
    val profile = state.profiles.firstOrNull { it.rawUri == state.selectedUri }
        ?: state.profiles.firstOrNull()
    val subscription = state.subscriptionProfiles.firstOrNull { sub ->
        sub.servers.any { it.rawConfig == state.selectedUri }
    } ?: state.subscriptionProfiles.firstOrNull()
    val subscriptionExpanded = subscription != null &&
        state.expandedSubscriptionIds.contains(subscription.id)
    val activeServer = subscription?.servers?.firstOrNull { it.id == subscription.activeServerId }
    var serverSearch by rememberSaveable(subscription?.id) { mutableStateOf("") }
    var confirmActiveServerDelete by rememberSaveable { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF142019)),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF263A2C))
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { subscription?.let { onToggleSubscription(it.id) } },
                    enabled = subscription != null
                ) {
                    Canvas(
                        modifier = Modifier
                            .size(20.dp)
                            .rotate(if (subscriptionExpanded) 90f else 0f)
                    ) {
                        val chevron = Path().apply {
                            moveTo(size.width * 0.38f, size.height * 0.2f)
                            lineTo(size.width * 0.68f, size.height * 0.5f)
                            lineTo(size.width * 0.38f, size.height * 0.8f)
                        }
                        drawPath(
                            chevron,
                            Color(0xFFBFD0C1),
                            style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                }
                Text("🔥", fontSize = 15.sp)
                Spacer(modifier = Modifier.width(7.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = subscription?.name ?: profile?.name ?: stringResource(R.string.profile_empty_title),
                        color = Color(0xFFF2F6F2),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!compact) {
                        Text(
                            text = subscription?.let { sub ->
                                activeServer
                                    ?.let { "Активен: ${activeServerLabel(it)}" }
                                    ?: "${sub.servers.size} серверов"
                            } ?: profile?.let { "${it.host}:${it.port}" }
                                ?: stringResource(R.string.profile_empty_message),
                            color = Color(0xFF96A89A),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Text("★", color = Color(0xFF9AFF5A), fontSize = 14.sp)
                Spacer(modifier = Modifier.width(4.dp))
                IconButton(onClick = onRefreshSubscription) { Text("↻", color = Color(0xFFEAF3EC), fontSize = 18.sp) }
                IconButton(onClick = onPing) { Text("◔", color = Color(0xFFB8D9C0), fontSize = 17.sp) }
                Box {
                    IconButton(onClick = { onProfileMenuExpanded(true) }) { Text("⋮", color = Color(0xFFF2F6F2), fontSize = 20.sp) }
                    DropdownMenu(
                        expanded = profileMenuExpanded,
                        onDismissRequest = { onProfileMenuExpanded(false) }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.server_make_primary)) },
                            enabled = activeServer != null,
                            onClick = {
                                onProfileMenuExpanded(false)
                                subscription?.let { sub ->
                                    activeServer?.let { onSelectServer(sub.id, it.id) }
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.server_copy_config)) },
                            enabled = activeServer != null,
                            onClick = {
                                onProfileMenuExpanded(false)
                                activeServer?.let(onCopyServerConfig)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.server_share_config)) },
                            enabled = activeServer != null,
                            onClick = {
                                onProfileMenuExpanded(false)
                                activeServer?.let(onShareServerConfig)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.server_delete), color = MaterialTheme.colorScheme.error) },
                            enabled = activeServer != null,
                            onClick = {
                                onProfileMenuExpanded(false)
                                confirmActiveServerDelete = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Редактировать") },
                            onClick = {
                                onProfileMenuExpanded(false)
                                onEditProfile(profile?.rawUri.orEmpty())
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Сбросить") },
                            onClick = {
                                onProfileMenuExpanded(false)
                                onResetProfile()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Удалить", color = MaterialTheme.colorScheme.error) },
                            onClick = {
                                onProfileMenuExpanded(false)
                                onDeleteProfile()
                            }
                        )
                    }
                }
            }

            if (profile == null && subscription == null) {
                TextButton(
                    onClick = onAddSubscription,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.add_subscription_link))
                }
            }

            if (!compact) {
                Spacer(modifier = Modifier.height(8.dp))
                androidx.compose.material3.HorizontalDivider(color = Color(0xFF263A2C))
                Spacer(modifier = Modifier.height(8.dp))
                if (subscription == null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            modifier = Modifier.size(24.dp),
                            shape = CircleShape,
                            color = Color(0xFF1E3024)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("i", color = Color(0xFFBFD0C1), fontSize = 11.sp)
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Сервер: ${profile?.host ?: "не выбран"}",
                            modifier = Modifier.weight(1f),
                            color = Color(0xFF9FB0A1),
                            fontSize = 11.sp
                        )
                        Text("↗", color = Color(0xFF9AFF5A), fontSize = 16.sp)
                    }
                }
                val usedBytes = subscription?.trafficUsedBytes
                val totalBytes = subscription?.trafficTotalBytes
                if (usedBytes != null || subscription?.expiresAt != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    if (usedBytes != null && totalBytes != null && totalBytes > 0L) {
                        Text(
                            text = formatTrafficUsage(usedBytes, totalBytes),
                            color = Color(0xFF9FB0A1),
                            fontSize = 11.sp
                        )
                        val progress = (usedBytes.toDouble() / totalBytes).coerceIn(0.0, 1.0).toFloat()
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                        ) {
                            val radius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f)
                            drawRoundRect(
                                color = Color(0xFF263A2C),
                                cornerRadius = radius
                            )
                            drawRoundRect(
                                color = Color(0xFF9AFF5A),
                                size = androidx.compose.ui.geometry.Size(size.width * progress, size.height),
                                cornerRadius = radius
                            )
                        }
                    } else if (usedBytes != null) {
                        Text(
                            text = formatTrafficBytes(usedBytes),
                            color = Color(0xFF9FB0A1),
                            fontSize = 11.sp
                        )
                    }
                    subscription?.expiresAt?.let { expiry ->
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (expiry == SUBSCRIPTION_NEVER_EXPIRES) {
                                stringResource(R.string.subscription_never_expires)
                            } else {
                                stringResource(R.string.subscription_expires, expiry)
                            },
                            color = Color(0xFF9FB0A1),
                            fontSize = 11.sp
                        )
                    }
                }
            }

            AnimatedVisibility(visible = subscriptionExpanded) {
                if (subscription != null) {
                    Column {
                        HorizontalDivider(color = Color(0xFF263A2C))
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (state.sortServersByPing) "Сортировать: пинг" else "Сортировать: страна",
                                modifier = Modifier.clickable(onClick = onToggleServerSort),
                                color = Color(0xFF9FB0A1),
                                fontSize = 11.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Text(
                                    text = "Проверить все",
                                    modifier = Modifier.clickable { onPingAll(subscription.id) },
                                    color = Color(0xFFB8E986),
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = "Скрыть все",
                                    modifier = Modifier.clickable(onClick = onCollapseSubscriptions),
                                    color = Color(0xFF9AFF5A),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        OutlinedTextField(
                            value = serverSearch,
                            onValueChange = { serverSearch = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text(stringResource(R.string.server_search)) }
                        )
                        if (subscription.servers.isEmpty()) {
                            Text(
                                text = "Подписка не содержит доступных серверов",
                                color = Color(0xFF9FB0A1),
                                fontSize = 12.sp,
                                modifier = Modifier.fillMaxWidth().padding(16.dp)
                            )
                        } else {
                            val matchingServers = subscription.servers.filter { server ->
                                val query = serverSearch.trim()
                                query.isBlank() || listOfNotNull(
                                    server.name,
                                    server.countryCode,
                                    server.protocolLabel,
                                    server.host
                                ).any { it.contains(query, ignoreCase = true) }
                            }
                            val sortedServers = if (state.sortServersByPing) {
                                matchingServers.sortedWith(
                                    compareByDescending<ServerItem> { it.isFavorite }
                                        .thenBy { it.pingMs?.takeIf { ping -> ping >= 0 } ?: Int.MAX_VALUE }
                                )
                            } else {
                                matchingServers.sortedWith(
                                    compareByDescending<ServerItem> { it.isFavorite }
                                        .thenBy { it.countryCode ?: "ZZ" }
                                        .thenBy { it.name.lowercase() }
                                )
                            }
                            if (sortedServers.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.server_search_empty),
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    color = Color(0xFF9FB0A1),
                                    textAlign = TextAlign.Center
                                )
                            } else {
                                LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                                    items(sortedServers, key = { it.id }) { server ->
                                        ServerRow(
                                            server = server,
                                            selected = server.id == subscription.activeServerId,
                                            onClick = { onSelectServer(subscription.id, server.id) },
                                            onToggleFavorite = {
                                                onToggleServerFavorite(subscription.id, server.id)
                                            },
                                            onMakePrimary = { onSelectServer(subscription.id, server.id) },
                                            onCopyConfig = { onCopyServerConfig(server) },
                                            onShareConfig = { onShareServerConfig(server) },
                                            onDelete = { onDeleteServer(subscription.id, server.id) }
                                        )
                                        if (server.id != sortedServers.lastOrNull()?.id) {
                                            HorizontalDivider(color = Color(0xFF263A2C).copy(alpha = 0.65f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (confirmActiveServerDelete && activeServer != null && subscription != null) {
                AlertDialog(
                    onDismissRequest = { confirmActiveServerDelete = false },
                    title = { Text(stringResource(R.string.server_delete_title)) },
                    text = { Text(stringResource(R.string.server_delete_message, activeServer.name)) },
                    confirmButton = {
                        TextButton(onClick = {
                            confirmActiveServerDelete = false
                            onDeleteServer(subscription.id, activeServer.id)
                        }) {
                            Text(stringResource(R.string.server_delete), color = MaterialTheme.colorScheme.error)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { confirmActiveServerDelete = false }) {
                            Text(stringResource(R.string.cancel))
                        }
                    }
                )
            }
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun ServerRow(
    server: ServerItem,
    selected: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMakePrimary: () -> Unit,
    onCopyConfig: () -> Unit,
    onShareConfig: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by rememberSaveable(server.id) { mutableStateOf(false) }
    var confirmDelete by rememberSaveable(server.id) { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = { menuExpanded = true }
                )
                .background(if (selected) Color(0xFF1E3A28) else Color.Transparent)
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(server.flagEmoji ?: "🌐", fontSize = 21.sp)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = server.name,
                    color = Color(0xFFF2F6F2),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = server.protocolLabel,
                    color = Color(0xFF8FA898),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (server.pingMs != null) {
                Spacer(modifier = Modifier.width(6.dp))
                val pingColor = when {
                    server.pingMs < 0 -> Color(0xFFFF7474)
                    server.pingMs < 150 -> Color(0xFF7CE38B)
                    server.pingMs < 300 -> Color(0xFFFFD166)
                    else -> Color(0xFFFF7474)
                }
                Text(
                    if (server.pingMs < 0) "таймаут" else "${server.pingMs} ms",
                    color = pingColor,
                    fontSize = 10.sp
                )
            }
            Text(
                text = if (server.isFavorite) "★" else "☆",
                modifier = Modifier.clickable(onClick = onToggleFavorite).padding(horizontal = 4.dp),
                color = if (server.isFavorite) Color(0xFF9AFF5A) else Color(0xFF8FA898),
                fontSize = 17.sp
            )
            if (selected) {
                Spacer(modifier = Modifier.width(6.dp))
                Text("✓", color = Color(0xFF7CE38B), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        }
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.server_make_primary)) },
                onClick = { menuExpanded = false; onMakePrimary() }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.server_copy_config)) },
                onClick = { menuExpanded = false; onCopyConfig() }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.server_share_config)) },
                onClick = { menuExpanded = false; onShareConfig() }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.server_delete), color = MaterialTheme.colorScheme.error) },
                onClick = { menuExpanded = false; confirmDelete = true }
            )
        }
        if (confirmDelete) {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text(stringResource(R.string.server_delete_title)) },
                text = { Text(stringResource(R.string.server_delete_message, server.name)) },
                confirmButton = {
                    TextButton(onClick = { confirmDelete = false; onDelete() }) {
                        Text(stringResource(R.string.server_delete), color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDelete = false }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            )
        }
    }
}

private fun formatTrafficBytes(bytes: Long): String {
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unitIndex = 0
    while (value >= 1024 && unitIndex < units.lastIndex) {
        value /= 1024
        unitIndex++
    }
    return if (unitIndex == 0) "${value.toLong()} ${units[unitIndex]}"
    else "%.1f %s".format(Locale.getDefault(), value, units[unitIndex])
}

private fun formatTrafficUsage(usedBytes: Long, totalBytes: Long): String {
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var divisor = 1.0
    var unitIndex = 0
    while (totalBytes / divisor >= 1024 && unitIndex < units.lastIndex) {
        divisor *= 1024
        unitIndex++
    }
    fun amount(bytes: Long): String =
        "%.1f".format(Locale.getDefault(), bytes.toDouble() / divisor)
            .removeSuffix(".0")
            .removeSuffix(",0")

    return "${amount(usedBytes)} / ${amount(totalBytes)} ${units[unitIndex]}"
}

private fun activeServerLabel(server: ServerItem): String {
    val name = server.name.takeIf {
        it.isNotBlank() && it != server.host && it != "${server.host}:${server.port}"
    }
    val label = name ?: server.countryCode ?: server.host
    return listOfNotNull(
        server.flagEmoji?.takeIf { name != null },
        label,
        server.countryCode?.takeIf { name != null }
    ).joinToString(" · ")
}

private fun pingLatency(ping: String): String? =
    Regex("""(\d+(?:[.,]\d+)?)\s*(?:мс|ms)""", RegexOption.IGNORE_CASE)
        .find(ping)
        ?.groupValues
        ?.getOrNull(1)

private fun pingIp(ping: String): String? =
    Regex("""\bIP\s*:?\s*([0-9a-fA-F:.]+)""", RegexOption.IGNORE_CASE)
        .find(ping)
        ?.groupValues
        ?.getOrNull(1)

private fun pingMessage(ping: String): String? =
    ping.replace(Regex("""^(?:VPN работает|Пинг)\s*:\s*""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s*[·|]\s*IP\s*:?.*$""", RegexOption.IGNORE_CASE), "")
        .trim()
        .takeIf(String::isNotBlank)

@Composable
private fun localizedConnectionStatus(status: String): String = when (status) {
    "Подключено" -> stringResource(R.string.connection_connected)
    "Отсоединён" -> stringResource(R.string.connection_disconnected)
    "Подключение..." -> stringResource(R.string.connection_connecting)
    else -> status
}

@Composable
private fun BottomActionPill(
    modifier: Modifier,
    icon: HomeActionIcon,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF1A2B20),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2C4435))
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Canvas(modifier = Modifier.size(20.dp)) {
                val iconColor = Color(0xFFBFE5C6)
                val stroke = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                when (icon) {
                    HomeActionIcon.Clipboard -> {
                        val clipboard = Path().apply {
                            moveTo(size.width * 0.28f, size.height * 0.2f)
                            lineTo(size.width * 0.38f, size.height * 0.2f)
                            lineTo(size.width * 0.42f, size.height * 0.08f)
                            lineTo(size.width * 0.62f, size.height * 0.08f)
                            lineTo(size.width * 0.66f, size.height * 0.2f)
                            lineTo(size.width * 0.76f, size.height * 0.2f)
                            lineTo(size.width * 0.76f, size.height * 0.9f)
                            lineTo(size.width * 0.24f, size.height * 0.9f)
                            lineTo(size.width * 0.24f, size.height * 0.2f)
                            close()
                        }
                        drawPath(clipboard, iconColor, style = stroke)
                        drawLine(
                            iconColor,
                            androidx.compose.ui.geometry.Offset(size.width * 0.36f, size.height * 0.48f),
                            androidx.compose.ui.geometry.Offset(size.width * 0.64f, size.height * 0.48f),
                            strokeWidth = stroke.width
                        )
                        drawLine(
                            iconColor,
                            androidx.compose.ui.geometry.Offset(size.width * 0.36f, size.height * 0.66f),
                            androidx.compose.ui.geometry.Offset(size.width * 0.64f, size.height * 0.66f),
                            strokeWidth = stroke.width
                        )
                    }
                    HomeActionIcon.QrCode -> {
                        val cell = size.minDimension / 14f
                        val finderSize = cell * 7f
                        val right = size.width - finderSize
                        val bottom = size.height - finderSize
                        listOf(
                            androidx.compose.ui.geometry.Offset(0f, 0f),
                            androidx.compose.ui.geometry.Offset(right, 0f),
                            androidx.compose.ui.geometry.Offset(0f, bottom)
                        ).forEach { origin ->
                            val outer = Path().apply {
                                moveTo(origin.x, origin.y)
                                lineTo(origin.x + finderSize, origin.y)
                                lineTo(origin.x + finderSize, origin.y + finderSize)
                                lineTo(origin.x, origin.y + finderSize)
                                close()
                            }
                            drawPath(outer, iconColor, style = stroke)
                            val middle = Path().apply {
                                moveTo(origin.x + cell, origin.y + cell)
                                lineTo(origin.x + finderSize - cell, origin.y + cell)
                                lineTo(origin.x + finderSize - cell, origin.y + finderSize - cell)
                                lineTo(origin.x + cell, origin.y + finderSize - cell)
                                close()
                            }
                            drawPath(middle, iconColor, style = stroke)
                            drawRect(
                                iconColor,
                                topLeft = androidx.compose.ui.geometry.Offset(origin.x + cell * 2f, origin.y + cell * 2f),
                                size = androidx.compose.ui.geometry.Size(cell * 3f, cell * 3f)
                            )
                        }
                        drawRect(
                            iconColor,
                            topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.57f, size.height * 0.58f),
                            size = androidx.compose.ui.geometry.Size(cell, cell)
                        )
                        drawRect(
                            iconColor,
                            topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.78f, size.height * 0.78f),
                            size = androidx.compose.ui.geometry.Size(cell, cell)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(label, color = Color(0xFFF2F6F2), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun AddProfileDialog(
    value: String,
    onValueChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onImport: () -> Unit,
    onScanQr: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.profile_add_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.profile_add_input)) },
                    maxLines = 4
                )
                TextButton(onClick = onScanQr) { Text(stringResource(R.string.profile_scan_qr)) }
            }
        },
        confirmButton = {
            TextButton(onClick = onImport, enabled = value.isNotBlank()) {
                Text(stringResource(R.string.profile_import))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}
