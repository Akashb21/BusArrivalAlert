package com.busarrival.alert

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.concurrent.thread
import kotlin.math.roundToInt

class LocationTrackingService : Service() {
    private lateinit var fused: FusedLocationProviderClient
    private val prefs by lazy { getSharedPreferences("journey", MODE_PRIVATE) }
    private var destination = "Dhaggi, Kamareddy, Telangana, India"
    private var alertMinutes = 20
    @Volatile private var destinationLat: Double? = null
    @Volatile private var destinationLon: Double? = null
    @Volatile private var routeRequestRunning = false
    @Volatile private var lastRouteCall = 0L
    private lateinit var callback: LocationCallback

    override fun onCreate() {
        super.onCreate()
        fused = LocationServices.getFusedLocationProviderClient(this)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        destination = intent?.getStringExtra("destination")
            ?: prefs.getString("destination", "Dhaggi, Kamareddy, Telangana, India")!!
        alertMinutes = intent?.getIntExtra("alertMinutes", 20)
            ?: prefs.getInt("alertMinutes", 20)

        prefs.edit().putString("destination", destination)
            .putInt("alertMinutes", alertMinutes).apply()

        startForeground(1001, notification("Starting continuous GPS tracking…"))
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            updateNotification("Location permission is required. Open the app and allow location.")
            stopSelf()
            return START_NOT_STICKY
        }

        destinationLat = null
        destinationLon = null
        resolveDestination()

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5000L)
            .setMinUpdateIntervalMillis(3000L)
            .setWaitForAccurateLocation(false)
            .build()

        callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { location ->
                    updateNotification("GPS tracking active • Accuracy ±${location.accuracy.roundToInt()} m")
                    updateEta(location)
                }
            }
        }
        fused.requestLocationUpdates(request, callback, mainLooper)
        return START_STICKY
    }

    private fun resolveDestination() {
        thread {
            var conn: HttpURLConnection? = null
            try {
                val q = URLEncoder.encode(destination, "UTF-8")
                conn = URL("https://nominatim.openstreetmap.org/search?q=$q&format=json&limit=1")
                    .openConnection() as HttpURLConnection
                conn.setRequestProperty("User-Agent", "BusArrivalAlert/1.0 (personal Android app)")
                conn.connectTimeout = 12000
                conn.readTimeout = 12000
                val arr = org.json.JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                if (arr.length() > 0) {
                    destinationLat = arr.getJSONObject(0).getString("lat").toDouble()
                    destinationLon = arr.getJSONObject(0).getString("lon").toDouble()
                    updateNotification("Destination found • GPS tracking continues")
                } else {
                    updateNotification("Destination not found. Check the destination name.")
                }
            } catch (_: Exception) {
                updateNotification("Could not find destination. Check internet connection.")
            } finally {
                conn?.disconnect()
            }
        }
    }

    private fun updateEta(location: Location) {
        val lat = destinationLat ?: return
        val lon = destinationLon ?: return
        val now = System.currentTimeMillis()
        if (now - lastRouteCall < 60000L || routeRequestRunning) return

        lastRouteCall = now
        routeRequestRunning = true
        thread {
            var conn: HttpURLConnection? = null
            try {
                val routeUrl = "https://router.project-osrm.org/route/v1/driving/${location.longitude},${location.latitude};$lon,$lat?overview=false"
                conn = URL(routeUrl).openConnection() as HttpURLConnection
                conn.connectTimeout = 12000
                conn.readTimeout = 12000
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val routes = json.optJSONArray("routes")
                if (routes == null || routes.length() == 0) {
                    updateNotification("GPS tracking active • Route estimate unavailable")
                    return@thread
                }

                val minutes = (routes.getJSONObject(0).getDouble("duration") / 60.0).roundToInt()
                updateNotification("GPS active • Estimated road time to destination: $minutes min")

                val alertKey = "alerted_${destination.lowercase()}_${alertMinutes}"
                if (minutes <= alertMinutes && !prefs.getBoolean(alertKey, false)) {
                    prefs.edit().putBoolean(alertKey, true).apply()
                    getSystemService(NotificationManager::class.java).notify(
                        1002,
                        NotificationCompat.Builder(this, "arrival_alerts")
                            .setSmallIcon(android.R.drawable.ic_dialog_map)
                            .setContentTitle("Destination is approximately $minutes minutes away")
                            .setContentText("You are nearing $destination. Please prepare to get off.")
                            .setPriority(NotificationCompat.PRIORITY_HIGH)
                            .setAutoCancel(true)
                            .build()
                    )
                }
            } catch (_: Exception) {
                updateNotification("GPS tracking active • Route estimate temporarily unavailable")
            } finally {
                conn?.disconnect()
                routeRequestRunning = false
            }
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("tracking", "Journey tracking", NotificationManager.IMPORTANCE_LOW))
            nm.createNotificationChannel(NotificationChannel("arrival_alerts", "Arrival alerts", NotificationManager.IMPORTANCE_HIGH))
        }
    }

    private fun notification(text: String): Notification =
        NotificationCompat.Builder(this, "tracking")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Bus Arrival Alert")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java).notify(1001, notification(text))
    }

    override fun onDestroy() {
        if (::callback.isInitialized) fused.removeLocationUpdates(callback)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
