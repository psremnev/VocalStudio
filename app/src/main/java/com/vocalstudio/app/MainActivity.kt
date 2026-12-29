package com.vocalstudio.app

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.log10
import kotlin.math.max

// Палитра Warm Analog
val BgDark = Color(0xFF121110)
val CardDark = Color(0xFF1C1A18)
val CardElevated = Color(0xFF25221F)
val BorderSubtle = Color(0xFF332F2B)
val AmberAccent = Color(0xFFE59A3C)
val AmberDim = Color(0xFF3A2A16)
val EmeraldMonitor = Color(0xFF2EB872)
val RecordRed = Color(0xFFE04848)
val TextPrimary = Color(0xFFF4EFEA)
val TextSecondary = Color(0xFFA69E95)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            VocalStudioApp()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        NativeAudioBridge.stopEngine()
    }
}

@Composable
fun VocalStudioApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val storage = remember { AudioStorageManager(context) }

    var isRu by remember { mutableStateOf(true) }
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Studio, 1 = Editor, 2 = Takes
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
    }

    // Аудиосостояние
    var inputDevices by remember { mutableStateOf(storage.getAvailableInputDevices()) }
    var selectedDevice by remember { mutableStateOf(inputDevices.first()) }
    var isEngineActive by remember { mutableStateOf(false) }
    var isRecording by remember { mutableStateOf(false) }
    var recordingSec by remember { mutableFloatStateOf(0f) }
    var currentRecFile by remember { mutableStateOf<File?>(null) }

    var isMonitoring by remember { mutableStateOf(false) }
    var inputGain by remember { mutableFloatStateOf(1.2f) }
    var peakDb by remember { mutableFloatStateOf(-60f) }
    var isCalibrating by remember { mutableStateOf(false) }

    // Эффекты и пресеты
    var activePresetId by remember { mutableStateOf<String?>("pop") }
    var fxSettings by remember { mutableStateOf(DEFAULT_PRESETS.first().settings) }

    // Библиотека дублей и редактор
    var takes by remember { mutableStateOf(storage.loadAllTakes()) }
    var selectedTake by remember { mutableStateOf(takes.firstOrNull()) }

    // Запуск C++ движка при наличии прав
    LaunchedEffect(hasMicPermission, selectedDevice) {
        if (hasMicPermission) {
            isEngineActive = NativeAudioBridge.startEngine(selectedDevice.id)
            NativeAudioBridge.setInputGain(inputGain)
            NativeAudioBridge.setFxEnabled(activePresetId != null)
            fxSettings.applyToNative()
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // Опрос пикового индикатора и таймера записи
    LaunchedEffect(isEngineActive, isRecording) {
        while (isEngineActive) {
            val lin = NativeAudioBridge.getPeakLevel()
            val db = if (lin > 1e-5f) (20f * log10(lin)).coerceIn(-60f, 0f) else -60f
            peakDb = db
            if (isRecording) {
                recordingSec += 0.05f
            }
            delay(50)
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = BgDark
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            // Шапка приложения + переключатель языка RU/EN
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (isEngineActive) EmeraldMonitor else RecordRed)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "VOCAL STUDIO",
                        color = TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp
                    )
                }

                // Компактный переключатель языка
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(CardDark)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                        .clickable { isRu = !isRu }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isRu) "RU" else "EN",
                        color = AmberAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Навигация (3 вкладки без белых подложек и лишних рамок)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val tabs = if (isRu) listOf("Студия", "Редактор", "Дубли") else listOf("Studio", "Editor", "Takes")
                tabs.forEachIndexed { index, title ->
                    val selected = activeTab == index
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) AmberAccent else CardDark)
                            .border(
                                width = 1.dp,
                                color = if (selected) AmberAccent else BorderSubtle,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { activeTab = index }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title,
                            color = if (selected) BgDark else TextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Контент вкладок
                        Box(modifier = Modifier.weight(1f)) {
                when (activeTab) {
                    0 -> StudioScreen(
                        isRu = isRu,
                        inputDevices = inputDevices,
                        selectedDevice = selectedDevice,
                        onSelectDevice = {
                            selectedDevice = it
                            inputDevices = storage.getAvailableInputDevices()
                        },
                        peakDb = peakDb,
                        inputGain = inputGain,
                        onGainChange = {
                            inputGain = it
                            NativeAudioBridge.setInputGain(it)
                        },
                        isCalibrating = isCalibrating,
                        onStartGainCheck = {
                            scope.launch {
                                isCalibrating = true
                                var maxMeasured = -60f
                                repeat(60) {
                                    delay(50)
                                    maxMeasured = max(maxMeasured, peakDb)
                                }
                                if (maxMeasured > -50f) {
                                    val diffDb = -6f - maxMeasured
                                    val factor = 10.0.pow((diffDb / 20f).toDouble()).toFloat()
                                    inputGain = (inputGain * factor).coerceIn(0.4f, 3.5f)
                                    NativeAudioBridge.setInputGain(inputGain)
                                }
                                isCalibrating = false
                            }
                        },
                        isMonitoring = isMonitoring,
                        onToggleMonitoring = {
                            isMonitoring = !isMonitoring
                            NativeAudioBridge.setMonitoring(isMonitoring)
                        },
                        isRecording = isRecording,
                        recordingSec = recordingSec,
                        onToggleRecord = {
                            if (!isRecording) {
                                val file = storage.createTempTakeFile()
                                currentRecFile = file
                                recordingSec = 0f
                                NativeAudioBridge.startRecording(file.absolutePath)
                                isRecording = true
                            } else {
                                NativeAudioBridge.stopRecording()
                                isRecording = false
                                takes = storage.loadAllTakes()
                                selectedTake = takes.firstOrNull()
                                activeTab = 1
                            }
                        },
                        activePresetId = activePresetId,
                        onTogglePreset = { preset ->
                            if (activePresetId == preset.id) {
                                activePresetId = null
                                NativeAudioBridge.setFxEnabled(false)
                            } else {
                                activePresetId = preset.id
                                fxSettings = preset.settings
                                NativeAudioBridge.setFxEnabled(true)
                                fxSettings.applyToNative()
                            }
                        },
                        fxSettings = fxSettings,
                        onUpdateFx = { updated ->
                            fxSettings = updated
                            if (activePresetId == null) {
                                activePresetId = "custom"
                                NativeAudioBridge.setFxEnabled(true)
                            }
                            updated.applyToNative()
                        }
                    )

                    1 -> EditorScreen(
                        isRu = isRu,
                        take = selectedTake,
                        storage = storage,
                        onTakesUpdated = { updatedList, newSelected ->
                            takes = updatedList
                            selectedTake = newSelected
                        },
                        onDeleted = {
                            takes = storage.loadAllTakes()
                            selectedTake = takes.firstOrNull()
                            activeTab = 2
                        }
                    )

                    2 -> TakesListScreen(
                        isRu = isRu,
                        takes = takes,
                        storage = storage,
                        onOpenInEditor = { take ->
                            selectedTake = take
                            activeTab = 1
                        },
                        onTakesChanged = {
                            takes = storage.loadAllTakes()
                            if (selectedTake != null && takes.none { it.fileName == selectedTake?.fileName }) {
                                selectedTake = takes.firstOrNull()
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun StudioScreen(
    isRu: Boolean,
    inputDevices: List<AudioInputDevice>,
    selectedDevice: AudioInputDevice,
    onSelectDevice: (AudioInputDevice) -> Unit,
    peakDb: Float,
    inputGain: Float,
    onGainChange: (Float) -> Unit,
    isCalibrating: Boolean,
    onStartGainCheck: () -> Unit,
    isMonitoring: Boolean,
    onToggleMonitoring: () -> Unit,
    isRecording: Boolean,
    recordingSec: Float,
    onToggleRecord: () -> Unit,
    activePresetId: String?,
    onTogglePreset: (VocalPreset) -> Unit,
    fxSettings: FxSettings,
    onUpdateFx: (FxSettings) -> Unit
) {
    var micMenuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Карточка выбора микрофона и индикатора уровня
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(CardDark)
                .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            Text(
                text = if (isRu) "АУДИОВХОД" else "AUDIO INPUT",
                color = TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))

            Box {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(CardElevated)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                        .clickable { micMenuExpanded = true }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isRu) selectedDevice.nameRu else selectedDevice.nameEn,
                        color = TextPrimary,
                        fontSize = 14.sp
                    )
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = TextSecondary
                    )
                }

                DropdownMenu(
                    expanded = micMenuExpanded,
                    onDismissRequest = { micMenuExpanded = false },
                    modifier = Modifier.background(CardElevated)
                ) {
                    inputDevices.forEach { dev ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isRu) dev.nameRu else dev.nameEn,
                                    color = if (dev.id == selectedDevice.id) AmberAccent else TextPrimary
                                )
                            },
                            onClick = {
                                onSelectDevice(dev)
                                micMenuExpanded = false
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Индикатор уровня (Peak Meter)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isRu) "Уровень сигнала" else "Input Level",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
                Text(
                    text = "${peakDb.toInt()} dB",
                    color = if (peakDb > -3f) RecordRed else AmberAccent,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(6.dp))

                        val normLevel = ((peakDb + 60f) / 60f).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(BgDark)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(normLevel)
                        .fillMaxHeight()
                        .background(
                            when {
                                peakDb > -3f -> RecordRed
                                peakDb > -12f -> AmberAccent
                                else -> EmeraldMonitor
                            }
                        )
                )
            }

            Spacer(Modifier.height(12.dp))

            // Регулятор Gain + кнопка авто-калибровки Gain Check
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isRu) "Чувствительность: ${(inputGain * 100).toInt()}%" else "Mic Gain: ${(inputGain * 100).toInt()}%",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    Slider(
                        value = inputGain,
                        onValueChange = onGainChange,
                        valueRange = 0.3f..3.5f,
                        colors = SliderDefaults.colors(
                            thumbColor = AmberAccent,
                            activeTrackColor = AmberAccent,
                            inactiveTrackColor = BgDark
                        )
                    )
                }
                Spacer(Modifier.width(10.dp))
                OutlinedButton(
                    onClick = onStartGainCheck,
                    enabled = !isCalibrating,
                    border = BorderStroke(1.dp, if (isCalibrating) EmeraldMonitor else AmberAccent),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = CardElevated,
                        contentColor = if (isCalibrating) EmeraldMonitor else AmberAccent
                    ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = when {
                            isCalibrating && isRu -> "Пойте 3с..."
                            isCalibrating -> "Sing 3s..."
                            else -> "Gain Check"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Блок управления записью и мониторингом
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(CardDark)
                .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (isMonitoring) EmeraldMonitor.copy(alpha = 0.2f) else CardElevated)
                        .border(1.dp, if (isMonitoring) EmeraldMonitor else BorderSubtle, CircleShape)
                        .clickable { onToggleMonitoring() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Headphones,
                        contentDescription = null,
                        tint = if (isMonitoring) EmeraldMonitor else TextSecondary
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (isRu) "Монитор" else "Monitor",
                    color = if (isMonitoring) EmeraldMonitor else TextSecondary,
                    fontSize = 11.sp
                )
            }

            val mins = (recordingSec.toInt()) / 60
            val secs = (recordingSec.toInt()) % 60
            val tenths = ((recordingSec * 10).toInt()) % 10
            Text(
                text = String.format("%02d:%02d.%d", mins, secs, tenths),
                color = if (isRecording) RecordRed else TextPrimary,
                fontSize = 28.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )

            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(if (isRecording) RecordRed.copy(alpha = 0.2f) else CardElevated)
                    .border(2.dp, RecordRed, CircleShape)
                    .clickable { onToggleRecord() },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(if (isRecording) 24.dp else 44.dp)
                        .clip(if (isRecording) RoundedCornerShape(4.dp) else CircleShape)
                        .background(RecordRed)
                )
            }
        }

        // Пресеты в одно касание
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(CardDark)
                .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            Text(
                text = if (isRu) "ПРЕСЕТЫ ОБРАБОТКИ (НАЖМИТЕ ПОВТОРНО ДЛЯ ЧИСТОГО ЗВУКА)"
                else "VOCAL PRESETS (TAP AGAIN FOR CLEAN BYPASS)",
                color = TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DEFAULT_PRESETS) { preset ->
                    val selected = activePresetId == preset.id
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) AmberAccent else CardElevated)
                            .border(
                                1.dp,
                                if (selected) AmberAccent else BorderSubtle,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { onTogglePreset(preset) }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = if (isRu) preset.nameRu else preset.nameEn,
                            color = if (selected) BgDark else TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            FxToggleRow(
                title = "Noise Gate",
                checked = fxSettings.gateOn,
                onCheckedChange = { onUpdateFx(fxSettings.copy(gateOn = it)) }
            )
            FxToggleRow(
                title = if (isRu) "EQ (Срез низов + Воздух)" else "EQ (High-Pass + Air)",
                checked = fxSettings.eqOn,
                onCheckedChange = { onUpdateFx(fxSettings.copy(eqOn = it)) }
            )
            FxToggleRow(
                title = "De-Esser",
                checked = fxSettings.deEssOn,
                onCheckedChange = { onUpdateFx(fxSettings.copy(deEssOn = it)) }
            )
            FxToggleRow(
                title = if (isRu) "Компрессор (${fxSettings.compRatio}:1)" else "Compressor (${fxSettings.compRatio}:1)",
                checked = fxSettings.compOn,
                onCheckedChange = { onUpdateFx(fxSettings.copy(compOn = it)) }
            )
            FxToggleRow(
                title = "Warm Saturation",
                checked = fxSettings.satOn,
                onCheckedChange = { onUpdateFx(fxSettings.copy(satOn = it)) }
            )
            FxToggleRow(
                title = "Delay",
                checked = fxSettings.delayOn,
                onCheckedChange = { onUpdateFx(fxSettings.copy(delayOn = it)) }
            )
            FxToggleRow(
                title = "Reverb",
                checked = fxSettings.reverbOn,
                onCheckedChange = { onUpdateFx(fxSettings.copy(reverbOn = it)) }
            )
        }
    }
}

