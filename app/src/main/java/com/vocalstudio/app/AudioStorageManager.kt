package com.vocalstudio.app

import android.content.ContentValues
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class AudioStorageManager(private val context: Context) {

    private val takesDir: File by lazy {
        File(context.filesDir, "takes").apply { if (!exists()) mkdirs() }
    }

    fun getAvailableInputDevices(): List<AudioInputDevice> {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val devices = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
        val result = mutableListOf(
            AudioInputDevice(0, "Встроенный микрофон", "Built-in Mic")
        )
        for (dev in devices) {
            when (dev.type) {
                AudioDeviceInfo.TYPE_USB_DEVICE,
                AudioDeviceInfo.TYPE_USB_HEADSET -> {
                    result.add(
                        AudioInputDevice(
                            dev.id,
                            "USB-аудиоинтерфейс (${dev.productName})",
                            "USB Audio (${dev.productName})"
                        )
                    )
                }
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_BLE_HEADSET -> {
                    result.add(
                        AudioInputDevice(
                            dev.id,
                            "Bluetooth-гарнитура",
                            "Bluetooth Headset"
                        )
                    )
                }
                AudioDeviceInfo.TYPE_WIRED_HEADSET -> {
                    result.add(
                        AudioInputDevice(
                            dev.id,
                            "Проводная гарнитура",
                            "Wired Headset"
                        )
                    )
                }
            }
        }
        return result.distinctBy { it.nameEn }
    }

    fun createTempTakeFile(): File {
        val stamp = System.currentTimeMillis()
        return File(takesDir, "Take_$stamp.wav")
    }

    fun loadAllTakes(): List<TakeItem> {
        val files = takesDir.listFiles { f -> f.extension.equals("wav", true) }
            ?.sortedByDescending { it.lastModified() }
            ?: return emptyList()

        return files.map { file ->
            val samples = readPcm16Samples(file)
            val duration = samples.size / 48000f
            val wave = buildWaveform(samples, 64)
            TakeItem(
                fileName = file.name,
                displayName = file.nameWithoutExtension,
                durationSec = duration,
                waveform = wave
            )
        }
    }

    fun renameTake(oldFileName: String, newDisplayName: String): String? {
        val cleanName = newDisplayName.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
        if (cleanName.isEmpty()) return null
        val oldFile = File(takesDir, oldFileName)
        val newFile = File(takesDir, "$cleanName.wav")
        if (!oldFile.exists()) return null
        if (oldFile.absolutePath == newFile.absolutePath) return oldFile.name
        return if (oldFile.renameTo(newFile)) newFile.name else null
    }

    fun deleteTake(fileName: String): Boolean {
        val file = File(takesDir, fileName)
        return file.exists() && file.delete()
    }

    /**
     * Обрезает WAV по краям (startRatio..endRatio), добавляет Fade In / Fade Out
     * и сохраняет либо поверх оригинала (overwrite = true), либо как новый дубль.
     */
    fun trimAndSaveWav(
        sourceFileName: String,
        newDisplayName: String,
        startRatio: Float,
        endRatio: Float,
        fadeInMs: Int,
        fadeOutMs: Int,
        overwrite: Boolean
    ): String? {
        val srcFile = File(takesDir, sourceFileName)
        if (!srcFile.exists()) return null

        val samples = readPcm16Samples(srcFile)
        if (samples.isEmpty()) return null

        val sIdx = (samples.size * startRatio.coerceIn(0f, 0.95f)).toInt()
        val eIdx = (samples.size * endRatio.coerceIn(startRatio + 0.02f, 1f)).toInt()
        val trimmed = samples.copyOfRange(sIdx, eIdx)

        // Плавное нарастание (Fade In)
        val fadeInSamples = min(trimmed.size / 2, (48000 * fadeInMs) / 1000)
        for (i in 0 until fadeInSamples) {
            val gain = i.toFloat() / max(1, fadeInSamples)
            trimmed[i] = (trimmed[i] * gain).toInt().toShort()
        }

        // Плавное затухание (Fade Out)
        val fadeOutSamples = min(trimmed.size / 2, (48000 * fadeOutMs) / 1000)
        for (i in 0 until fadeOutSamples) {
            val idx = trimmed.size - 1 - i
            val gain = i.toFloat() / max(1, fadeOutSamples)
            trimmed[idx] = (trimmed[idx] * gain).toInt().toShort()
        }

        val cleanName = newDisplayName.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .ifEmpty { srcFile.nameWithoutExtension }

        val targetFile = if (overwrite) {
            val renamed = File(takesDir, "$cleanName.wav")
            if (srcFile.absolutePath != renamed.absolutePath) srcFile.delete()
            renamed
        } else {
            File(takesDir, "${cleanName}_edit_${System.currentTimeMillis() % 10000}.wav")
        }

        writePcm16Wav(targetFile, trimmed, 48000)
        return targetFile.name
    }

    /**
     * Экспортирует дубль в общую папку Music/VocalStudio на смартфоне
     */
    fun exportToDeviceMusic(fileName: String, customName: String): Boolean {
        val srcFile = File(takesDir, fileName)
        if (!srcFile.exists()) return false

        val exportName = "${customName.ifEmpty { srcFile.nameWithoutExtension }}.wav"
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, exportName)
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/VocalStudio")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return false

        return try {
            resolver.openOutputStream(uri)?.use { out ->
                srcFile.inputStream().use { input -> input.copyTo(out) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    fun getTakeFile(fileName: String): File = File(takesDir, fileName)

    private fun readPcm16Samples(file: File): ShortArray {
        val bytes = file.readBytes()
        if (bytes.size <= 44) return ShortArray(0)
        val dataSize = bytes.size - 44
        val shortCount = dataSize / 2
        val shorts = ShortArray(shortCount)
        ByteBuffer.wrap(bytes, 44, shortCount * 2)
            .order(ByteOrder.LITTLE_ENDIAN)
            .asShortBuffer()
            .get(shorts)
        return shorts
    }

    private fun writePcm16Wav(file: File, samples: ShortArray, sampleRate: Int) {
        val dataSize = samples.size * 2
        val chunkSize = 36 + dataSize
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(chunkSize)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1) // PCM
            putShort(1) // Mono
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2)
            putShort(16)
            put("data".toByteArray())
            putInt(dataSize)
        }
        file.outputStream().use { out ->
            out.write(header.array())
            val pcmBytes = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
            for (s in samples) pcmBytes.putShort(s)
            out.write(pcmBytes.array())
        }
    }

    private fun buildWaveform(samples: ShortArray, bars: Int): List<Float> {
        if (samples.isEmpty()) return List(bars) { 0.1f }
        val step = max(1, samples.size / bars)
        return List(bars) { idx ->
            val start = idx * step
            val end = min(samples.size, start + step)
            var peak = 0
            for (i in start until end) {
                val v = abs(samples[i].toInt())
                if (v > peak) peak = v
            }
            (peak / 32767f).coerceIn(0.08f, 1.0f)
        }
    }
}
