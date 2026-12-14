package com.zoncam.camera

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable data object CameraRoute : NavKey

@Serializable data object StudioRoute : NavKey

@Serializable data object CropRoute : NavKey

@Serializable data object CompressRoute : NavKey

@Serializable data object ZonWebRoute : NavKey
