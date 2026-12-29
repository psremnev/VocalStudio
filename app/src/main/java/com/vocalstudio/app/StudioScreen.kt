package com.vocalstudio.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
        // Выбор микрофона и уровень сигнала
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

        // Панель записи и мониторинга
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

        // Пресеты и эффекты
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

            FxToggleRow("Noise Gate", fxSettings.gateOn) { onUpdateFx(fxSettings.copy(gateOn = it)) }
            FxToggleRow(if (isRu) "EQ (Срез низов + Воздух)" else "EQ (High-Pass + Air)", fxSettings.eqOn) { onUpdateFx(fxSettings.copy(eqOn = it)) }
            FxToggleRow("De-Esser", fxSettings.deEssOn) { onUpdateFx(fxSettings.copy(deEssOn = it)) }
            FxToggleRow(if (isRu) "Компрессор (${fxSettings.compRatio}:1)" else "Compressor (${fxSettings.compRatio}:1)", fxSettings.compOn) { onUpdateFx(fxSettings.copy(compOn = it)) }
            FxToggleRow("Warm Saturation", fxSettings.satOn) { onUpdateFx(fxSettings.copy(satOn = it)) }
            FxToggleRow("Delay", fxSettings.delayOn) { onUpdateFx(fxSettings.copy(delayOn = it)) }
            FxToggleRow("Reverb", fxSettings.reverbOn) { onUpdateFx(fxSettings.copy(reverbOn = it)) }
        }
    }
}

@Composable
private fun FxToggleRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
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
