package com.vocalstudio.app

import android.content.ContentValues
import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import java.io.File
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
            AudioInputDevice(0, "Встроенный микрофон", "Built-in Mic", isExternal = false)
        )
        for (dev in devices) {
            when (dev.type) {
                AudioDeviceInfo.TYPE_USB_DEVICE,
                AudioDeviceInfo.TYPE_USB_HEADSET -> {
                    val label = dev.productName?.toString()?.takeIf { it.isNotBlank() } ?: "USB Mic"
                    result.add(
                        AudioInputDevice(
                            id = dev.id,
                            nameRu = "USB: $label",
                            nameEn = "USB: $label",
                            isExternal = true
                        )
                    )
                }
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_BLE_HEADSET -> {
                    result.add(
                        AudioInputDevice(
                            id = dev.id,
                            nameRu = "Bluetooth-гарнитура",
                            nameEn = "Bluetooth Headset",
                            isExternal = true
                        )
                    )
                }
                AudioDeviceInfo.TYPE_WIRED_HEADSET -> {
                    result.add(
                        AudioInputDevice(
                            id = dev.id,
                            nameRu = "Проводная гарнитура",
                            nameEn = "Wired Headset",
                            isExternal = true
                        )
                    )
                }
            }
        }
        return result.distinctBy { it.nameEn }
    }

    /**
     * Подписка на подключение/отключение USB и гарнитур в реальном времени
     */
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

    fun deleteTake(fileName: String): Boolean {
        val file = File(takesDir, fileName)
        return file.exists() && file.delete()
    }
        /**
     * Обрезает WAV по краям и сохраняет как новый дубль (исходник не трогаем)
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
        if (targetFile.exists()) {
            targetFile = File(takesDir, "${cleanName}_${System.currentTimeMillis() % 10000}.wav")
        }

        writePcm16Wav(targetFile, trimmed, 48000)
        return targetFile.name
    }

    /**
     * Экспортирует дубль в папку Music/VocalStudio в формате WAV или M4A (AAC)
     */
    fun exportToDeviceMusic(fileName: String, customName: String, format: String): Boolean {
        val srcFile = File(takesDir, fileName)
        if (!srcFile.exists()) return false

        val cleanBase = customName.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .ifEmpty { srcFile.nameWithoutExtension }

        val isM4a = format.equals("M4A", ignoreCase = true)
        val ext = if (isM4a) "m4a" else "wav"
        val mime = if (isM4a) "audio/mp4" else "audio/wav"

        val fileToExport = if (isM4a) {
            val tempM4a = File(context.cacheDir, "$cleanBase.m4a")
            if (!encodeWavToM4a(srcFile, tempM4a)) return false
            tempM4a
        } else {
            srcFile
        }

        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, "$cleanBase.$ext")
            put(MediaStore.Audio.Media.MIME_TYPE, mime)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/VocalStudio")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return false

        return try {
            resolver.openOutputStream(uri)?.use { out ->
                fileToExport.inputStream().use { input -> input.copyTo(out) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            if (isM4a) fileToExport.delete()
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun encodeWavToM4a(wavFile: File, outM4a: File): Boolean {
        return try {
            val pcmBytes = wavFile.readBytes().let {
                if (it.size > 44) it.copyOfRange(44, it.size) else return false
            }
            if (outM4a.exists()) outM4a.delete()

            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, 48000, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 256000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }

            val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            val muxer = MediaMuxer(outM4a.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            var muxerStarted = false
            val bufferInfo = MediaCodec.BufferInfo()

            var offset = 0
            var inputDone = false
            var outputDone = false
            val bytesPerSample = 2

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        inBuf.clear()
                        val remaining = pcmBytes.size - offset
                        if (remaining > 0) {
                            val chunk = min(inBuf.capacity(), remaining)
                            inBuf.put(pcmBytes, offset, chunk)
                            val ptsUs = (offset.toLong() / bytesPerSample) * 1_000_000L / 48000L
                            codec.queueInputBuffer(inIdx, 0, chunk, ptsUs, 0)
                            offset += chunk
                        } else {
                            codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        trackIndex = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)!!
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bufferInfo.size > 0 && muxerStarted) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(trackIndex, outBuf, bufferInfo)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            codec.stop()
            codec.release()
            if (muxerStarted) {
                muxer.stop()
                muxer.release()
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
