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
    private var destination = "Dhaggi, Kamareddy, Telangana, India"
    private var alertMinutes = 20
    @Volatile private var destinationLat: Double? = null
    @Volatile private var destinationLon: Double? = null
    @Volatile private var alerted = false
    @Volatile private var lastRouteCall = 0L
    private lateinit var callback: LocationCallback

    override fun onCreate() {
        super.onCreate()
        fused = LocationServices.getFusedLocationProviderClient(this)
        createChannel()
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        destination = intent?.getStringExtra("destination") ?: destination
        alertMinutes = intent?.getIntExtra("alertMinutes", 20) ?: 20
        startForeground(1001, notification("Waiting for GPS location…"))
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            stopSelf(); return START_NOT_STICKY
        }
        resolveDestination()
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 10000L).setMinUpdateIntervalMillis(5000L).build()
        callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) { result.lastLocation?.let { updateEta(it) } }
        }
        fused.requestLocationUpdates(request, callback, mainLooper)
        return START_NOT_STICKY
    }
    private fun resolveDestination() {
        thread {
            var conn: HttpURLConnection? = null
            try {
                val q = URLEncoder.encode(destination, "UTF-8")
                conn = URL("https://nominatim.openstreetmap.org/search?q=$q&format=json&limit=1").openConnection() as HttpURLConnection
                conn.setRequestProperty("User-Agent", "BusArrivalAlert/1.0 (personal Android app)")
                conn.connectTimeout = 12000; conn.readTimeout = 12000
                val arr = org.json.JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                if (arr.length() > 0) {
                    destinationLat = arr.getJSONObject(0).getString("lat").toDouble()
                    destinationLon = arr.getJSONObject(0).getString("lon").toDouble()
                    updateNotification("Destination found. Waiting for route estimate…")
                } else updateNotification("Destination not found. Check its name.")
            } catch (_: Exception) {
                updateNotification("Could not find destination. Check internet or destination name.")
            } finally { conn?.disconnect() }
        }
    }
    private fun updateEta(loc: Location) {
        val lat = destinationLat ?: run { updateNotification("GPS active. Finding destination…"); return }
        val lon = destinationLon ?: return
        val now = System.currentTimeMillis()
        if (now - lastRouteCall < 60000L) return
        lastRouteCall = now
        thread {
            var conn: HttpURLConnection? = null
            try {
                val routeUrl = "https://router.project-osrm.org/route/v1/driving/${loc.longitude},${loc.latitude};$lon,$lat?overview=false"
                conn = URL(routeUrl).openConnection() as HttpURLConnection
                conn.connectTimeout = 12000; conn.readTimeout = 12000
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val routes = json.optJSONArray("routes")
                if (routes == null || routes.length() == 0) {
                    updateNotification("Route unavailable. GPS tracking continues."); return@thread
                }
                val minutes = (routes.getJSONObject(0).getDouble("duration") / 60.0).roundToInt()
                updateNotification("Estimated driving time: $minutes min (not live traffic)")
                if (!alerted && minutes <= alertMinutes) {
                    alerted = true
                    getSystemService(NotificationManager::class.java).notify(1002,
                        NotificationCompat.Builder(this, "arrival_alerts")
                            .setSmallIcon(android.R.drawable.ic_dialog_map)
                            .setContentTitle("Destination is about $alertMinutes minutes away")
                            .setContentText("Route estimate: $minutes min. Please prepare to get off.")
                            .setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).build())
                }
            } catch (_: Exception) {
                updateNotification("GPS active. Route estimate temporarily unavailable.")
            } finally { conn?.disconnect() }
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
        NotificationCompat.Builder(this, "tracking").setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Bus Arrival Alert").setContentText(text).setOngoing(true).setOnlyAlertOnce(true).build()
    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java).notify(1001, notification(text))
    }
    override fun onDestroy() {
        if (::callback.isInitialized) fused.removeLocationUpdates(callback)
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
