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
    ): List<MediaCodecInfo> {
        return when (mode) {
            DecoderMode.AUTO -> codecInfos
            DecoderMode.HARDWARE -> {
                val hw = codecInfos.filter { isHardwareCodec(it) }
                hw.ifEmpty { codecInfos }
            }
            DecoderMode.SOFTWARE -> {
                val sw = codecInfos.filter { !isHardwareCodec(it) }
                sw.ifEmpty { codecInfos }
            }
        }
    }

    fun isHardwareCodec(info: MediaCodecInfo): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info.isHardwareAccelerated
        } else {
            !info.name.startsWith("OMX.google.", ignoreCase = true) &&
                !info.name.startsWith("c2.android.", ignoreCase = true)
        }
    }
}
