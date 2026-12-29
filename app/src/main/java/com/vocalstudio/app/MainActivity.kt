package com.vocalstudio.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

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
    val initialSaved = remember { storage.loadAppState() }

    var isRu by remember { mutableStateOf(initialSaved.isRu) }
    var activeTab by remember { mutableIntStateOf(0) }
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

    var inputDevices by remember { mutableStateOf(storage.getAvailableInputDevices()) }
    var selectedDevice by remember {
        mutableStateOf(inputDevices.lastOrNull { it.isExternal } ?: inputDevices.first())
    }
    var isEngineActive by remember { mutableStateOf(false) }
    var isRecording by remember { mutableStateOf(false) }
    var recordingSec by remember { mutableFloatStateOf(0f) }

    var isMonitoring by remember { mutableStateOf(initialSaved.isMonitoring) }
    var inputGain by remember { mutableFloatStateOf(initialSaved.inputGain) }
    var peakDb by remember { mutableFloatStateOf(-60f) }
    var isCalibrating by remember { mutableStateOf(false) }

    var activePresetId by remember { mutableStateOf(initialSaved.activePresetId) }
    var fxSettings by remember { mutableStateOf(initialSaved.fx) }

    var takes by remember { mutableStateOf(storage.loadAllTakes()) }
    var selectedTake by remember { mutableStateOf(takes.firstOrNull()) }

    // Автосохранение всех настроек при каждом изменении
    LaunchedEffect(isRu, inputGain, isMonitoring, activePresetId, fxSettings) {
        storage.saveAppState(
            SavedAppState(
                isRu = isRu,
                inputGain = inputGain,
                isMonitoring = isMonitoring,
                activePresetId = activePresetId,
                fx = fxSettings
            )
        )
    }

    // Автоматическое обновление списка при подключении/отключении USB-микрофона
    DisposableEffect(Unit) {
        val callback = storage.registerDeviceListener { updatedList, newlySelected ->
            inputDevices = updatedList
            if (newlySelected != null && !isRecording) {
                selectedDevice = newlySelected
            }
        }
        onDispose {
            storage.unregisterDeviceListener(callback)
        }
    }

    LaunchedEffect(hasMicPermission, selectedDevice) {
        if (hasMicPermission) {
            delay(300) // Даём USB-драйверу Android завершить инициализацию
            val started = withContext(Dispatchers.IO) {
                NativeAudioBridge.startEngine(selectedDevice.id)
            }
            isEngineActive = started
            if (started) {
                NativeAudioBridge.setInputGain(inputGain)
                NativeAudioBridge.setMonitoring(isMonitoring)
                NativeAudioBridge.setFxEnabled(activePresetId != null)
                fxSettings.applyToNative()
            }
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(isEngineActive, isRecording) {
        while (isEngineActive) {
            val lin = NativeAudioBridge.getPeakLevel()
            peakDb = if (lin > 1e-5f) (20f * log10(lin)).coerceIn(-60f, 0f) else -60f
            if (isRecording) recordingSec += 0.05f
            delay(50)
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = BgDark) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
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

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(CardDark)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                        .clickable { isRu = !isRu }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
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
                                1.dp,
                                if (selected) AmberAccent else BorderSubtle,
                                RoundedCornerShape(10.dp)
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
                            if (activePresetId == null || activePresetId == "original") {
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
fun TakesListScreen(
    isRu: Boolean,
    takes: List<TakeItem>,
    storage: AudioStorageManager,
    onOpenInEditor: (TakeItem) -> Unit,
    onTakesChanged: () -> Unit
) {
    var takeToDelete by remember { mutableStateOf<TakeItem?>(null) }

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

                    IconButton(onClick = { takeToDelete = take }) {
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

    takeToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { takeToDelete = null },
            containerColor = CardDark,
            title = {
                Text(
                    text = if (isRu) "Удалить запись?" else "Delete take?",
                    color = TextPrimary
                )
            },
            text = {
                Text(
                    text = if (isRu) "Удалить «${target.displayName}» без возможности восстановления?"
                    else "Permanently delete \"${target.displayName}\"?",
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    storage.deleteTake(target.fileName)
                    takeToDelete = null
                    onTakesChanged()
                }) {
                    Text(if (isRu) "Удалить" else "Delete", color = RecordRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { takeToDelete = null }) {
                    Text(if (isRu) "Отмена" else "Cancel", color = TextSecondary)
                }
            }
        )
    }
}
