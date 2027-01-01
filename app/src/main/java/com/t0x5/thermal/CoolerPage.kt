package com.t0x5.thermal

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent as MiRow
import top.yukonga.miuix.kmp.basic.Icon as MiIcon
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.CoolingFan
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun CoolerEntry(open: () -> Unit) {
    if (LocalMi.current) {
        MiSection {
            MiRow(
                title = "飞智散热器",
                summary = "蓝牙连接 · 实时活动",
                startAction = {
                    MiIcon(
                        MiuixIcons.Symbol.CoolingFan.toImageVector(weight = 620f),
                        null,
                        Modifier.size(22.dp),
                        tint = MiuixTheme.colorScheme.onSurface,
                    )
                },
                endActions = { MiNext() },
                onClick = open,
                insideMargin = PaddingValues(20.dp, 15.dp),
            )
        }
    } else {
        val c = MaterialTheme.colorScheme
        Surface(onClick = open, shape = RoundedCornerShape(26.dp), color = c.surfaceContainer) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    Modifier.size(40.dp).background(c.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        MiuixIcons.Symbol.CoolingFan.toImageVector(weight = 620f),
                        null,
                        Modifier.size(22.dp),
                        tint = c.onPrimaryContainer,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        "飞智散热器",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "蓝牙连接 · 实时活动",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.onSurfaceVariant,
                    )
                }
                MiNext()
            }
        }
    }
}

@Composable
internal fun CoolerPage(back: () -> Unit) {
    val ctx = LocalContext.current
    val state by CoolerRepository.state.collectAsState()
    val c = MaterialTheme.colorScheme

    LaunchedEffect(Unit) { CoolerRepository.init(ctx) }

    val requiredPermissions =
        remember {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                arrayOf(
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_CONNECT,
                )
            else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    fun hasBlePermission(): Boolean =
        requiredPermissions.all {
            ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED
        }
    val scanLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { result ->
            if (result.values.all { it }) {
                CoolerRepository.init(ctx)
                CoolerRepository.startScan()
            }
        }
    val notificationLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { result ->
            if (result[Manifest.permission.POST_NOTIFICATIONS] != false) {
                CoolerRepository.setLive(ctx, true)
            }
        }
    var askedNotify by remember { mutableStateOf(false) }
    LaunchedEffect(state.live) {
        if (state.live && !askedNotify && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                ctx,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            askedNotify = true
            notificationLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        }
    }

    var batteryTemp by remember { mutableStateOf<Float?>(null) }
    DisposableEffect(ctx) {
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    val t =
                        intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -999) ?: -999
                    if (t > 0) batteryTemp = t / 10f
                }
            }
        val sticky =
            ContextCompat.registerReceiver(
                ctx,
                receiver,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        val t = sticky?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -999) ?: -999
        if (t > 0) batteryTemp = t / 10f
        onDispose { runCatching { ctx.unregisterReceiver(receiver) } }
    }

    var cpuTemp by remember { mutableStateOf<Float?>(null) }
    var showRename by remember { mutableStateOf(false) }
    var nameDraft by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            cpuTemp = withContext(Dispatchers.IO) { CoolerTemps.readCpuTemp() }
            batteryTemp =
                withContext(Dispatchers.IO) { CoolerTemps.readBatteryTemp(ctx) } ?: batteryTemp
            delay(2000)
        }
    }

    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp)
            .padding(top = 6.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = back, modifier = Modifier.size(40.dp)) {
                Icon(
                    MiuixIcons.Symbol.ChevronBackward.toImageVector(weight = 620f),
                    "返回",
                    Modifier.size(26.dp),
                    tint = c.onSurface,
                )
            }
            Text(
                state.displayName,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = c.onSurface,
                maxLines = 1,
            )
            TextButton(
                onClick = {
                    nameDraft = state.customName
                    showRename = true
                }
            ) {
                Text("重命名", fontSize = 13.sp)
            }
            Spacer(Modifier.weight(1f))
            when {
                state.connected -> {
                    Box(Modifier.size(8.dp).background(Color(0xFF34D399), CircleShape))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "已连接",
                        fontSize = 13.sp,
                        color = Color(0xFF34D399),
                        fontWeight = FontWeight.Medium,
                    )
                }
                state.scanning -> Text("扫描中…", fontSize = 13.sp, color = c.onSurfaceVariant)
            }
        }
        CoolerHeroCard(state, cpuTemp, batteryTemp)
        CoolerConnectionCard(
            state = state,
            onScan = {
                if (hasBlePermission()) {
                    CoolerRepository.init(ctx)
                    CoolerRepository.startScan()
                } else {
                    scanLauncher.launch(requiredPermissions)
                }
            },
            onDisconnect = { CoolerRepository.disconnect() },
        )
        CoolerModeCard(state)
        CoolerLedCard(state)
        CoolerTimerCard(state)
        CoolerTemperatureCard(state)
        CoolerFusionCard()
        CoolerLiveCard(
            state = state,
            onChange = { on ->
                if (on) {
                    if (Build.VERSION.SDK_INT >= 33 &&
                        ContextCompat.checkSelfPermission(
                            ctx,
                            Manifest.permission.POST_NOTIFICATIONS,
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationLauncher.launch(
                            arrayOf(Manifest.permission.POST_NOTIFICATIONS)
                        )
                    } else {
                        CoolerRepository.init(ctx)
                        CoolerRepository.setLive(ctx, true)
                    }
                } else {
                    CoolerRepository.setLive(ctx, false)
                }
            },
        )
    }
    if (showRename) {
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text("自定义名称") },
            text = {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    singleLine = true,
                    label = { Text("散热器名称") },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        CoolerRepository.setCustomName(nameDraft)
                        showRename = false
                    }
                ) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRename = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun CoolerHeroCard(
    state: CoolerState,
    cpuTemp: Float?,
    batteryTemp: Float?,
) {
    val c = MaterialTheme.colorScheme
    val status = state.status
    val tempText = status?.let { "${CoolerProtocol.formatTemp(it.coldTempC)}°C" } ?: "--"
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = c.surfaceContainer,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("冷面温度", fontSize = 13.sp, color = c.onSurfaceVariant)
                    Text(
                        tempText,
                        fontSize = 46.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.onSurface,
                    )
                }
                CoolerFanBadge(state.connected, status?.fanRpm ?: 0)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                CoolerMetric(
                    "CPU",
                    cpuTemp?.let { String.format(java.util.Locale.US, "%.1f°C", it) } ?: "—",
                )
                CoolerMetric(
                    "电池",
                    batteryTemp?.let { String.format(java.util.Locale.US, "%.0f°C", it) }
                        ?: "—",
                )
                CoolerMetric("热面", status?.let { "${it.hotTempC}°C" } ?: "—")
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                CoolerMetric("转速", status?.let { "${it.fanRpm} RPM" } ?: "—")
                CoolerMetric("制冷档", status?.let { "${it.coldLevel}" } ?: "—")
                CoolerMetric("风扇档", status?.let { "${it.windLevel}" } ?: "—")
            }
        }
    }
}

