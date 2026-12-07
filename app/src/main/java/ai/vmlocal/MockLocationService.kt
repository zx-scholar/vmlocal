package ai.vmlocal

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.mutableStateOf
import java.util.Locale

class MockLocationService : Service() {

    private lateinit var locationManager: LocationManager
    private val handler = Handler(Looper.getMainLooper())
    private var targetLat = 0.0
    private var targetLng = 0.0
    private var providersRegistered = false

    private val ticker = object : Runnable {
        override fun run() {
            pushLocation()
            handler.postDelayed(this, INTERVAL_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(LOCATION_SERVICE) as LocationManager
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val lat = intent?.getDoubleExtra(EXTRA_LAT, Double.NaN) ?: Double.NaN
        val lng = intent?.getDoubleExtra(EXTRA_LNG, Double.NaN) ?: Double.NaN
        if (lat.isNaN() || lng.isNaN()) {
            fail("坐标无效")
            stopSelf()
            return START_NOT_STICKY
        }
        targetLat = lat
        targetLng = lng
        startAsForeground()
        if (!registerProviders()) {
            stopSelf()
            return START_NOT_STICKY
        }
        handler.removeCallbacks(ticker)
        handler.post(ticker)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        unregisterProviders()
        status.value = Status.IDLE
        super.onDestroy()
    }

    private fun registerProviders(): Boolean {
        return try {
            PROVIDERS.forEach { provider ->
                runCatching { locationManager.removeTestProvider(provider) }
                locationManager.addTestProvider(
                    provider,
                    false,
                    true,
                    false,
                    false,
                    true,
                    true,
                    true,
                    Criteria.POWER_LOW,
                    Criteria.ACCURACY_FINE
                )
                locationManager.setTestProviderEnabled(provider, true)
            }
            providersRegistered = true
            status.value = Status.RUNNING
            message.value = ""
            true
        } catch (e: SecurityException) {
            fail("未获得模拟定位权限，请在开发者选项中选中本应用")
            false
        } catch (e: IllegalArgumentException) {
            fail("注册模拟位置提供者失败：${e.message}")
            false
        }
    }

    private fun unregisterProviders() {
        if (!providersRegistered) return
        PROVIDERS.forEach { provider ->
            runCatching {
                locationManager.setTestProviderEnabled(provider, false)
                locationManager.removeTestProvider(provider)
            }
        }
        providersRegistered = false
    }

    private fun pushLocation() {
        val now = System.currentTimeMillis()
        PROVIDERS.forEach { provider ->
            val location = Location(provider).apply {
                latitude = targetLat
                longitude = targetLng
                altitude = 0.0
                speed = 0f
                bearing = 0f
                accuracy = 5f
                time = now
                elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            }
            try {
                locationManager.setTestProviderLocation(provider, location)
            } catch (e: SecurityException) {
                fail("写入模拟位置失败：${e.message}")
            }
        }
    }

    private fun startAsForeground() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setContentTitle(getString(R.string.app_name))
            .setContentText(String.format(Locale.US, "模拟位置 %.6f, %.6f", targetLat, targetLng))
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setOngoing(true)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "模拟定位",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun fail(reason: String) {
        status.value = Status.ERROR
        message.value = reason
    }

    companion object {
        const val EXTRA_LAT = "lat"
        const val EXTRA_LNG = "lng"

        private const val CHANNEL_ID = "mock_location"
        private const val NOTIFICATION_ID = 1001
        private const val INTERVAL_MS = 1000L
        private val PROVIDERS = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER
        )

        enum class Status { IDLE, RUNNING, ERROR }

        val status = mutableStateOf(Status.IDLE)
        val message = mutableStateOf("")
    }
}
