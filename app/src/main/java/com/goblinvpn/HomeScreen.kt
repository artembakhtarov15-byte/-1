package com.goblinvpn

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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
    onClipboardImport: () -> Unit,
    onScanQr: () -> Unit,
    onPing: () -> Unit,
    onRefreshSubscription: () -> Unit,
    onSelectProfile: (String) -> Unit,
    onDeleteProfile: () -> Unit,
    onResetProfile: () -> Unit,
    onEditProfile: (String) -> Unit
) {
    var detailsExpanded by rememberSaveable { mutableStateOf(false) }
    var profileMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var addDialogExpanded by rememberSaveable { mutableStateOf(false) }
    var importText by rememberSaveable { mutableStateOf("") }
    var connecting by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.connected) {
        if (state.connected) connecting = false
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
                            connecting = connecting,
                            compact = compact,
                            onClick = {
                                if (!state.connected) connecting = true
                                onToggleVpn()
                            }
                        )
                        Spacer(modifier = Modifier.height(if (compact) 6.dp else 12.dp))
                        Text(
                            text = state.status,
                            color = if (state.connected) Color(0xFF9AFF5A) else Color(0xFFEEF4EF),
                            fontWeight = FontWeight.Bold,
                            fontSize = if (compact) 14.sp else 17.sp
                        )
                        if (!compact) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = state.ping,
                                color = Color(0xFF9FB0A1),
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(if (compact) 8.dp else 14.dp))

                ProfileCard(
                    state = state,
                    compact = compact,
                    detailsExpanded = detailsExpanded,
                    profileMenuExpanded = profileMenuExpanded,
                    onDetailsExpanded = { detailsExpanded = it },
                    onProfileMenuExpanded = { profileMenuExpanded = it },
                    onSelectProfile = onSelectProfile,
                    onPing = onPing,
                    onRefreshSubscription = onRefreshSubscription,
                    onDeleteProfile = onDeleteProfile,
                    onResetProfile = onResetProfile,
                    onEditProfile = onEditProfile
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BottomActionPill(
                        modifier = Modifier.weight(1f),
                        icon = "▣",
                        label = "Из буфера",
                        onClick = onClipboardImport
                    )
                    BottomActionPill(
                        modifier = Modifier.weight(1f),
                        icon = "▦",
                        label = "QR-Код",
                        onClick = onScanQr
                    )
                }

                Spacer(modifier = Modifier.height(if (compact) 10.dp else 18.dp))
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
        initialValue = 0.94f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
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
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (connected) "✓" else "⏻",
                    color = if (connected) Color.White else Color(0xFFF3F8F4),
                    fontSize = if (compact) 46.sp else 52.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = (if (compact) 46 else 52).sp
                )
            }
        }
    }
}

@Composable
private fun ProfileCard(
    state: MainUiState,
    compact: Boolean,
    detailsExpanded: Boolean,
    profileMenuExpanded: Boolean,
    onDetailsExpanded: (Boolean) -> Unit,
    onProfileMenuExpanded: (Boolean) -> Unit,
    onSelectProfile: (String) -> Unit,
    onPing: () -> Unit,
    onRefreshSubscription: () -> Unit,
    onDeleteProfile: () -> Unit,
    onResetProfile: () -> Unit,
    onEditProfile: (String) -> Unit
) {
    val profile = state.profiles.firstOrNull { it.rawUri == state.selectedUri }
        ?: state.profiles.firstOrNull()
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
                Text(
                    text = if (detailsExpanded) "⌄" else "›",
                    modifier = Modifier
                        .clickable { onDetailsExpanded(!detailsExpanded) }
                        .padding(end = 8.dp),
                    color = Color(0xFFBFD0C1),
                    fontSize = 20.sp
                )
                Text("🔥", fontSize = 15.sp)
                Spacer(modifier = Modifier.width(7.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile?.name ?: "Нет профиля",
                        color = Color(0xFFF2F6F2),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!compact) {
                        Text(
                            text = profile?.let { "${it.host}:${it.port}" } ?: "Импортируйте сервер или подписку",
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

            if (!compact) {
                Spacer(modifier = Modifier.height(8.dp))
                androidx.compose.material3.HorizontalDivider(color = Color(0xFF263A2C))
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        modifier = Modifier.size(24.dp),
                        shape = CircleShape,
                        color = Color(0xFF1E3024)
                    ) {
                        Box(contentAlignment = Alignment.Center) { Text("i", color = Color(0xFFBFD0C1), fontSize = 11.sp) }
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
                if (detailsExpanded) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "⚙ Управляйте профилем через меню. 👥 Подключённые приложения настраиваются в экране прокси.",
                        color = Color(0xFF829386),
                        fontSize = 10.sp,
                        lineHeight = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomActionPill(
    modifier: Modifier,
    icon: String,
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
            Text(icon, color = Color(0xFFBFE5C6), fontSize = 16.sp)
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
        title = { Text("Добавить профиль") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("URL, base64 или ссылка") },
                    maxLines = 4
                )
                TextButton(onClick = onScanQr) { Text("Сканировать QR-код") }
            }
        },
        confirmButton = {
            TextButton(onClick = onImport, enabled = value.isNotBlank()) { Text("Импортировать") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}