@Composable
private fun CoolerFanBadge(connected: Boolean, rpm: Int) {
    val transition = rememberInfiniteTransition(label = "coolerFan")
    val angle by
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec =
                infiniteRepeatable(
                    animation =
                        tween(
                            durationMillis = if (connected && rpm > 0) 900 else 4000,
                            easing = LinearEasing,
                        ),
                    repeatMode = RepeatMode.Restart,
                ),
            label = "coolerFanAngle",
        )
    Box(
        Modifier.size(104.dp)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(listOf(Color(0xFF38BDF8), Color(0xFF1D4ED8)))
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            MiuixIcons.Symbol.CoolingFan.toImageVector(weight = 620f),
            null,
            Modifier.size(54.dp).graphicsLayer {
                rotationZ = if (connected) angle else 0f
            },
            tint = Color.White,
        )
    }
}

@Composable
private fun CoolerMetric(label: String, value: String) {
    val c = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(vertical = 4.dp),
    ) {
        Text(label, fontSize = 12.sp, color = c.onSurfaceVariant)
        Text(value, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.onSurface)
    }
}

@Composable
private fun CoolerConnectionCard(
    state: CoolerState,
    onScan: () -> Unit,
    onDisconnect: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(24.dp), color = c.surfaceContainer) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.connected) {
                Text("已连接 ${state.mac}", fontSize = 14.sp, color = c.onSurface)
                Text(
                    "供电能力 ${state.status?.powerLabel ?: "—"} · 信号 ${state.rssi} dBm",
                    fontSize = 12.sp,
                    color = c.onSurfaceVariant,
                )
                Button(
                    onClick = onDisconnect,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("断开连接")
                }
            } else {
                state.error?.let {
                    Text(it, fontSize = 13.sp, color = c.error)
                }
                if (state.devices.isNotEmpty()) {
                    Text(
                        "选择要连接的散热器",
                        fontSize = 13.sp,
                        color = c.onSurfaceVariant,
                    )
                    state.devices.forEach { device ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    CoolerProtocol.friendlyName(device.name),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = c.onSurface,
                                )
                                Text(
                                    "${device.mac} · ${device.rssi} dBm",
                                    fontSize = 12.sp,
                                    color = c.onSurfaceVariant,
                                )
                            }
                            Button(
                                onClick = { CoolerRepository.connect(device.mac) },
                                enabled = !state.connecting,
                            ) {
                                Text(if (state.connecting) "连接中…" else "连接")
                            }
                        }
                    }
                }
                if (state.scanning) {
                    Text(
                        "正在扫描附近的飞智散热器…",
                        fontSize = 13.sp,
                        color = c.onSurfaceVariant,
                    )
                    Button(
                        onClick = { CoolerRepository.stopScan() },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("停止扫描")
                    }
                } else {
                    Text(
                        if (state.devices.isEmpty()) "靠近散热器并开机，然后开始扫描"
                        else "未找到目标？可以重新扫描",
                        fontSize = 13.sp,
                        color = c.onSurfaceVariant,
                    )
                    Button(
                        onClick = onScan,
                        enabled = !state.connecting,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("扫描附近散热器")
                    }
                }
            }
        }
    }
}

