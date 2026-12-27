package dev.caraalink.link.qd

import android.os.Build
import org.json.JSONObject

internal const val QD_LINK_VERSION = "1.9.8"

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
