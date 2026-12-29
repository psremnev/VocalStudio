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
