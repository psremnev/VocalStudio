package com.vocalstudio.app

import android.content.ContentValues
import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class SavedAppState(
    val isRu: Boolean,
    val inputGain: Float,
    val isMonitoring: Boolean,
    val activePresetId: String?,
    val fx: FxSettings
)

class AudioStorageManager(private val context: Context) {

    private val prefs by lazy {
        context.getSharedPreferences("vocal_studio_prefs", Context.MODE_PRIVATE)
    }

    private val takesDir: File by lazy {
        File(context.filesDir, "takes").apply { if (!exists()) mkdirs() }
    }

    fun saveAppState(state: SavedAppState) {
        prefs.edit().apply {
            putBoolean("isRu", state.isRu)
            putFloat("inputGain", state.inputGain)
            putBoolean("isMonitoring", state.isMonitoring)
            putString("activePresetId", state.activePresetId ?: "")

            putBoolean("gateOn", state.fx.gateOn)
            putFloat("gateThreshDb", state.fx.gateThreshDb)
            putBoolean("eqOn", state.fx.eqOn)
            putFloat("hpFreq", state.fx.hpFreq)
            putFloat("bodyDb", state.fx.bodyDb)
            putFloat("airDb", state.fx.airDb)
            putBoolean("deEssOn", state.fx.deEssOn)
            putFloat("deEssAmount", state.fx.deEssAmount)
            putBoolean("compOn", state.fx.compOn)
            putFloat("compThreshDb", state.fx.compThreshDb)
            putFloat("compRatio", state.fx.compRatio)
            putFloat("compMakeupDb", state.fx.compMakeupDb)
            putBoolean("satOn", state.fx.satOn)
            putFloat("satDrive", state.fx.satDrive)
            putBoolean("doublerOn", state.fx.doublerOn)
            putFloat("doublerMix", state.fx.doublerMix)
            putBoolean("delayOn", state.fx.delayOn)
            putFloat("delayMix", state.fx.delayMix)
            putFloat("delayMs", state.fx.delayMs)
            putBoolean("reverbOn", state.fx.reverbOn)
            putFloat("reverbMix", state.fx.reverbMix)
            apply()
        }
    }

    fun loadAppState(): SavedAppState {
        val presetStr = prefs.getString("activePresetId", "original")
        val presetId = if (presetStr.isNullOrEmpty()) null else presetStr
        val fx = FxSettings(
            gateOn = prefs.getBoolean("gateOn", false),
            gateThreshDb = prefs.getFloat("gateThreshDb", -45f),
            eqOn = prefs.getBoolean("eqOn", false),
            hpFreq = prefs.getFloat("hpFreq", 85f),
            bodyDb = prefs.getFloat("bodyDb", 0f),
            airDb = prefs.getFloat("airDb", 0f),
            deEssOn = prefs.getBoolean("deEssOn", false),
            deEssAmount = prefs.getFloat("deEssAmount", 0.4f),
            compOn = prefs.getBoolean("compOn", false),
            compThreshDb = prefs.getFloat("compThreshDb", -18f),
            compRatio = prefs.getFloat("compRatio", 3.5f),
            compMakeupDb = prefs.getFloat("compMakeupDb", 3.0f),
            satOn = prefs.getBoolean("satOn", false),
            satDrive = prefs.getFloat("satDrive", 0.25f),
            doublerOn = prefs.getBoolean("doublerOn", false),
            doublerMix = prefs.getFloat("doublerMix", 0.25f),
            delayOn = prefs.getBoolean("delayOn", false),
            delayMix = prefs.getFloat("delayMix", 0.18f),
            delayMs = prefs.getFloat("delayMs", 260f),
            reverbOn = prefs.getBoolean("reverbOn", false),
            reverbMix = prefs.getFloat("reverbMix", 0.15f)
        )
        return SavedAppState(
            isRu = prefs.getBoolean("isRu", true),
            inputGain = prefs.getFloat("inputGain", 1.2f),
            isMonitoring = prefs.getBoolean("isMonitoring", false),
            activePresetId = presetId,
            fx = fx
        )
    }

