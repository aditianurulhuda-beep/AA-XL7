package dev.caraalink.settings

import android.content.Context

/** Audio route and microphone gain settings. */
object AudioSettings {

    enum class AaAudioRoute { BT_PREFERRED, DEVICE_ONLY, PHONE_DIRECT }

    /** Mic gain limits; shared by the Settings slider and the stored-value clamp. */
    internal const val AA_MIC_GAIN_MIN = 0.1f
    internal const val AA_MIC_GAIN_MAX = 5.0f
    internal const val AA_MIC_GAIN_DEFAULT = 1.0f

    fun aaAudioRoute(context: Context): AaAudioRoute =
        enumPref(context, PreferenceKeys.AA_AUDIO_ROUTE, AaAudioRoute.PHONE_DIRECT)
    fun setAaAudioRoute(context: Context, value: AaAudioRoute) =
        setEnum(context, PreferenceKeys.AA_AUDIO_ROUTE, value)

    fun aaMicGain(context: Context): Float =
        prefs(context).getFloat(PreferenceKeys.AA_MIC_GAIN, AA_MIC_GAIN_DEFAULT)
    fun setAaMicGain(context: Context, value: Float) =
        prefs(context).edit { putFloat(PreferenceKeys.AA_MIC_GAIN, value.coerceIn(AA_MIC_GAIN_MIN, AA_MIC_GAIN_MAX)) }
}
