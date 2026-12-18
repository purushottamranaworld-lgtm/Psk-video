package com.psk.videoplayer.core.hdr

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import androidx.media3.common.C
import androidx.media3.common.ColorInfo
import androidx.media3.common.util.UnstableApi
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class DisplayHdrCapabilities(
    val supportsHdr10: Boolean,
    val supportsHdr10Plus: Boolean,
    val supportsHlg: Boolean,
    val supportsDolbyVision: Boolean,
    val maxLuminanceNits: Float,
    val minLuminanceNits: Float
) {
    val supportsAnyHdr: Boolean
        get() = supportsHdr10 || supportsHdr10Plus || supportsHlg || supportsDolbyVision
}

enum class ContentHdrFormat {
    SDR,
    HDR10,
    HDR10_PLUS,
    HLG,
    DOLBY_VISION
}

data class HdrPlaybackAssessment(
    val contentFormat: ContentHdrFormat,
    val displayCapabilities: DisplayHdrCapabilities,
    val isNativeHdrOutputActive: Boolean,
    val toneMappingApplied: Boolean,
    val explanation: String
)

@androidx.annotation.OptIn(UnstableApi::class)
@Singleton
class HdrCapabilityInspector @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun inspectDisplay(display: Display? = null): DisplayHdrCapabilities {
        val targetDisplay = display ?: run {
            val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            dm?.getDisplay(Display.DEFAULT_DISPLAY)
        }
        val hdrCaps = targetDisplay?.hdrCapabilities
        val types = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            targetDisplay?.mode?.supportedHdrTypes?.toSet() ?: legacySupportedHdrTypes(hdrCaps)
        } else {
            legacySupportedHdrTypes(hdrCaps)
        }

        return DisplayHdrCapabilities(
            supportsHdr10 = Display.HdrCapabilities.HDR_TYPE_HDR10 in types,
            supportsHdr10Plus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS in types,
            supportsHlg = Display.HdrCapabilities.HDR_TYPE_HLG in types,
            supportsDolbyVision = Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION in types,
            maxLuminanceNits = hdrCaps?.desiredMaxLuminance ?: 0f,
            minLuminanceNits = hdrCaps?.desiredMinLuminance ?: 0f
        )
    }

    @Suppress("DEPRECATION")
    private fun legacySupportedHdrTypes(hdrCaps: Display.HdrCapabilities?): Set<Int> {
        return hdrCaps?.supportedHdrTypes?.toSet().orEmpty()
    }

    fun detectContentFormat(colorInfo: ColorInfo?, sampleMimeType: String?, codecs: String?): ContentHdrFormat {
        if (sampleMimeType?.contains("dolby-vision", ignoreCase = true) == true ||
            codecs?.startsWith("dvhe", ignoreCase = true) == true ||
            codecs?.startsWith("dvh1", ignoreCase = true) == true
        ) {
            return ContentHdrFormat.DOLBY_VISION
        }
        if (colorInfo == null) return ContentHdrFormat.SDR
        return when (colorInfo.colorTransfer) {
            C.COLOR_TRANSFER_ST2084 -> {
                if (colorInfo.hdrStaticInfo != null) ContentHdrFormat.HDR10 else ContentHdrFormat.HDR10
            }
            C.COLOR_TRANSFER_HLG -> ContentHdrFormat.HLG
            else -> ContentHdrFormat.SDR
        }
    }

    fun assessPlayback(
        colorInfo: ColorInfo?,
        sampleMimeType: String?,
        codecs: String?,
        forceSdrToneMap: Boolean,
        display: Display? = null
    ): HdrPlaybackAssessment {
        val contentFormat = detectContentFormat(colorInfo, sampleMimeType, codecs)
        val caps = inspectDisplay(display)

        if (contentFormat == ContentHdrFormat.SDR) {
            return HdrPlaybackAssessment(
                contentFormat = ContentHdrFormat.SDR,
                displayCapabilities = caps,
                isNativeHdrOutputActive = false,
                toneMappingApplied = false,
                explanation = "Standard Dynamic Range (SDR) video stream."
            )
        }

        val displaySupportsContent = when (contentFormat) {
            ContentHdrFormat.HDR10 -> caps.supportsHdr10
            ContentHdrFormat.HDR10_PLUS -> caps.supportsHdr10Plus || caps.supportsHdr10
            ContentHdrFormat.HLG -> caps.supportsHlg
            ContentHdrFormat.DOLBY_VISION -> caps.supportsDolbyVision
            ContentHdrFormat.SDR -> false
        }

        val nativeHdrActive = displaySupportsContent && !forceSdrToneMap
        val toneMapped = !nativeHdrActive

        val explanation = when {
            nativeHdrActive -> "Genuine ${contentFormat.name} pipeline active on compatible HDR display."
            forceSdrToneMap -> "SDR output selected; Android/Media3 tone-mapping path requested."
            else -> "Display does not advertise ${contentFormat.name} capability; tone-mapped SDR output active where supported by MediaCodec."
        }

        return HdrPlaybackAssessment(
            contentFormat = contentFormat,
            displayCapabilities = caps,
            isNativeHdrOutputActive = nativeHdrActive,
            toneMappingApplied = toneMapped,
            explanation = explanation
        )
    }
}