@Composable
private fun CoolerModeCard(state: CoolerState) {
    val c = MaterialTheme.colorScheme
    val status = state.status
    val connected = state.connected && status != null
    val freeze = status?.freezeOn == true
    val mode = status?.runMode
    val smartIndex = status?.let { CoolerProtocol.smartPresetIndex(it) }
    val fixedIndex = status?.let { CoolerProtocol.fixedPresetIndex(it) }
    var target by remember { mutableFloatStateOf(10f) }
    var wind by remember { mutableFloatStateOf(5000f) }
    LaunchedEffect(status?.targetTemp, status?.windLevel, mode) {
        status?.let {
            if (it.targetTemp in 1..20) target = it.targetTemp.toFloat()
            if (it.windLevel in 4000..5500) wind = it.windLevel.toFloat()
        }
    }
    Surface(shape = RoundedCornerShape(24.dp), color = c.surfaceContainer) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "散热模式",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = c.onSurface,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CoolerModeTab(
                    "智能变频",
                    selected = connected && !freeze && mode == 0,
                    enabled = connected,
                    modifier = Modifier.weight(1f),
                ) { CoolerRepository.applySmart(0) }
                CoolerModeTab(
                    "固定功率",
                    selected = connected && !freeze && mode == 1,
                    enabled = connected,
                    modifier = Modifier.weight(1f),
                ) { CoolerRepository.applyFixed(0) }
                CoolerModeTab(
                    "专家模式",
                    selected = connected && !freeze && mode == 3,
                    enabled = connected,
                    modifier = Modifier.weight(1f),
                ) { CoolerRepository.applyExpert(10, 5000) }
                CoolerModeTab(
                    "超频模式",
                    selected = connected && freeze,
                    enabled = connected && status?.powerTier == 2,
                    modifier = Modifier.weight(1f),
                ) { CoolerRepository.setFreeze(!freeze) }
            }
            when {
                freeze -> {
                    Text(
                        "超频体验进行中：制冷输出会拉满，设备断连后自动退出。",
                        fontSize = 12.sp,
                        color = c.onSurfaceVariant,
                    )
                    Button(
                        onClick = { CoolerRepository.setFreeze(false) },
                        enabled = connected,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("退出超频体验")
                    }
                }
                mode == 0 -> {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CoolerProtocol.smartPresets.forEachIndexed { index, preset ->
                            CoolerPresetButton(
                                name = preset.name,
                                selected = smartIndex == index,
                                enabled = connected,
                                modifier = Modifier.weight(1f),
                            ) { CoolerRepository.applySmart(index) }
                        }
                    }
                }
                mode == 1 -> {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CoolerProtocol.fixedPresets.forEachIndexed { index, preset ->
                            CoolerPresetButton(
                                name = preset.name,
                                selected = fixedIndex == index,
                                enabled = connected,
                                modifier = Modifier.weight(1f),
                            ) { CoolerRepository.applyFixed(index) }
                        }
                    }
                }
                mode == 3 -> {
                    Text("目标温度 ${target.toInt()}°C", fontSize = 13.sp, color = c.onSurface)
                    Slider(
                        value = target,
                        onValueChange = { target = it },
                        valueRange = 1f..20f,
                        steps = 18,
                    )
                    Text("风扇上限 ${wind.toInt()} RPM", fontSize = 13.sp, color = c.onSurface)
                    Slider(
                        value = wind,
                        onValueChange = { wind = it },
                        valueRange = 4000f..5500f,
                        steps = 14,
                    )
                    Button(
                        onClick = { CoolerRepository.applyExpert(target.toInt(), wind.toInt()) },
                        enabled = connected,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("应用专家模式")
                    }
                }
                else -> {
                    Text(
                        "连接散热器后选择散热模式",
                        fontSize = 13.sp,
                        color = c.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun CoolerModeTab(
    text: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Box(
        modifier =
            modifier
                .clip(RoundedCornerShape(12.dp))
                .background(
                    if (selected) {
                        c.primary.copy(alpha = if (enabled) 1f else .38f)
                    } else {
                        c.surfaceVariant.copy(alpha = if (enabled) 1f else .55f)
                    }
                )
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color =
                if (selected) c.onPrimary.copy(alpha = if (enabled) 1f else .6f)
                else c.onSurfaceVariant.copy(alpha = if (enabled) 1f else .6f),
            maxLines = 1,
        )
    }
}

@Composable
private fun CoolerPresetButton(
    name: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Box(
        modifier =
            modifier
                .clip(RoundedCornerShape(12.dp))
                .background(
                    if (selected) c.secondaryContainer else c.surfaceVariant
                )
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) c.onSecondaryContainer else c.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun CoolerLiveCard(state: CoolerState, onChange: (Boolean) -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(24.dp), color = c.surfaceContainer) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "实时活动",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.onSurface,
                )
                Text(
                    "连接后自动显示在通知栏/锁屏，并记住开关",
                    fontSize = 12.sp,
                    color = c.onSurfaceVariant,
                )
            }
            Switch(checked = state.live, onCheckedChange = onChange)
        }
    }
}

