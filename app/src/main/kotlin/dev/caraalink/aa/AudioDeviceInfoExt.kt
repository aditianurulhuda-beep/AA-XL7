package dev.caraalink.aa

import android.media.AudioDeviceInfo

/** Compact `type:productName` form used in audio-routing diagnostics. */
fun AudioDeviceInfo.label(): String = "${type}:${productName}"
