package com.example.shakecounter

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import kotlin.math.sqrt

class MainActivity : AppCompatActivity(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private lateinit var tvAmplitude: TextView
    private lateinit var tvFrequency: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvAssessment: TextView
    private lateinit var btnStart: Button
    private lateinit var btnStop: Button
    private lateinit var vibrator: Vibrator

    private var accelerometer: Sensor? = null

    private var isMeasuring = false
    private var maxAmplitude: Float = 0f
    private var peakCount = 0
    private var lastPeakTime: Long = 0

    private val accelerationHistory = mutableListOf<Float>()
    private val timeHistory = mutableListOf<Long>()

    companion object {
        private const val MEASUREMENT_DURATION = 5000L
        private const val TREMOR_THRESHOLD = 0.1f
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvAmplitude = findViewById(R.id.tvAmplitude)
        tvFrequency = findViewById(R.id.tvFrequency)
        tvStatus = findViewById(R.id.tvStatus)
        tvAssessment = findViewById(R.id.tvAssessment)
        btnStart = findViewById(R.id.btnStart)
        btnStop = findViewById(R.id.btnStop)

        vibrator = getSystemService(Vibrator::class.java)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager

        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        if (accelerometer == null) {
            tvStatus.text = "Акселерометр не найден!"
            btnStart.isEnabled = false
            Toast.makeText(this, "Устройство не поддерживает акселерометр", Toast.LENGTH_LONG).show()
        }

        btnStart.setOnClickListener {
            startMeasurement()
        }

        btnStop.setOnClickListener {
            stopMeasurement()
        }
    }

    private fun startMeasurement() {
        isMeasuring = true
        accelerationHistory.clear()
        timeHistory.clear()
        maxAmplitude = 0f
        peakCount = 0
        lastPeakTime = 0

        btnStart.isEnabled = false
        btnStop.isEnabled = true
        tvStatus.text = "Измерение..."
        tvStatus.setTextColor(getColor(android.R.color.holo_blue_dark))
        tvAmplitude.text = "0.00 m/s²"
        tvFrequency.text = "0 Hz"
        tvAssessment.text = "-"

        accelerometer?.let { sensor ->
            sensorManager.registerListener(
                this,
                sensor,
                SensorManager.SENSOR_DELAY_FASTEST
            )
        }

        btnStop.postDelayed({
            if (isMeasuring) {
                stopMeasurement()
            }
        }, MEASUREMENT_DURATION)
    }

    private fun stopMeasurement() {
        isMeasuring = false
        sensorManager.unregisterListener(this)

        btnStart.isEnabled = true
        btnStop.isEnabled = false
        tvStatus.text = "Завершено"
        tvStatus.setTextColor(getColor(android.R.color.holo_green_dark))

        analyzeResults()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(
                VibrationEffect.createOneShot(200, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(200)
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (!isMeasuring || event == null) return

        if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            val x = event.values[0]
            val y = event.values[1]
            val z = event.values[2]
            val currentTime = System.currentTimeMillis()

            val acceleration = sqrt((x * x + y * y + z * z).toDouble()).toFloat()
            val netAcceleration = kotlin.math.abs(acceleration - 9.8f)

            accelerationHistory.add(netAcceleration)
            timeHistory.add(currentTime)

            if (netAcceleration > maxAmplitude) {
                maxAmplitude = netAcceleration
            }

            if (accelerationHistory.size > 2) {
                val prevAccel = accelerationHistory[accelerationHistory.size - 2]
                val currAccel = accelerationHistory[accelerationHistory.size - 1]

                if (currAccel > prevAccel + TREMOR_THRESHOLD &&
                    currentTime - lastPeakTime > 100) {
                    peakCount++
                    lastPeakTime = currentTime
                }
            }

            tvAmplitude.text = String.format("%.2f m/s²", maxAmplitude)

            if (timeHistory.size >= 2) {
                val duration = (currentTime - timeHistory.first()) / 1000.0
                if (duration > 0) {
                    val frequency = peakCount / duration
                    tvFrequency.text = String.format("%.1f Hz", frequency)
                }
            }
        }
    }

    private fun analyzeResults() {
        val assessment = when {
            maxAmplitude < 0.5f -> "Норма ✅"
            maxAmplitude < 1.0f -> "Легкий тремор ⚠️"
            maxAmplitude < 2.0f -> "Средний тремор ⚠️"
            else -> "Сильный тремор ❗"
        }

        tvAssessment.text = assessment

        val color = when {
            maxAmplitude < 0.5f -> getColor(android.R.color.holo_green_dark)
            maxAmplitude < 2.0f -> getColor(android.R.color.holo_orange_dark)
            else -> getColor(android.R.color.holo_red_dark)
        }
        tvAssessment.setTextColor(color)

        Toast.makeText(
            this,
            "Результат: $assessment\nАмплитуда: ${String.format("%.2f", maxAmplitude)} m/s²",
            Toast.LENGTH_LONG
        ).show()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // Не используется
    }

    override fun onResume() {
        super.onResume()
        if (!isMeasuring) {
            if (accelerometer == null) {
                tvStatus.text = "Акселерометр не найден!"
            } else {
                tvStatus.text = "Готов к измерению"
                tvStatus.setTextColor(getColor(android.R.color.holo_orange_dark))
            }
        }
    }

    override fun onPause() {
        super.onPause()
        if (isMeasuring) {
            stopMeasurement()
        }
        sensorManager.unregisterListener(this)
    }

    override fun onDestroy() {
        super.onDestroy()
        sensorManager.unregisterListener(this)
    }
}