@Composable
private fun CoolerLedCard(state: CoolerState) {
    val c = MaterialTheme.colorScheme
    val status = state.status
    val connected = state.connected && status != null
    val runMode = status?.runMode ?: 0
    val effects = remember(runMode) { CoolerProtocol.ledEffects(runMode) }
    var brightness by remember { mutableFloatStateOf(100f) }
    val currentEffect = status?.ledType ?: 0
    Surface(shape = RoundedCornerShape(24.dp), color = c.surfaceContainer) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "灯光",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    if (status?.lightOn == true) "已开启" else "已关闭",
                    fontSize = 12.sp,
                    color = c.onSurfaceVariant,
                )
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = status?.lightOn == true,
                    onCheckedChange = { CoolerRepository.setLedPower(it) },
                    enabled = connected,
                )
            }
            if (!connected) {
                Text("连接散热器后调节灯光", fontSize = 13.sp, color = c.onSurfaceVariant)
            } else {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    effects.forEach { effect ->
                        CoolerPresetButton(
                            name = effect.name,
                            selected = currentEffect == effect.code,
                            enabled = true,
                        ) {
                            CoolerRepository.setLedEffect(effect.code, brightness.toInt())
                        }
                    }
                }
                Text("亮度 ${brightness.toInt()}%", fontSize = 12.sp, color = c.onSurfaceVariant)
                Slider(
                    value = brightness,
                    onValueChange = { brightness = it },
                    valueRange = 20f..100f,
                    steps = 7,
                    onValueChangeFinished = {
                        if (currentEffect != 0 && status?.lightOn == true) {
                            CoolerRepository.setLedEffect(currentEffect, brightness.toInt())
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun CoolerTimerCard(state: CoolerState) {
    val c = MaterialTheme.colorScheme
    val status = state.status
    val connected = state.connected && status != null
    val timedOn = status?.timedOn == true
    var minutes by remember { mutableIntStateOf(60) }
    var repeat by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(24.dp), color = c.surfaceContainer) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "定时关机",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (timedOn) {
                    Text(
                        "剩余 ${status?.countdown ?: 0} 分钟",
                        fontSize = 12.sp,
                        color = c.onSurfaceVariant,
                    )
                }
            }
            if (!connected) {
                Text("连接散热器后设置定时关机", fontSize = 13.sp, color = c.onSurfaceVariant)
            } else if (timedOn) {
                Text(
                    if (status?.timedRepeat == true) "重复模式" else "仅本次",
                    fontSize = 12.sp,
                    color = c.onSurfaceVariant,
                )
                Button(
                    onClick = {
                        CoolerRepository.setTimedShutdown(
                            repeat = status?.timedRepeat == true,
                            enable = false,
                            minutes = 0,
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("关闭定时关机")
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(15, 30, 60, 90, 120).forEach { m ->
                        CoolerPresetButton(
                            name = "${m}分",
                            selected = minutes == m,
                            enabled = true,
                        ) {
                            minutes = m
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CoolerModeTab(
                        "仅本次",
                        selected = !repeat,
                        enabled = true,
                        modifier = Modifier.weight(1f),
                    ) {
                        repeat = false
                    }
                    CoolerModeTab(
                        "重复",
                        selected = repeat,
                        enabled = true,
                        modifier = Modifier.weight(1f),
                    ) {
                        repeat = true
                    }
                }
                Button(
                    onClick = { CoolerRepository.setTimedShutdown(repeat, true, minutes) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("开启定时关机（${minutes} 分钟）")
                }
            }
        }
    }
}

@Composable
private fun CoolerTemperatureCard(state: CoolerState) {
    val c = MaterialTheme.colorScheme
    var windowMinutes by remember { mutableIntStateOf(15) }
    var visible by remember { mutableStateOf(listOf(true, true, true)) }
    val now = System.currentTimeMillis()
    val windowMs = windowMinutes * 60L * 1000L
    val windowData = CoolerHistory.window(state.temperatureHistory, now, windowMs)
    val chartSamples = CoolerHistory.decimateSegments(windowData, 160)
    val series =
        listOf(
            Triple("冷面", Color(0xFF38BDF8), chartSamples.map { it.timeMs to it.tempC }),
            Triple("CPU", Color(0xFFFB923C), chartSamples.mapNotNull { s -> s.cpuC?.let { s.timeMs to it } }),
            Triple("电池", Color(0xFF34D399), chartSamples.mapNotNull { s -> s.batteryC?.let { s.timeMs to it } }),
        )
    val shownValues =
        series
            .filterIndexed { index, _ -> visible[index] }
            .flatMap { it.third }
            .map { it.second }
    val bounds =
        if (shownValues.isEmpty()) null
        else CoolerHistory.niceBounds(shownValues.minOrNull() ?: 0f, shownValues.maxOrNull() ?: 40f)
    val hasCurve =
        series.withIndex().any { (index, item) -> visible[index] && item.third.size > 1 }
    val hasGap =
        (1 until chartSamples.size).any {
            chartSamples[it].timeMs - chartSamples[it - 1].timeMs > CoolerHistory.GAP_MS
        }
    Surface(shape = RoundedCornerShape(24.dp), color = c.surfaceContainer) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "温度曲线",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.onSurface,
                    )
                    Text(
                        "冷面 / CPU / 电池 · ${CoolerHistory.labelMinutes(windowMinutes)}",
                        fontSize = 12.sp,
                        color = c.onSurfaceVariant,
                    )
                }
                Text(
                    "每 10 秒",
                    fontSize = 11.sp,
                    color = c.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 600, 1440).forEach { minutes ->
                    CoolerPresetButton(
                        name = CoolerHistory.labelMinutes(minutes),
                        selected = windowMinutes == minutes,
                        enabled = true,
                    ) { windowMinutes = minutes }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                series.forEachIndexed { index, (label, color, points) ->
                    CoolerLegendItem(
                        label = label,
                        color = color,
                        value = points.lastOrNull()?.second,
                        visible = visible[index],
                        modifier = Modifier.weight(1f),
                    ) {
                        val next = visible.toMutableList()
                        next[index] = !next[index]
                        visible = next
                    }
                }
            }
            if (hasCurve && bounds != null) {
                val lo = bounds.first
                val hi = bounds.second
                val startMs = now - windowMs
                Canvas(Modifier.fillMaxWidth().height(180.dp)) {
                    val w = size.width
                    val h = size.height
                    val left = 34.dp.toPx()
                    val right = w - 2.dp.toPx()
                    val top = 6.dp.toPx()
                    val bottom = h - 20.dp.toPx()
                    val span = (hi - lo).coerceAtLeast(0.1f)
                    val labelColor = c.onSurfaceVariant
                    val labelPaint =
                        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            color = labelColor.toArgb()
                            textSize = 10.sp.toPx()
                        }
                    val gridColor = labelColor.copy(alpha = .10f)
                    val ticks = CoolerHistory.niceTicks(lo, hi)
                    ticks.forEach { value ->
                        val gy = bottom - (bottom - top) * ((value - lo) / span)
                        drawLine(gridColor, Offset(left, gy), Offset(right, gy), 1.dp.toPx())
                        val isInt = kotlin.math.abs(value - kotlin.math.round(value)) < 0.05f
                        val text =
                            String.format(
                                java.util.Locale.US,
                                if (isInt) "%.0f°" else "%.1f°",
                                value,
                            )
                        val tw = labelPaint.measureText(text)
                        drawContext.canvas.nativeCanvas.drawText(
                            text,
                            left - 6.dp.toPx() - tw,
                            gy + 3.5.dp.toPx(),
                            labelPaint,
                        )
                    }
                    val timePattern = if (windowMinutes >= 1440) "MM-dd HH:mm" else "HH:mm"
                    val timeFmt = java.text.SimpleDateFormat(timePattern, java.util.Locale.getDefault())
                    val xTicks = listOf(now - windowMs, now - windowMs / 2, now)
                    xTicks.forEachIndexed { index, tickMs ->
                        val text =
                            if (index == 2) "现在" else timeFmt.format(java.util.Date(tickMs))
                        val tw = labelPaint.measureText(text)
                        val tx =
                            when (index) {
                                0 -> left
                                1 -> (left + right) / 2f - tw / 2f
                                else -> right - tw
                            }
                        drawContext.canvas.nativeCanvas.drawText(
                            text,
                            tx,
                            h - 4.dp.toPx(),
                            labelPaint,
                        )
                    }
                    series.forEachIndexed { index, (_, color, points) ->
                        if (!visible[index] || points.size < 2) return@forEachIndexed
                        drawCoolerSeries(
                            points = points,
                            color = color,
                            startMs = startMs,
                            windowMs = windowMs,
                            left = left,
                            right = right,
                            top = top,
                            bottom = bottom,
                            lo = lo,
                            hi = hi,
                        )
                    }
                }
                if (hasGap) {
                    Text(
                        "曲线虚线段表示散热器断连期间，数据未记录",
                        fontSize = 10.sp,
                        color = c.onSurfaceVariant,
                        modifier = Modifier.padding(start = 34.dp),
                    )
                }
            } else {
                Box(
                    Modifier.fillMaxWidth().height(120.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (visible.any { it }) "连接散热器后开始记录，每 10 秒采样一次"
                        else "点击上方图例显示温度曲线",
                        fontSize = 12.sp,
                        color = c.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun CoolerLegendItem(
    label: String,
    color: Color,
    value: Float?,
    visible: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(c.surfaceVariant.copy(alpha = if (visible) .65f else .28f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(8.dp)
                .background(
                    if (visible) color else c.onSurfaceVariant.copy(alpha = .35f),
                    CircleShape,
                )
        )
        Spacer(Modifier.width(6.dp))
        Column {
            Text(label, fontSize = 11.sp, color = c.onSurfaceVariant)
            Text(
                value?.let { String.format(java.util.Locale.US, "%.1f°C", it) } ?: "—",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (visible) c.onSurface else c.onSurfaceVariant,
            )
        }
    }
}

private fun DrawScope.drawCoolerSeries(
    points: List<Pair<Long, Float>>,
    color: Color,
    startMs: Long,
    windowMs: Long,
    left: Float,
    right: Float,
    top: Float,
    bottom: Float,
    lo: Float,
    hi: Float,
) {
    val span = (hi - lo).coerceAtLeast(0.1f)
    fun x(ms: Long): Float =
        left + (right - left) * ((ms - startMs).toFloat() / windowMs.toFloat()).coerceIn(0f, 1f)
    fun y(v: Float): Float = bottom - (bottom - top) * ((v - lo) / span).coerceIn(0f, 1f)
    fun buildPath(from: Int, to: Int): Path {
        val path = Path()
        path.moveTo(x(points[from].first), y(points[from].second))
        for (i in from until to) {
            val p0 = points[if (i > from) i - 1 else i]
            val p1 = points[i]
            val p2 = points[i + 1]
            val p3 = points[if (i + 2 <= to) i + 2 else i + 1]
            val x0 = x(p0.first)
            val y0 = y(p0.second)
            val x1 = x(p1.first)
            val y1 = y(p1.second)
            val x2 = x(p2.first)
            val y2 = y(p2.second)
            val x3 = x(p3.first)
            val y3 = y(p3.second)
            val cp1x = x1 + (x2 - x0) / 6f
            val cp1y = (y1 + (y2 - y0) / 6f).coerceIn(top, bottom)
            val cp2x = x2 - (x3 - x1) / 6f
            val cp2y = (y2 - (y3 - y1) / 6f).coerceIn(top, bottom)
            path.cubicTo(cp1x, cp1y, cp2x, cp2y, x2, y2)
        }
        return path
    }
    val runs = mutableListOf<IntRange>()
    var runStart = 0
    for (i in 1 until points.size) {
        if (points[i].first - points[i - 1].first > CoolerHistory.GAP_MS) {
            runs.add(runStart until i)
            runStart = i
        }
    }
    runs.add(runStart..points.lastIndex)
    // Soft gradient area under each measured segment.
    runs.forEach { range ->
        if (range.last <= range.first) return@forEach
        val line = buildPath(range.first, range.last)
        val area = Path()
        area.addPath(line)
        area.lineTo(x(points[range.last].first), bottom)
        area.lineTo(x(points[range.first].first), bottom)
        area.close()
        drawPath(
            area,
            Brush.verticalGradient(
                listOf(color.copy(alpha = .16f), color.copy(alpha = .0f)),
                startY = top,
                endY = bottom,
            ),
        )
    }
    // Dashed bridges make disconnected stretches readable without faking samples.
    for (i in 0 until runs.size - 1) {
        val from = points[runs[i].last]
        val to = points[runs[i + 1].first]
        val x0 = x(from.first)
        val y0 = y(from.second)
        val x1 = x(to.first)
        val y1 = y(to.second)
        val midX = (x0 + x1) / 2f
        val bridge = Path()
        bridge.moveTo(x0, y0)
        bridge.cubicTo(midX, y0, midX, y1, x1, y1)
        drawPath(
            bridge,
            color.copy(alpha = .38f),
            style =
                Stroke(
                    width = 1.6.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                    pathEffect =
                        PathEffect.dashPathEffect(
                            floatArrayOf(4.dp.toPx(), 5.dp.toPx()),
                            0f,
                        ),
                ),
        )
    }
    runs.forEach { range ->
        if (range.last <= range.first) {
            val p = points[range.first]
            drawCircle(color, 2.4.dp.toPx(), Offset(x(p.first), y(p.second)))
            return@forEach
        }
        val path = buildPath(range.first, range.last)
        drawPath(
            path,
            color.copy(alpha = .16f),
            style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawPath(
            path,
            color,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
    val last = points.last()
    drawCircle(color.copy(alpha = .20f), 6.dp.toPx(), Offset(x(last.first), y(last.second)))
    drawCircle(color, 3.2.dp.toPx(), Offset(x(last.first), y(last.second)))
}

@Composable
private fun CoolerFusionCard() {
    val c = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(24.dp), color = c.surfaceContainer) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                "融合设备中心",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = c.onSurface,
            )
            Text(
                "本应用已内置 LSPosed 模块：在 LSPosed 中启用「定制温控T」并勾选作用域「小米互联通信服务」（com.milink.service），重启该服务后打开融合设备中心即可看到散热器卡片与控制弹窗，长按卡片可设为常用显示（显示在融合中心「常用的设备」区）。系统控制中心的设备小组件由其他系统组件管理，当前无法注入。首次使用请先在本应用授权蓝牙并连接一次。",
                fontSize = 12.sp,
                color = c.onSurfaceVariant,
            )
        }
    }
}
