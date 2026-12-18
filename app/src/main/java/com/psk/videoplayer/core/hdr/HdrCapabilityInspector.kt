package com.psk.videoplayer.core.hdr

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import androidx.media3.common.C
import androidx.media3.common.ColorInfo
import androidx.media3.common.util.UnstableApi
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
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

enum class ToneMappingStatus {
    ACTIVE,
    REQUESTED_NOT_CONFIRMED,
    UNSUPPORTED,
    NOT_REQUIRED,
    UNKNOWN
}

data class HdrPlaybackAssessment(
    val contentFormat: ContentHdrFormat,
    val displayCapabilities: DisplayHdrCapabilities,
    val isNativeHdrOutputActive: Boolean,
    val toneMappingRequested: Boolean = false,
    val toneMappingStatus: ToneMappingStatus = ToneMappingStatus.UNKNOWN,
    val toneMappingApplied: Boolean = false,
    val explanation: String
)

/**
 * Pure HDR detection and honest playback reporting planner.
 * Never claims tone mapping is ACTIVE merely because native HDR output is unavailable,
 * and only reports HDR10+ when explicit dynamic metadata/codec signals identify it.
 */
object HdrAssessmentPlanner {
    const val TRANSFER_ST2084 = 6
    const val TRANSFER_HLG = 7

    fun detectContentFormat(
        colorTransfer: Int?,
        sampleMimeType: String?,
        codecs: String?,
        hasHdr10PlusDynamicMetadata: Boolean = false
    ): ContentHdrFormat {
        val mime = sampleMimeType.orEmpty().lowercase(Locale.ROOT)
        val codecStr = codecs.orEmpty().lowercase(Locale.ROOT)

        if (mime.contains("dolby-vision") ||
            codecStr.startsWith("dvhe") ||
            codecStr.startsWith("dvh1") ||
            codecStr.startsWith("dvav") ||
            codecStr.startsWith("dav1")
        ) {
            return ContentHdrFormat.DOLBY_VISION
        }

        if (colorTransfer == null) return ContentHdrFormat.SDR

        val explicitHdr10PlusSignal = hasHdr10PlusDynamicMetadata ||
            mime.contains("hdr10+") ||
            mime.contains("hdr10plus") ||
            codecStr.contains("smpte2094") ||
            codecStr.contains("st2094") ||
            codecStr.contains("2094-40")

        return when (colorTransfer) {
            TRANSFER_ST2084 -> if (explicitHdr10PlusSignal) ContentHdrFormat.HDR10_PLUS else ContentHdrFormat.HDR10
            TRANSFER_HLG -> ContentHdrFormat.HLG
            else -> ContentHdrFormat.SDR
        }
    }

