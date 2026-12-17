package com.example.audio

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.os.Build
import android.os.StatFs
import java.io.File

data class AudioInputDeviceOption(
    val id: Int,
    val name: String,
    val typeLabelAr: String,
    val typeLabelEn: String,
    val isExternalUsb: Boolean,
    val supportsStereo: Boolean,
    val supportedSampleRates: List<Int>,
    val supportedBitDepths: List<Int>,
    val deviceInfo: AudioDeviceInfo?
)

data class AudioOutputStatus(
    val hasHeadphonesOrExternalOut: Boolean,
    val outputName: String
)

object AudioDeviceInspector {

    fun inspectInputDevices(context: Context): List<AudioInputDeviceOption> {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return listOf(fallbackDefaultDevice())
        val devices = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
        if (devices.isEmpty()) return listOf(fallbackDefaultDevice())

        val mapped = devices.mapNotNull { info ->
            val (labelAr, labelEn, isUsb) = when (info.type) {
                AudioDeviceInfo.TYPE_BUILTIN_MIC -> Triple("الميكروفون الداخلي", "Internal Mic", false)
                AudioDeviceInfo.TYPE_USB_DEVICE -> Triple("واجهة صوت USB", "USB Audio Interface", true)
                AudioDeviceInfo.TYPE_USB_HEADSET -> Triple("سماعة / ميكروفون USB", "USB Headset Mic", true)
                AudioDeviceInfo.TYPE_USB_ACCESSORY -> Triple("ملحق صوتي USB", "USB Audio Accessory", true)
                AudioDeviceInfo.TYPE_WIRED_HEADSET -> Triple("ميكروفون سلكي", "Wired Headset Mic", false)
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> Triple("بلوتوث SCO", "Bluetooth Mic", false)
                AudioDeviceInfo.TYPE_BLE_HEADSET -> Triple("بلوتوث LE", "BLE Audio Mic", false)
                AudioDeviceInfo.TYPE_LINE_ANALOG -> Triple("مدخل Line-In", "Analog Line In", true)
                else -> return@mapNotNull null
            }

            val rates = probeSupportedSampleRates(info)
            val depths = probeSupportedBitDepths(rates.firstOrNull() ?: 48000)
            val stereoSupported = info.channelCounts.any { it >= 2 } ||
                AudioRecord.getMinBufferSize(
                    rates.firstOrNull() ?: 48000,
                    AudioFormat.CHANNEL_IN_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT
                ) > 0

            val product = info.productName?.toString()?.takeIf { it.isNotBlank() }
            val displayName = if (product != null) "$labelEn ($product)" else labelEn

            AudioInputDeviceOption(
                id = info.id,
                name = displayName,
                typeLabelAr = labelAr,
                typeLabelEn = labelEn,
                isExternalUsb = isUsb,
                supportsStereo = stereoSupported,
                supportedSampleRates = rates,
                supportedBitDepths = depths,
                deviceInfo = info
            )
        }
        return if (mapped.isNotEmpty()) mapped else listOf(fallbackDefaultDevice())
    }

    fun inspectOutputMonitoringStatus(context: Context): AudioOutputStatus {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return AudioOutputStatus(false, "Speaker")
        val outs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val headset = outs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
        }
        return if (headset != null) {
            AudioOutputStatus(true, headset.productName?.toString() ?: "Headphones")
        } else {
            AudioOutputStatus(false, "Built-in Speaker")
        }
    }

    fun getAvailableStorageBytes(dir: File): Long {
        return try {
            val stat = StatFs(dir.absolutePath)
            stat.availableBytes
        } catch (_: Exception) {
            0L
        }
    }

    private fun probeSupportedSampleRates(info: AudioDeviceInfo): List<Int> {
        val candidateRates = listOf(48000, 44100)
        val deviceRates = info.sampleRates
        val supported = candidateRates.filter { rate ->
            (deviceRates.isEmpty() || deviceRates.contains(rate)) &&
                AudioRecord.getMinBufferSize(
                    rate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ) > 0
        }
        return if (supported.isNotEmpty()) supported else listOf(44100)
    }

    private fun probeSupportedBitDepths(sampleRate: Int): List<Int> {
        val depths = mutableListOf(16)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val buf24 = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_24BIT_PACKED
            )
            if (buf24 > 0) {
                depths.add(24)
            }
        }
        return depths
    }

    private fun fallbackDefaultDevice(): AudioInputDeviceOption = AudioInputDeviceOption(
        id = -1,
        name = "Default Studio Mic",
        typeLabelAr = "الميكروفون الافتراضي",
        typeLabelEn = "Default Mic",
        isExternalUsb = false,
        supportsStereo = false,
        supportedSampleRates = listOf(48000, 44100),
        supportedBitDepths = listOf(16),
        deviceInfo = null
    )
}
