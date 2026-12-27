package dev.caraalink.link.qd

/** Long/short side of the phone and the car-shaped mirror area that fits in them. */
internal data class QdPhoneSizes(
    val long: Int,
    val short: Int,
    val mirrorWidth: Int,
    val mirrorHeight: Int,
)

/** Pure sizing helper extracted from [QdTransport] so it can be reused and tested. */
internal fun qdPhoneSizes(phoneLong: Int, phoneShort: Int, carW: Int, carH: Int): QdPhoneSizes {
    val long = phoneLong
    val short = phoneShort
    val phoneAspect = long.toFloat() / short
    val (mw, mh) = if (carW.toFloat() / carH > phoneAspect) {
        evenInt((carH * phoneAspect).toInt()) to carH
    } else {
        carW to evenInt((carW / phoneAspect).toInt())
    }
    return QdPhoneSizes(long, short, mw, mh)
}

internal fun evenInt(v: Int): Int = if (v % 2 != 0) v + 1 else v
