package dev.caraalink.sensor

import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.SensorManager
import android.os.Build
import android.view.Display
import android.view.Surface
import android.view.WindowManager

/**
 * Rotasi layar saat ini relatif terhadap orientasi natural perangkat.
 * [Context.getDisplay] butuh API 30; di API 29 pakai WindowManager (deprecated).
 */
internal fun displayRotation(context: Context): Int {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        return context.display?.rotation ?: Surface.ROTATION_0
    }
    val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
    return displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
}

/**
 * Remap rotation matrix sensor (sumbu natural perangkat) ke sumbu layar sesuai
 * [rotation] agar heading dan tilt relatif terhadap layar tetap konsisten di
 * portrait maupun landscape.
 */
internal fun remapToDisplay(rotationMatrix: FloatArray, rotation: Int): FloatArray {
    val remapped = FloatArray(rotationMatrix.size)
    val ok = when (rotation) {
        Surface.ROTATION_90 ->
            SensorManager.remapCoordinateSystem(
                rotationMatrix, SensorManager.AXIS_Y, SensorManager.AXIS_MINUS_X, remapped,
            )
        Surface.ROTATION_180 ->
            SensorManager.remapCoordinateSystem(
                rotationMatrix, SensorManager.AXIS_MINUS_X, SensorManager.AXIS_MINUS_Y, remapped,
            )
        Surface.ROTATION_270 ->
            SensorManager.remapCoordinateSystem(
                rotationMatrix, SensorManager.AXIS_MINUS_Y, SensorManager.AXIS_X, remapped,
            )
        else -> return rotationMatrix
    }
    return if (ok) remapped else rotationMatrix
}
