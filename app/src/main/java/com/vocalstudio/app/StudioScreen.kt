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
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Tune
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
    var eqExpanded by remember { mutableStateOf(false) }
    var compExpanded by remember { mutableStateOf(false) }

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
                // Пресеты в стиле Maono и цепочка эффектов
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
                items(MAONO_PRESETS) { preset ->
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

            // 1. Noise Gate
            FxToggleRow(
                title = "Noise Gate",
                checked = fxSettings.gateOn,
                onCheckedChange = { onUpdateFx(fxSettings.copy(gateOn = it)) }
            )

            // 2. Настраиваемый Эквалайзер (EQ) со статусом выбранного пресета / "Свой"
            ExpandableFxHeader(
                title = if (isRu) "Эквалайзер" else "Equalizer",
                badgeText = fxSettings.getActiveEqPresetName(isRu),
                expanded = eqExpanded,
                onToggleExpand = { eqExpanded = !eqExpanded },
                checked = fxSettings.eqOn,
                onCheckedChange = { onUpdateFx(fxSettings.copy(eqOn = it)) }
            )
            if (eqExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(CardElevated)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(EQ_SUB_PRESETS) { sub ->
                            val isSubActive = fxSettings.getActiveEqPresetName(isRu) == (if (isRu) sub.nameRu else sub.nameEn)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isSubActive) AmberAccent else BgDark)
                                    .clickable {
                                        onUpdateFx(
                                            fxSettings.copy(
                                                eqOn = true,
                                                hpFreq = sub.hpFreq,
                                                bodyDb = sub.bodyDb,
                                                airDb = sub.airDb
                                            )
                                        )
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = if (isRu) sub.nameRu else sub.nameEn,
                                    color = if (isSubActive) BgDark else TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    ParamSlider(
                        label = if (isRu) "Срез низов (HPF): ${fxSettings.hpFreq.toInt()} Гц" else "High-Pass: ${fxSettings.hpFreq.toInt()} Hz",
                        value = fxSettings.hpFreq,
                        range = 40f..180f,
                        onValueChange = { onUpdateFx(fxSettings.copy(eqOn = true, hpFreq = it)) }
                    )
                    ParamSlider(
                        label = if (isRu) "Тело голоса (Low): ${String.format("%.1f", fxSettings.bodyDb)} дБ" else "Vocal Body: ${String.format("%.1f", fxSettings.bodyDb)} dB",
                        value = fxSettings.bodyDb,
                        range = -4f..6f,
                        onValueChange = { onUpdateFx(fxSettings.copy(eqOn = true, bodyDb = it)) }
                    )
                    ParamSlider(
                        label = if (isRu) "Воздух (Air): ${String.format("%.1f", fxSettings.airDb)} дБ" else "Air Shelf: ${String.format("%.1f", fxSettings.airDb)} dB",
                        value = fxSettings.airDb,
                        range = -3f..6f,
                        onValueChange = { onUpdateFx(fxSettings.copy(eqOn = true, airDb = it)) }
                    )
                }
            }

            // 3. De-Esser
            FxToggleRow(
                title = "De-Esser",
                checked = fxSettings.deEssOn,
                onCheckedChange = { onUpdateFx(fxSettings.copy(deEssOn = it)) }
            )

            // 4. Настраиваемый Компрессор со статусом выбранного пресета / "Свой"
            ExpandableFxHeader(
                title = if (isRu) "Компрессор" else "Compressor",
                badgeText = fxSettings.getActiveCompPresetName(isRu),
                expanded = compExpanded,
                onToggleExpand = { compExpanded = !compExpanded },
                checked = fxSettings.compOn,
                onCheckedChange = { onUpdateFx(fxSettings.copy(compOn = it)) }
            )
            if (compExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(CardElevated)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(COMP_SUB_PRESETS) { sub ->
                            val isSubActive = fxSettings.getActiveCompPresetName(isRu) == (if (isRu) sub.nameRu else sub.nameEn)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isSubActive) AmberAccent else BgDark)
                                    .clickable {
                                        onUpdateFx(
                                            fxSettings.copy(
                                                compOn = true,
                                                compThreshDb = sub.threshDb,
                                                compRatio = sub.ratio,
                                                compMakeupDb = sub.makeupDb
                                            )
                                        )
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = if (isRu) sub.nameRu else sub.nameEn,
                                    color = if (isSubActive) BgDark else TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    ParamSlider(
                        label = if (isRu) "Порог (Threshold): ${fxSettings.compThreshDb.toInt()} дБ" else "Threshold: ${fxSettings.compThreshDb.toInt()} dB",
                        value = fxSettings.compThreshDb,
                        range = -30f..-6f,
                        onValueChange = { onUpdateFx(fxSettings.copy(compOn = true, compThreshDb = it)) }
                    )
                    ParamSlider(
                        label = if (isRu) "Сжатие (Ratio): ${String.format("%.1f", fxSettings.compRatio)}:1" else "Ratio: ${String.format("%.1f", fxSettings.compRatio)}:1",
                        value = fxSettings.compRatio,
                        range = 1.5f..8.0f,
                        onValueChange = { onUpdateFx(fxSettings.copy(compOn = true, compRatio = it)) }
                    )
                    ParamSlider(
                                                label = if (isRu) "Усиление (Makeup): +${String.format("%.1f", fxSettings.compMakeupDb)} дБ" else "Makeup Gain: +${String.format("%.1f", fxSettings.compMakeupDb)} dB",
                        value = fxSettings.compMakeupDb,
                        range = 0f..8f,
                        onValueChange = { onUpdateFx(fxSettings.copy(compOn = true, compMakeupDb = it)) }
                    )
                }
            }

            // 5. Остальные вокальные модули
            FxToggleRow("Warm Saturation", fxSettings.satOn) { onUpdateFx(fxSettings.copy(satOn = it)) }
            FxToggleRow(if (isRu) "Vocal Doubler (Объём)" else "Vocal Doubler", fxSettings.doublerOn) { onUpdateFx(fxSettings.copy(doublerOn = it)) }
            FxToggleRow("Delay", fxSettings.delayOn) { onUpdateFx(fxSettings.copy(delayOn = it)) }
            FxToggleRow("Reverb", fxSettings.reverbOn) { onUpdateFx(fxSettings.copy(reverbOn = it)) }
        }
    }
}

@Composable
private fun ExpandableFxHeader(
    title: String,
    badgeText: String,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable { onToggleExpand() }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = title, color = TextPrimary, fontSize = 13.sp)
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(AmberDim)
                    .border(1.dp, AmberAccent.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = badgeText,
                    color = AmberAccent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }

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
private fun ParamSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Text(text = label, color = TextSecondary, fontSize = 11.sp)
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = AmberAccent,
                activeTrackColor = AmberAccent,
                inactiveTrackColor = BgDark
            )
        )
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