    fun getAvailableInputDevices(): List<AudioInputDevice> {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val devices = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
        val result = mutableListOf(
            AudioInputDevice(0, "Встроенный микрофон", "Built-in Mic", isExternal = false)
        )
        for (dev in devices) {
            when (dev.type) {
                AudioDeviceInfo.TYPE_USB_DEVICE,
                AudioDeviceInfo.TYPE_USB_HEADSET -> {
                    val label = dev.productName?.toString()?.takeIf { it.isNotBlank() } ?: "USB Mic"
                    result.add(AudioInputDevice(dev.id, "USB: $label", "USB: $label", isExternal = true))
                }
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_BLE_HEADSET -> {
                    result.add(AudioInputDevice(dev.id, "Bluetooth-гарнитура", "Bluetooth Headset", isExternal = true))
                }
                AudioDeviceInfo.TYPE_WIRED_HEADSET -> {
                    result.add(AudioInputDevice(dev.id, "Проводная гарнитура", "Wired Headset", isExternal = true))
                }
            }
        }
        return result.distinctBy { it.nameEn }
    }

    fun registerDeviceListener(onDevicesChanged: (List<AudioInputDevice>, AudioInputDevice?) -> Unit): AudioDeviceCallback {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                val list = getAvailableInputDevices()
                val newlyAdded = addedDevices?.firstOrNull()?.let { info ->
                    list.find { it.id == info.id }
                } ?: list.lastOrNull { it.isExternal }
                onDevicesChanged(list, newlyAdded)
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                val list = getAvailableInputDevices()
                onDevicesChanged(list, list.first())
            }
        }
        audioManager.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        return callback
    }

    fun unregisterDeviceListener(callback: AudioDeviceCallback) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager.unregisterAudioDeviceCallback(callback)
    }

    fun createTempTakeFile(): File {
        val dateStr = SimpleDateFormat("dd-MM_HH-mm", Locale.getDefault()).format(Date())
        var file = File(takesDir, "Take_$dateStr.wav")
        var counter = 2
        while (file.exists()) {
            file = File(takesDir, "Take_${dateStr}_$counter.wav")
            counter++
        }
        return file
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

    fun deleteTake(fileName: String): Boolean {
        val file = File(takesDir, fileName)
        return file.exists() && file.delete()
    }

    /**
     * Обрезает WAV по краям и сохраняет как новый дубль
     */
    fun trimAndSaveNewWav(
        sourceFileName: String,
        newDisplayName: String,
        startRatio: Float,
        endRatio: Float,
        fadeInMs: Int = 30,
        fadeOutMs: Int = 80
    ): String? {
        val srcFile = File(takesDir, sourceFileName)
        if (!srcFile.exists()) return null

        val samples = readPcm16Samples(srcFile)
        if (samples.isEmpty()) return null

        val sIdx = (samples.size * startRatio.coerceIn(0f, 0.95f)).toInt()
        val eIdx = (samples.size * endRatio.coerceIn(startRatio + 0.02f, 1f)).toInt()
        val trimmed = samples.copyOfRange(sIdx, eIdx)

        val fadeInSamples = min(trimmed.size / 2, (48000 * fadeInMs) / 1000)
        for (i in 0 until fadeInSamples) {
            val gain = i.toFloat() / max(1, fadeInSamples)
            trimmed[i] = (trimmed[i] * gain).toInt().toShort()
        }

        val fadeOutSamples = min(trimmed.size / 2, (48000 * fadeOutMs) / 1000)
        for (i in 0 until fadeOutSamples) {
            val idx = trimmed.size - 1 - i
            val gain = i.toFloat() / max(1, fadeOutSamples)
            trimmed[idx] = (trimmed[idx] * gain).toInt().toShort()
        }

        val cleanName = newDisplayName.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .ifEmpty { srcFile.nameWithoutExtension }

        var targetFile = File(takesDir, "$cleanName.wav")
        var counter = 2
        while (targetFile.exists()) {
            targetFile = File(takesDir, "${cleanName}_$counter.wav")
            counter++
        }

        writePcm16Wav(targetFile, trimmed, 48000)
        return targetFile.name
    }

    /**
     * Экспортирует дубль в папку Music/VocalStudio в формате WAV
     */
    fun exportToDeviceMusic(fileName: String, customName: String): Boolean {
        val srcFile = File(takesDir, fileName)
        if (!srcFile.exists()) return false

        val cleanBase = customName.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .ifEmpty { srcFile.nameWithoutExtension }

        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, "$cleanBase.wav")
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
        val shortCount = (bytes.size - 44) / 2
        val shorts = ShortArray(shortCount)
        ByteBuffer.wrap(bytes, 44, shortCount * 2)
            .order(ByteOrder.LITTLE_ENDIAN)
            .asShortBuffer()
            .get(shorts)
        return shorts
    }

    private fun writePcm16Wav(file: File, samples: ShortArray, sampleRate: Int) {
        val dataSize = samples.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + dataSize)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1)
            putShort(1)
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
