package com.psk.videoplayer.feature.casting

import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display
import androidx.mediarouter.media.MediaControlIntent
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class CastDeviceItem(
    val id: String,
    val name: String,
    val description: String,
    val isConnected: Boolean,
    val supportsVolumeControl: Boolean,
    val isExternalDisplay: Boolean
)

@Singleton
class CastManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val mediaRouter: MediaRouter = MediaRouter.getInstance(context)
    private val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager

    private val selector = MediaRouteSelector.Builder()
        .addControlCategory(MediaControlIntent.CATEGORY_REMOTE_PLAYBACK)
        .addControlCategory(MediaControlIntent.CATEGORY_LIVE_VIDEO)
        .build()

    private val _devices = MutableStateFlow<List<CastDeviceItem>>(emptyList())
    val devices: StateFlow<List<CastDeviceItem>> = _devices.asStateFlow()

    private val _activeDevice = MutableStateFlow<CastDeviceItem?>(null)
    val activeDevice: StateFlow<CastDeviceItem?> = _activeDevice.asStateFlow()

    private val callback = object : MediaRouter.Callback() {
        override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) = refreshRoutes()
        override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) = refreshRoutes()
        override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) = refreshRoutes()
        override fun onRouteSelected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) = refreshRoutes()
        override fun onRouteUnselected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) = refreshRoutes()
    }

    fun startDiscovery() {
        mediaRouter.addCallback(selector, callback, MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY)
        refreshRoutes()
    }

    fun stopDiscovery() {
        mediaRouter.removeCallback(callback)
    }

    fun selectDevice(deviceId: String) {
        val route = mediaRouter.routes.firstOrNull { it.id == deviceId } ?: return
        mediaRouter.selectRoute(route)
        refreshRoutes()
    }

    fun disconnect() {
        mediaRouter.unselect(MediaRouter.UNSELECT_REASON_DISCONNECTED)
        refreshRoutes()
    }

    fun setRemoteVolume(delta: Int) {
        mediaRouter.selectedRoute.requestUpdateVolume(delta)
    }

    fun refreshRoutes() {
        val routes = mediaRouter.routes
            .filter { !it.isDefault && it.matchesSelector(selector) }
            .map { route ->
                CastDeviceItem(
                    id = route.id,
                    name = route.name,
                    description = route.description ?: "Wireless media route",
                    isConnected = route.isSelected,
                    supportsVolumeControl = route.volumeHandling == MediaRouter.RouteInfo.PLAYBACK_VOLUME_VARIABLE,
                    isExternalDisplay = false
                )
            }

        val presentationDisplays = displayManager?.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
            ?.filter { it.displayId != Display.DEFAULT_DISPLAY }
            ?.map { display ->
                CastDeviceItem(
                    id = "ext_disp_${display.displayId}",
                    name = display.name,
                    description = "Wired/Wireless Presentation Display",
                    isConnected = true,
                    supportsVolumeControl = false,
                    isExternalDisplay = true
                )
            }
            .orEmpty()

        val all = routes + presentationDisplays
        _devices.value = all
        _activeDevice.value = all.firstOrNull { it.isConnected }
    }
}
