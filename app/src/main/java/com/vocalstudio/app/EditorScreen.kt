package com.vocalstudio.app

import android.media.MediaPlayer
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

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
    val fadeInMs = 30
    val fadeOutMs = 80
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
        // Переименование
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

        // Интерактивная звуковая волна (Waveform)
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

                // Обрезка по краям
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
                Text("Fade In: ${fadeInMs} ms", color = TextSecondary, fontSize = 12.sp)
                Text("Fade Out: ${fadeOutMs} ms", color = TextSecondary, fontSize = 12.sp)
            }
        }

        // Сохранение, выгрузка на телефон и удаление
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
                            take.fileName, editName, trimRange.start, trimRange.endInclusive,
                            fadeInMs, fadeOutMs, overwrite = false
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
                    Text(if (isRu) "Сохранить новый" else "Save New", color = AmberAccent, fontSize = 12.sp)
                }

                Button(
                    onClick = {
                        val savedName = storage.trimAndSaveWav(
                            take.fileName, editName, trimRange.start, trimRange.endInclusive,
                            fadeInMs, fadeOutMs, overwrite = true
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

            OutlinedButton(
                onClick = { showDeleteConfirm = true },
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, RecordRed),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = RecordRed),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, tint = RecordRed)
                Spacer(Modifier.width(6.dp))
                Text(if (isRu) "Удалить дубль" else "Delete Take")
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = CardDark,
            title = { Text(if (isRu) "Удалить запись?" else "Delete take?", color = TextPrimary) },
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
