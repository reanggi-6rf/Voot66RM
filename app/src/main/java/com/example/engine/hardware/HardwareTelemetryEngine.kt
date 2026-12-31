package com.example.engine.hardware

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.MediaRecorder
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import com.example.data.local.ToolkitRepository
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BatteryTelemetry(
    val levelPercent: Int,
    val status: String,
    val pluggedSource: String,
    val health: String,
    val technology: String,
    val temperatureCelsius: Float,
    val voltageMv: Int
)

data class SensorSnapshot(
    val sensorName: String,
    val sensorType: String,
    val vendor: String,
    val values: List<Float>,
    val unit: String,
    val available: Boolean
)

data class GpsSnapshot(
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double,
    val accuracyMeters: Float,
    val speedMps: Float,
    val bearingDeg: Float,
    val provider: String,
    val timestamp: Long
)

class HardwareTelemetryEngine(
    private val context: Context,
    private val repository: ToolkitRepository
) {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    private var activeRecorder: MediaRecorder? = null
    private var recordingFile: File? = null

    fun readBatteryTelemetry(): BatteryTelemetry {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1

        val status = when (intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
            BatteryManager.BATTERY_STATUS_FULL -> "Full"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Not Charging"
            else -> "Unknown"
        }
        val plugged = when (intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC Charger"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> "Battery"
        }
        val health = when (intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, -1)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            else -> "Unknown"
        }
        val tech = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: "Unknown"
        val tempC = (intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val voltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0

        return BatteryTelemetry(
            levelPercent = pct,
            status = status,
            pluggedSource = plugged,
            health = health,
            technology = tech,
            temperatureCelsius = tempC,
            voltageMv = voltageMv
        )
    }

    fun observeLiveSensors(): Flow<List<SensorSnapshot>> = callbackFlow {
        val trackedSpecs = listOf(
            Triple(Sensor.TYPE_ACCELEROMETER, "Accelerometer", "m/s²"),
            Triple(Sensor.TYPE_GYROSCOPE, "Gyroscope", "rad/s"),
            Triple(Sensor.TYPE_MAGNETIC_FIELD, "Magnetometer", "µT"),
            Triple(Sensor.TYPE_LIGHT, "Light", "lux"),
            Triple(Sensor.TYPE_PROXIMITY, "Proximity", "cm"),
            Triple(Sensor.TYPE_PRESSURE, "Barometer", "hPa")
        )

        val stateMap = linkedMapOf<Int, SensorSnapshot>()
        val registered = mutableListOf<Sensor>()

        trackedSpecs.forEach { (type, label, unit) ->
            val sensor = sensorManager?.getDefaultSensor(type)
            if (sensor != null) {
                stateMap[type] = SensorSnapshot(
                    sensorName = sensor.name,
                    sensorType = label,
                    vendor = sensor.vendor,
                    values = emptyList(),
                    unit = unit,
                    available = true
                )
                registered += sensor
            } else {
                stateMap[type] = SensorSnapshot(
                    sensorName = "Tidak tersedia",
                    sensorType = label,
                    vendor = "-",
                    values = emptyList(),
                    unit = unit,
                    available = false
                )
            }
        }
        trySend(stateMap.values.toList())

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val existing = stateMap[event.sensor.type] ?: return
                stateMap[event.sensor.type] = existing.copy(values = event.values.toList())
                trySend(stateMap.values.toList())
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        registered.forEach { sensor ->
            runCatching {
                sensorManager?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            }
        }

        awaitClose {
            sensorManager?.unregisterListener(listener)
        }
    }

    @SuppressLint("MissingPermission")
    fun observeGpsLocation(): Flow<Result<GpsSnapshot>> = callbackFlow {
        val lm = locationManager
        if (lm == null) {
            trySend(Result.failure(IllegalStateException("LocationManager tidak tersedia.")))
            close()
            return@callbackFlow
        }

        val gpsEnabled = runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
        val netEnabled = runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)

        if (!gpsEnabled && !netEnabled) {
            trySend(Result.failure(IllegalStateException("GPS & Network Location mati. Aktifkan Location Services perangkat.")))
        }

        fun emitLocation(loc: Location) {
            trySend(
                Result.success(
                    GpsSnapshot(
                        latitude = loc.latitude,
                        longitude = loc.longitude,
                        altitudeMeters = loc.altitude,
                        accuracyMeters = loc.accuracy,
                        speedMps = loc.speed,
                        bearingDeg = loc.bearing,
                        provider = loc.provider ?: "unknown",
                        timestamp = loc.time
                    )
                )
            )
        }

        val last = runCatching {
            lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
        }.getOrNull()
        last?.let { emitLocation(it) }

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                emitLocation(location)
            }
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
        }

        try {
            if (gpsEnabled) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1500L, 1f, listener, Looper.getMainLooper())
            }
            if (netEnabled) {
                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 2500L, 2f, listener, Looper.getMainLooper())
            }
        } catch (e: SecurityException) {
            trySend(Result.failure(e))
        } catch (e: Exception) {
            trySend(Result.failure(e))
        }

        awaitClose {
            runCatching { lm.removeUpdates(listener) }
        }
    }

    fun startAudioRecording(audioDir: File): Result<File> {
        return runCatching {
            if (!audioDir.exists()) audioDir.mkdirs()
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val outFile = File(audioDir, "rec_$stamp.m4a")
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(128000)
                setAudioSamplingRate(44100)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }
            activeRecorder = recorder
            recordingFile = outFile
            repository.logInfo("AudioRecorder", "Recording started: ${outFile.name}")
            outFile
        }.onFailure {
            activeRecorder?.release()
            activeRecorder = null
            repository.logError("AudioRecorder", "Failed starting recording", it)
        }
    }

    fun currentMaxAmplitude(): Int {
        return runCatching { activeRecorder?.maxAmplitude ?: 0 }.getOrDefault(0)
    }

    fun stopAudioRecording(): Result<File?> {
        return runCatching {
            val rec = activeRecorder
            val file = recordingFile
            activeRecorder = null
            recordingFile = null
            rec?.apply {
                runCatching { stop() }
                release()
            }
            if (file != null) {
                repository.logInfo("AudioRecorder", "Recording saved: ${file.name} (${file.length()} bytes)")
            }
            file
        }.onFailure {
            repository.logError("AudioRecorder", "Error stopping recording", it)
        }
    }

    fun readCpuInfoSummary(): Map<String, String> {
        val map = linkedMapOf<String, String>()
        runCatching {
            val freqFile = File("/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq")
            if (freqFile.exists() && freqFile.canRead()) {
                val khz = freqFile.readText().trim().toLongOrNull()
                if (khz != null) map["CPU0 Current Freq"] = "${khz / 1000} MHz"
            }
            val cpuInfo = File("/proc/cpuinfo")
            if (cpuInfo.exists() && cpuInfo.canRead()) {
                val lines = cpuInfo.readLines()
                val hw = lines.firstOrNull { it.startsWith("Hardware", true) }?.substringAfter(":")?.trim()
                val modelName = lines.firstOrNull { it.startsWith("model name", true) }?.substringAfter(":")?.trim()
                if (!hw.isNullOrBlank()) map["SoC / Hardware"] = hw
                if (!modelName.isNullOrBlank()) map["CPU Model"] = modelName
            }
        }
        return map
    }
}
