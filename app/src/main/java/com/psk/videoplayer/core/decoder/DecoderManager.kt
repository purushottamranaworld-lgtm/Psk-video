package com.psk.videoplayer.core.decoder

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build
import com.psk.videoplayer.core.datastore.DecoderMode
import javax.inject.Inject
import javax.inject.Singleton

data class CodecDecoderInfo(
    val name: String,
    val mimeTypes: List<String>,
    val isHardwareAccelerated: Boolean,
    val isSoftwareOnly: Boolean,
    val isVendor: Boolean
)

data class DecoderSelectionResult<T>(
    val selectedCodecs: List<T>,
    val requestedMode: DecoderMode,
    val effectiveMode: DecoderMode,
    val fallbackUsed: Boolean,
    val explanation: String?
)

/**
 * Pure decoder selection planner that never silently masks a missing decoder category.
 */
object DecoderSelector {
    fun <T> select(
        codecInfos: List<T>,
        requestedMode: DecoderMode,
        isHardware: (T) -> Boolean
    ): DecoderSelectionResult<T> {
        if (codecInfos.isEmpty()) {
            return DecoderSelectionResult(
                selectedCodecs = emptyList(),
                requestedMode = requestedMode,
                effectiveMode = DecoderMode.AUTO,
                fallbackUsed = requestedMode != DecoderMode.AUTO,
                explanation = "No matching video decoders reported by device."
            )
        }
        return when (requestedMode) {
            DecoderMode.AUTO -> DecoderSelectionResult(
                selectedCodecs = codecInfos,
                requestedMode = DecoderMode.AUTO,
                effectiveMode = DecoderMode.AUTO,
                fallbackUsed = false,
                explanation = null
            )
            DecoderMode.HARDWARE -> {
                val hw = codecInfos.filter(isHardware)
                if (hw.isNotEmpty()) {
                    DecoderSelectionResult(
                        selectedCodecs = hw,
                        requestedMode = DecoderMode.HARDWARE,
                        effectiveMode = DecoderMode.HARDWARE,
                        fallbackUsed = false,
                        explanation = null
                    )
                } else {
                    DecoderSelectionResult(
                        selectedCodecs = codecInfos,
                        requestedMode = DecoderMode.HARDWARE,
                        effectiveMode = DecoderMode.SOFTWARE,
                        fallbackUsed = true,
                        explanation = "No hardware decoder available for this format; falling back to software decoding."
                    )
                }
            }
            DecoderMode.SOFTWARE -> {
                val sw = codecInfos.filter { !isHardware(it) }
                if (sw.isNotEmpty()) {
                    DecoderSelectionResult(
                        selectedCodecs = sw,
                        requestedMode = DecoderMode.SOFTWARE,
                        effectiveMode = DecoderMode.SOFTWARE,
                        fallbackUsed = false,
                        explanation = null
                    )
                } else {
                    DecoderSelectionResult(
                        selectedCodecs = codecInfos,
                        requestedMode = DecoderMode.SOFTWARE,
                        effectiveMode = DecoderMode.HARDWARE,
                        fallbackUsed = true,
                        explanation = "No software decoder available for this format; falling back to hardware decoding."
                    )
                }
            }
        }
    }
}

@Singleton
class DecoderManager @Inject constructor() {

    fun listVideoDecoders(): List<CodecDecoderInfo> {
        val list = MediaCodecList(MediaCodecList.ALL_CODECS)
        return list.codecInfos
            .filter { !it.isEncoder && it.supportedTypes.any { t -> t.startsWith("video/") } }
            .map { info ->
                val isHw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    info.isHardwareAccelerated
                } else {
                    !info.name.startsWith("OMX.google.", ignoreCase = true) &&
                        !info.name.startsWith("c2.android.", ignoreCase = true)
                }
                val isSw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    info.isSoftwareOnly
                } else {
                    info.name.startsWith("OMX.google.", ignoreCase = true) ||
                        info.name.startsWith("c2.android.", ignoreCase = true)
                }
                val isVendor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info.isVendor else false
                CodecDecoderInfo(
                    name = info.name,
                    mimeTypes = info.supportedTypes.filter { it.startsWith("video/") },
                    isHardwareAccelerated = isHw,
                    isSoftwareOnly = isSw,
                    isVendor = isVendor
                )
            }
            .sortedWith(compareByDescending<CodecDecoderInfo> { it.isHardwareAccelerated }.thenBy { it.name })
    }

    fun selectDecoderInfosForMime(
        codecInfos: List<MediaCodecInfo>,
        mode: DecoderMode
    ): DecoderSelectionResult<MediaCodecInfo> =
        DecoderSelector.select(codecInfos, mode) { isHardwareCodec(it) }

    fun isHardwareCodec(info: MediaCodecInfo): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info.isHardwareAccelerated
        } else {
            !info.name.startsWith("OMX.google.", ignoreCase = true) &&
                !info.name.startsWith("c2.android.", ignoreCase = true)
        }
    }
}
