package dev.caraalink.link

import android.content.res.Resources
import android.os.Build
import org.json.JSONObject

internal const val QD_LINK_VERSION = "1.9.8"

/** Long/short side of the phone and the car-shaped mirror area that fits in them. */
internal data class QdPhoneSizes(
    val long: Int,
    val short: Int,
    val mirrorWidth: Int,
    val mirrorHeight: Int,
)

/** Pure sizing helper extracted from [QdTransport] so it can be reused and tested. */
internal fun qdPhoneSizes(carW: Int, carH: Int): QdPhoneSizes {
    val dm = Resources.getSystem().displayMetrics
    val long = maxOf(dm.widthPixels, dm.heightPixels)
    val short = minOf(dm.widthPixels, dm.heightPixels)
    val phoneAspect = long.toFloat() / short
    val (mw, mh) = if (carW.toFloat() / carH > phoneAspect) {
        evenInt((carH * phoneAspect).toInt()) to carH
    } else {
        carW to evenInt((carW / phoneAspect).toInt())
    }
    return QdPhoneSizes(long, short, mw, mh)
}

internal fun evenInt(v: Int): Int = if (v % 2 != 0) v + 1 else v

/** Builds the PHONE_INFO payload, extracted from [QdTransport]. */
internal fun qdPhoneInfo(w: Int, h: Int, mirrorType: Int, sizes: QdPhoneSizes): JSONObject {
    return JSONObject()
        .put("PhoneWidth", sizes.long).put("PhoneHeight", sizes.short)
        .put("MirrorWidth", sizes.mirrorWidth).put("MirrorHeight", sizes.mirrorHeight)
        .put("PhoneWidthInApp", w).put("PhoneHeightInApp", h)
        .put("MirrorWidthInApp", w).put("MirrorHeightInApp", h)
        .put("MirrorTypeSupport", mirrorType).put("Platform", 0)
        .put("PlatformVersion", Build.VERSION.SDK_INT.toString())
        .put("Version", QD_LINK_VERSION)
        .put("PhoneBrand", Build.MANUFACTURER).put("PhoneModel", Build.MODEL)
        .put("PhoneUUID", "").put("PhoneName", "")
        .put("PhoneFeature", JSONObject().put("PassistMobileNum", ""))
        .put("PhoneSystemTime", 0)
}
