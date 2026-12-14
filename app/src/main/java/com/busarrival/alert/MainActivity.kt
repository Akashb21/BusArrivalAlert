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
        val key = findViewById<EditText>(R.id.googleApiKey)
        val status = findViewById<TextView>(R.id.status)
        val prefs = getSharedPreferences("journey", MODE_PRIVATE)
        key.setText(prefs.getString("googleApiKey", ""))
        findViewById<Button>(R.id.start).setOnClickListener {
            val apiKey = key.text.toString().trim()
            if (apiKey.isBlank()) {
                status.text = "Add your Google Routes API key first."
                return@setOnClickListener
            }
            prefs.edit().putString("googleApiKey", apiKey).apply()
            val permissions = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) permissions.add(Manifest.permission.POST_NOTIFICATIONS)
            val missing = permissions.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
            if (missing.isNotEmpty()) {
                ActivityCompat.requestPermissions(this, missing.toTypedArray(), requestCode)
            } else {
                launchTracking(dest.text.toString(), mins.text.toString().toIntOrNull() ?: 20, apiKey)
                status.text = "Google traffic-aware tracking started. Keep the notification visible."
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
            val key = findViewById<EditText>(R.id.googleApiKey).text.toString().trim()
            launchTracking(dest, mins, key)
        }
    }
    private fun launchTracking(destination: String, minutes: Int, apiKey: String) {
        if (destination.isBlank() || minutes < 1 || apiKey.isBlank()) return
        val i = Intent(this, LocationTrackingService::class.java)
            .putExtra("destination", destination)
            .putExtra("alertMinutes", minutes)
            .putExtra("googleApiKey", apiKey)
        ContextCompat.startForegroundService(this, i)
    }
}