    fun assess(
        contentFormat: ContentHdrFormat,
        caps: DisplayHdrCapabilities,
        forceSdrToneMap: Boolean,
        toneMappingConfirmedByDecoder: Boolean? = null,
        dolbyVisionOutputSupported: Boolean? = null
    ): HdrPlaybackAssessment {
        if (contentFormat == ContentHdrFormat.SDR) {
            return HdrPlaybackAssessment(
                contentFormat = ContentHdrFormat.SDR,
                displayCapabilities = caps,
                isNativeHdrOutputActive = false,
                toneMappingRequested = false,
                toneMappingStatus = ToneMappingStatus.NOT_REQUIRED,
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

        val dvPathBlocked = contentFormat == ContentHdrFormat.DOLBY_VISION && dolbyVisionOutputSupported == false
        val nativeHdrEligible = displaySupportsContent && !forceSdrToneMap && !dvPathBlocked

        if (nativeHdrEligible) {
            val detail = if (contentFormat == ContentHdrFormat.HDR10_PLUS && !caps.supportsHdr10Plus) {
                "HDR10+ source on HDR10-capable display (static HDR10 base layer eligible; dynamic metadata support unconfirmed)."
            } else if (contentFormat == ContentHdrFormat.DOLBY_VISION && dolbyVisionOutputSupported == null) {
                "Display advertises Dolby Vision; native output eligible (active decoder path not yet confirmed)."
            } else {
                "Display advertises ${contentFormat.name}; native HDR output eligible."
            }
            return HdrPlaybackAssessment(
                contentFormat = contentFormat,
                displayCapabilities = caps,
                isNativeHdrOutputActive = true,
                toneMappingRequested = false,
                toneMappingStatus = ToneMappingStatus.NOT_REQUIRED,
                toneMappingApplied = false,
                explanation = detail
            )
        }

        val toneMappingRequested = forceSdrToneMap || !displaySupportsContent || dvPathBlocked
        val status = when {
            toneMappingConfirmedByDecoder == true -> ToneMappingStatus.ACTIVE
            toneMappingConfirmedByDecoder == false -> ToneMappingStatus.UNSUPPORTED
            toneMappingRequested -> ToneMappingStatus.REQUESTED_NOT_CONFIRMED
            else -> ToneMappingStatus.UNKNOWN
        }
        val confirmedActive = status == ToneMappingStatus.ACTIVE

        val explanation = when {
            dvPathBlocked -> "Dolby Vision input detected, but this decoder/output path does not advertise Dolby Vision output capability."
            confirmedActive -> "Decoder confirmed tone-mapping ${contentFormat.name} to SDR output."
            status == ToneMappingStatus.UNSUPPORTED -> "Decoder reports tone-mapping is unsupported for ${contentFormat.name} on this device."
            forceSdrToneMap -> "SDR output requested; tone-mapping requested but not yet confirmed by the active decoder."
            else -> "Display does not advertise ${contentFormat.name}; tone-mapping requested where supported, not confirmed by decoder."
        }

        return HdrPlaybackAssessment(
            contentFormat = contentFormat,
            displayCapabilities = caps,
            isNativeHdrOutputActive = false,
            toneMappingRequested = toneMappingRequested,
            toneMappingStatus = status,
            toneMappingApplied = confirmedActive,
            explanation = explanation
        )
    }
}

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

    fun detectContentFormat(
        colorInfo: ColorInfo?,
        sampleMimeType: String?,
        codecs: String?,
        hasHdr10PlusDynamicMetadata: Boolean = false
    ): ContentHdrFormat {
        val transfer = when (colorInfo?.colorTransfer) {
            C.COLOR_TRANSFER_ST2084 -> HdrAssessmentPlanner.TRANSFER_ST2084
            C.COLOR_TRANSFER_HLG -> HdrAssessmentPlanner.TRANSFER_HLG
            else -> colorInfo?.colorTransfer
        }
        return HdrAssessmentPlanner.detectContentFormat(
            colorTransfer = transfer,
            sampleMimeType = sampleMimeType,
            codecs = codecs,
            hasHdr10PlusDynamicMetadata = hasHdr10PlusDynamicMetadata
        )
    }

    fun assessPlayback(
        colorInfo: ColorInfo?,
        sampleMimeType: String?,
        codecs: String?,
        forceSdrToneMap: Boolean,
        display: Display? = null,
        hasHdr10PlusDynamicMetadata: Boolean = false,
        toneMappingConfirmedByDecoder: Boolean? = null,
        dolbyVisionOutputSupported: Boolean? = null
    ): HdrPlaybackAssessment {
        val contentFormat = detectContentFormat(
            colorInfo = colorInfo,
            sampleMimeType = sampleMimeType,
            codecs = codecs,
            hasHdr10PlusDynamicMetadata = hasHdr10PlusDynamicMetadata
        )
        val caps = inspectDisplay(display)
        return HdrAssessmentPlanner.assess(
            contentFormat = contentFormat,
            caps = caps,
            forceSdrToneMap = forceSdrToneMap,
            toneMappingConfirmedByDecoder = toneMappingConfirmedByDecoder,
            dolbyVisionOutputSupported = dolbyVisionOutputSupported
        )
    }
}
