package com.citywalk.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.amap.api.maps.MapsInitializer
import com.citywalk.app.domain.LocationFix
import com.citywalk.app.feature.record.RecordViewModel
import com.citywalk.app.navigation.FrontendRoot
import com.citywalk.app.service.TrackingService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    var liveFix by mutableStateOf<LocationFix?>(null)
        private set
    private val locationManager by lazy { getSystemService(LOCATION_SERVICE) as LocationManager }
    private val previewListener = LocationListener { location: Location ->
        liveFix = LocationFix(location.latitude, location.longitude, location.provider ?: "unknown",
            if (location.hasAccuracy()) location.accuracy else null,
            if (location.hasSpeed()) location.speed else null,
            if (location.hasAltitude()) location.altitude else null,
            location.time, System.currentTimeMillis(), location.elapsedRealtimeNanos)
    }

    fun startLocationPreview() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return
        try {
            locationManager.removeUpdates(previewListener)
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER))
                locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 3_000L, 0f, previewListener)
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER))
                locationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 3_000L, 0f, previewListener)
        } catch (_: Exception) { liveFix = null }
    }

    override fun onResume() { super.onResume(); startLocationPreview() }
    override fun onPause() { locationManager.removeUpdates(previewListener); super.onPause() }
    private val vm by lazy {
        val repository = (application as CitywalkApp).recordingRepository
        ViewModelProvider(this, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = RecordViewModel(repository) as T
        })[RecordViewModel::class.java]
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (getSharedPreferences("map", 0).getBoolean("agreed", false)) {
            MapsInitializer.updatePrivacyShow(this, true, true)
            MapsInitializer.updatePrivacyAgree(this, true)
        }
        lifecycleScope.launch {
            val route = (application as CitywalkApp).recordingRepository.activeRoute.first()
            if (route?.recordingStatus == "recording" && !TrackingService.isRunning)
                ContextCompat.startForegroundService(this@MainActivity,
                    Intent(this@MainActivity, TrackingService::class.java).setAction(TrackingService.RECOVER))
        }
        setContent { FrontendRoot(vm) { action ->
            val intent = Intent(this, TrackingService::class.java).setAction(action)
            if (action == TrackingService.START || action == TrackingService.RESUME || action == TrackingService.RETRY || action == TrackingService.RECOVER)
                ContextCompat.startForegroundService(this, intent)
            else startService(intent)
        } }
    }
}

