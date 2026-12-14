package com.busarrival.alert

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {
    private val requestCode = 44
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        val dest = findViewById<EditText>(R.id.destination)
        val mins = findViewById<EditText>(R.id.alertMinutes)
        val status = findViewById<TextView>(R.id.status)
        findViewById<Button>(R.id.start).setOnClickListener {
            val permissions = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) permissions.add(Manifest.permission.POST_NOTIFICATIONS)
            val missing = permissions.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
            if (missing.isNotEmpty()) {
                ActivityCompat.requestPermissions(this, missing.toTypedArray(), requestCode)
            } else {
                launchTracking(dest.text.toString(), mins.text.toString().toIntOrNull() ?: 20)
                status.text = "Tracking started. Keep the notification visible."
            }
        }
        findViewById<Button>(R.id.stop).setOnClickListener {
            stopService(Intent(this, LocationTrackingService::class.java))
            status.text = "Tracking stopped."
        }
    }
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == this.requestCode &&
            (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
             ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED)) {
            val dest = findViewById<EditText>(R.id.destination).text.toString()
            val mins = findViewById<EditText>(R.id.alertMinutes).text.toString().toIntOrNull() ?: 20
            launchTracking(dest, mins)
        }
    }
    private fun launchTracking(destination: String, minutes: Int) {
        if (destination.isBlank() || minutes < 1) return
        val i = Intent(this, LocationTrackingService::class.java)
            .putExtra("destination", destination).putExtra("alertMinutes", minutes)
        ContextCompat.startForegroundService(this, i)
    }
}