@Composable
fun FxToggleRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = title, color = TextPrimary, fontSize = 13.sp)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = BgDark,
                checkedTrackColor = AmberAccent,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = BgDark
            )
        )
    }
}

@Composable
fun EditorScreen(
    isRu: Boolean,
    take: TakeItem?,
    storage: AudioStorageManager,
    onTakesUpdated: (List<TakeItem>, TakeItem?) -> Unit,
    onDeleted: () -> Unit
) {
    val context = LocalContext.current
    if (take == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = if (isRu) "Нет выбранного дубля. Запишите голос в Студии." else "No take selected. Record in Studio first.",
                color = TextSecondary
            )
        }
        return
    }

    var editName by remember(take.fileName) { mutableStateOf(take.displayName) }
    var trimRange by remember(take.fileName) { mutableStateOf(0f..1f) }
    var fadeInMs by remember { mutableIntStateOf(30) }
    var fadeOutMs by remember { mutableIntStateOf(80) }
    var playProgress by remember(take.fileName) { mutableFloatStateOf(0f) }
    var isPlaying by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val mediaPlayer = remember(take.fileName) { MediaPlayer() }

    DisposableEffect(take.fileName) {
        onDispose {
            try {
                if (mediaPlayer.isPlaying) mediaPlayer.stop()
                mediaPlayer.release()
            } catch (_: Exception) {}
        }
    }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            if (mediaPlayer.isPlaying && mediaPlayer.duration > 0) {
                playProgress = mediaPlayer.currentPosition.toFloat() / mediaPlayer.duration
            } else {
                isPlaying = false
            }
            delay(40)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Поле переименования
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(CardDark)
                .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            Text(
                text = if (isRu) "НАЗВАНИЕ ДУБЛЯ" else "TAKE NAME",
                color = TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            BasicTextField(
                value = editName,
                onValueChange = { editName = it },
                textStyle = TextStyle(
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                cursorBrush = SolidColor(AmberAccent),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(CardElevated)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            )
        }

        // Интерактивная звуковая волна (Waveform) с перемоткой касанием
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(CardDark)
                .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isRu) "Нажмите на волну для перемотки" else "Tap waveform to seek",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
                Text(
                    text = String.format("%.1f s", take.durationSec),
                    color = AmberAccent,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            Spacer(Modifier.height(10.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(BgDark)
                    .pointerInput(take.fileName) {
                        detectTapGestures { offset ->
                            val ratio = (offset.x / size.width).coerceIn(0f, 1f)
                            playProgress = ratio
                            if (mediaPlayer.duration > 0) {
                                mediaPlayer.seekTo((ratio * mediaPlayer.duration).toInt())
                            }
                        }
                    }
                    .pointerInput(take.fileName) {
                        detectHorizontalDragGestures { change, _ ->
                            val ratio = (change.position.x / size.width).coerceIn(0f, 1f)
                            playProgress = ratio
                            if (mediaPlayer.duration > 0) {
                                mediaPlayer.seekTo((ratio * mediaPlayer.duration).toInt())
                            }
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 10.dp)
            ) {
                val bars = take.waveform
                if (bars.isNotEmpty()) {
                    val barStep = size.width / bars.size
                    val barWidth = (barStep * 0.65f).coerceAtLeast(2f)
                    bars.forEachIndexed { idx, amp ->
                        val ratio = idx.toFloat() / bars.size
                        val inTrim = ratio in trimRange
                        val barColor = when {
                            !inTrim -> BorderSubtle
                            ratio <= playProgress -> AmberAccent
                            else -> TextSecondary
                        }
                        val h = (amp * size.height).coerceAtLeast(6f)
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(idx * barStep, (size.height - h) / 2f),
                            size = Size(barWidth, h),
                            cornerRadius = CornerRadius(3f, 3f)
                        )
                    }
                    val cursorX = playProgress * size.width
                    drawLine(
                        color = EmeraldMonitor,
                        start = Offset(cursorX, 0f),
                        end = Offset(cursorX, size.height),
                        strokeWidth = 3f
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Button(
                onClick = {
                    if (isPlaying) {
                        mediaPlayer.pause()
                        isPlaying = false
                    } else {
                        try {
                            mediaPlayer.reset()
                            mediaPlayer.setDataSource(storage.getTakeFile(take.fileName).absolutePath)
                            mediaPlayer.prepare()
                            mediaPlayer.seekTo((playProgress * mediaPlayer.duration).toInt())
                            mediaPlayer.start()
                            isPlaying = true
                        } catch (_: Exception) {}
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = AmberAccent),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = BgDark
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isPlaying) (if (isRu) "Пауза" else "Pause") else (if (isRu) "Прослушать" else "Play"),
                    color = BgDark,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Обрезка по краям (Trim + Fade)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(CardDark)
                .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            Text(
                text = if (isRu) "ОБРЕЗКА ПО КРАЯМ (TRIM)" else "EDGE TRIM",
                color = TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            RangeSlider(
                value = trimRange,
                onValueChange = { trimRange = it },
                colors = SliderDefaults.colors(
                    thumbColor = AmberAccent,
                    activeTrackColor = AmberAccent,
                    inactiveTrackColor = BgDark
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Fade In: ${fadeInMs} ms",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
                Text(
                    text = "Fade Out: ${fadeOutMs} ms",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            }
        }

                // Действия сохранения, экспорта на устройство и удаления
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(CardDark)
                .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val savedName = storage.trimAndSaveWav(
                            sourceFileName = take.fileName,
                            newDisplayName = editName,
                            startRatio = trimRange.start,
                            endRatio = trimRange.endInclusive,
                            fadeInMs = fadeInMs,
                            fadeOutMs = fadeOutMs,
                            overwrite = false
                        )
                        val updated = storage.loadAllTakes()
                        onTakesUpdated(updated, updated.find { it.fileName == savedName } ?: updated.firstOrNull())
                        Toast.makeText(
                            context,
                            if (isRu) "Сохранено как новый дубль" else "Saved as new take",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = CardElevated),
                    border = BorderStroke(1.dp, AmberAccent),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = if (isRu) "Сохранить новый" else "Save New",
                        color = AmberAccent,
                        fontSize = 12.sp
                    )
                }

                Button(
                    onClick = {
                        val savedName = storage.trimAndSaveWav(
                            sourceFileName = take.fileName,
                            newDisplayName = editName,
                            startRatio = trimRange.start,
                            endRatio = trimRange.endInclusive,
                            fadeInMs = fadeInMs,
                            fadeOutMs = fadeOutMs,
                            overwrite = true
                        )
                        val updated = storage.loadAllTakes()
                        onTakesUpdated(updated, updated.find { it.fileName == savedName } ?: updated.firstOrNull())
                        Toast.makeText(
                            context,
                            if (isRu) "Дубль обновлён" else "Take overwritten",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = AmberAccent),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = if (isRu) "Перезаписать" else "Overwrite",
                        color = BgDark,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Выгрузка на смартфон (Music/VocalStudio)
            Button(
                onClick = {
                    val ok = storage.exportToDeviceMusic(take.fileName, editName)
                    Toast.makeText(
                        context,
                        if (ok) {
                            if (isRu) "Выгружено в Music/VocalStudio" else "Exported to Music/VocalStudio"
                        } else {
                            if (isRu) "Ошибка экспорта" else "Export failed"
                        },
                        Toast.LENGTH_SHORT
                    ).show()
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldMonitor.copy(alpha = 0.2f)),
                border = BorderStroke(1.dp, EmeraldMonitor),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Download, contentDescription = null, tint = EmeraldMonitor)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isRu) "Выгрузить WAV на телефон" else "Export WAV to Device",
                    color = EmeraldMonitor,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Удаление дубля
            OutlinedButton(
                onClick = { showDeleteConfirm = true },
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, RecordRed),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = RecordRed),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, tint = RecordRed)
                Spacer(Modifier.width(6.dp))
                Text(text = if (isRu) "Удалить дубль" else "Delete Take")
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = CardDark,
            title = {
                Text(
                    text = if (isRu) "Удалить запись?" else "Delete take?",
                    color = TextPrimary
                )
            },
            text = {
                Text(
                    text = if (isRu) "Файл будет удалён без возможности восстановления." else "This file will be permanently deleted.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    storage.deleteTake(take.fileName)
                    showDeleteConfirm = false
                    onDeleted()
                }) {
                    Text(if (isRu) "Удалить" else "Delete", color = RecordRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(if (isRu) "Отмена" else "Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
fun TakesListScreen(
    isRu: Boolean,
    takes: List<TakeItem>,
    storage: AudioStorageManager,
    onOpenInEditor: (TakeItem) -> Unit,
    onTakesChanged: () -> Unit
) {
    if (takes.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = if (isRu) "Список дублей пуст" else "No takes recorded yet",
                color = TextSecondary
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(takes, key = { it.fileName }) { take ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CardDark)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = take.displayName,
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = String.format("%.1f sec • 48 kHz WAV", take.durationSec),
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onOpenInEditor(take) },
                        colors = ButtonDefaults.buttonColors(containerColor = AmberDim),
                        border = BorderStroke(1.dp, AmberAccent),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (isRu) "Открыть" else "Open",
                            color = AmberAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    IconButton(onClick = {
                        storage.deleteTake(take.fileName)
                        onTakesChanged()
                    }) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                            tint = RecordRed
                        )
                    }
                }
            }
        }
    }
}
