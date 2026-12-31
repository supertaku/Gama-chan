package com.supertaku.gamachan.settings

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs
import kotlin.math.sqrt

/** How much harder than lying still, in m/s². Walking and putting the phone down stay under it. */
private const val HARD = 11f

/** Swings closer together than this are one swing, and further apart than [WITHIN] in all are no shake. */
private const val APART = 90L
private const val WITHIN = 1_100L
private const val SWINGS = 3

/** Nothing counts for this long after a shake, so that one shake never switches there and back. */
private const val REST = 1_600L

/** Finds a shake in what the phone's motion sensor reports: a few hard swings, quickly one after another. */
class ShakeDetector {
    private val swings = ArrayDeque<Long>()
    private var quietUntil = Long.MIN_VALUE

    /** True once for each shake. [time] is in milliseconds. */
    fun moved(x: Float, y: Float, z: Float, time: Long): Boolean {
        val force = abs(sqrt(x * x + y * y + z * z) - SensorManager.GRAVITY_EARTH)
        if (force < HARD || time < quietUntil) return false
        while (swings.isNotEmpty() && time - swings.first() > WITHIN) swings.removeFirst()
        if (swings.isNotEmpty() && time - swings.last() < APART) return false
        swings += time
        if (swings.size < SWINGS) return false
        swings.clear()
        quietUntil = time + REST
        return true
    }
}

/** Listens for a shake between [start] and [stop], which is only while the app is on screen. */
class Shaking(context: Context, private val onShake: () -> Unit) : SensorEventListener {
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val detector = ShakeDetector()

    fun start() {
        val motion = sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        sensors.registerListener(this, motion, SensorManager.SENSOR_DELAY_UI)
    }

    fun stop() {
        sensors?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val (x, y, z) = event.values
        if (detector.moved(x, y, z, event.timestamp / 1_000_000)) onShake()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
