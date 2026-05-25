package com.dingwei.locationmock

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*

class MockLocationService : Service() {

    private val binder = LocalBinder()
    private var isRunning = false
    private var currentLat: Double = 0.0
    private var currentLng: Double = 0.0
    private var locationManager: LocationManager? = null
    private var job: Job? = null
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    companion object {
        private const val MOCK_PROVIDER = LocationManager.GPS_PROVIDER
        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "mock_location_channel"
        private const val LOCATION_INTERVAL_MS = 1000L
    }

    inner class LocalBinder : Binder() {
        fun getService(): MockLocationService = this@MockLocationService
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val lat = intent?.getDoubleExtra("latitude", 0.0) ?: 0.0
        val lng = intent?.getDoubleExtra("longitude", 0.0) ?: 0.0

        if (lat != 0.0 || lng != 0.0) {
            currentLat = lat
            currentLng = lng
        }

        createNotificationChannel()
        startForeground(NOTIFICATION_ID, createNotification())

        startMockProvider()

        return START_STICKY
    }

    override fun onDestroy() {
        stopMockProvider()
        scope.cancel()
        super.onDestroy()
    }

    fun isRunning(): Boolean = isRunning

    fun getCurrentLocation(): Pair<Double, Double> = currentLat to currentLng

    fun updateLocation(latitude: Double, longitude: Double) {
        currentLat = latitude
        currentLng = longitude
    }

    private fun startMockProvider() {
        locationManager = getSystemService(LOCATION_SERVICE) as LocationManager

        try {
            locationManager?.addTestProvider(
                MOCK_PROVIDER,
                false,   // requiresNetwork
                false,   // requiresSatellite
                false,   // requiresCell
                false,   // hasMonetaryCost
                true,    // supportsAltitude
                true,    // supportsSpeed
                true,    // supportsBearing
                android.location.Criteria.POWER_LOW,
                android.location.Criteria.ACCURACY_FINE
            )

            locationManager?.setTestProviderEnabled(MOCK_PROVIDER, true)

            isRunning = true

            // 定时发送位置更新
            job = scope.launch {
                while (isActive) {
                    val location = createMockLocation(currentLat, currentLng)
                    try {
                        locationManager?.setTestProviderLocation(MOCK_PROVIDER, location)
                    } catch (e: SecurityException) {
                        // 未授权模拟定位
                        stopSelf()
                        break
                    } catch (e: IllegalArgumentException) {
                        // Provider 未注册
                        break
                    }
                    delay(LOCATION_INTERVAL_MS)
                }
            }
        } catch (e: SecurityException) {
            isRunning = false
            stopSelf()
        } catch (e: Exception) {
            isRunning = false
            stopSelf()
        }
    }

    private fun stopMockProvider() {
        job?.cancel()
        job = null

        try {
            locationManager?.clearTestProviderEnabled(MOCK_PROVIDER)
            locationManager?.clearTestProviderLocation(MOCK_PROVIDER)
            locationManager?.removeTestProvider(MOCK_PROVIDER)
        } catch (e: Exception) {
            // 忽略清理时的异常
        }

        isRunning = false
    }

    private fun createMockLocation(lat: Double, lng: Double): Location {
        return Location(MOCK_PROVIDER).apply {
            latitude = lat
            longitude = lng
            altitude = 0.0
            time = System.currentTimeMillis()
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            accuracy = 5.0f
            speed = 0.0f
            bearing = 0.0f

            // 使其看起来像真实的 GPS 定位
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                bearingAccuracyDegrees = 0.1f
                speedAccuracyMetersPerSecond = 0.1f
                verticalAccuracyMeters = 1.0f
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "模拟定位服务",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "显示模拟定位运行状态"
            }

            val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("模拟定位运行中")
            .setContentText("当前: %.6f, %.6f".format(currentLat, currentLng))
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }
}
