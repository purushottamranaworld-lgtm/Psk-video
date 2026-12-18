package com.psk.videoplayer.core.diagnostics

import android.content.Context
import android.os.Build
import com.psk.videoplayer.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class DiagnosticEvent(
    val timestampMs: Long,
    val tag: String,
    val message: String
)

@Singleton
class DiagnosticLogger @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val _events = MutableStateFlow<List<DiagnosticEvent>>(emptyList())
    val events: StateFlow<List<DiagnosticEvent>> = _events.asStateFlow()

    fun log(tag: String, message: String) {
        val entry = DiagnosticEvent(System.currentTimeMillis(), tag, message)
        _events.value = (_events.value + entry).takeLast(200)
    }

    fun exportReport(): File {
        val outDir = File(context.cacheDir, "diagnostics").apply { mkdirs() }
        val file = File(outDir, "psk_diagnostics_${System.currentTimeMillis()}.txt")
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        val content = buildString {
            appendLine("PSK Video Player Diagnostics")
            appendLine("App Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("---")
            _events.value.forEach { ev ->
                appendLine("[${fmt.format(Date(ev.timestampMs))}] [${ev.tag}] ${ev.message}")
            }
        }
        file.writeText(content)
        return file
    }

    fun clear() {
        _events.value = emptyList()
    }
}
