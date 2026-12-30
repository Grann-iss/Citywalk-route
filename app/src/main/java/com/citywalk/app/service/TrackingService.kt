package com.citywalk.app.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import com.citywalk.app.CitywalkApp
import com.citywalk.app.MainActivity
import com.citywalk.app.domain.LocationFix
import com.citywalk.app.feature.record.LOCATION_TIMEOUT_MS
import com.citywalk.app.feature.record.locationStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.collect
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class TrackingService : Service(), LocationListener {
    companion object {
        const val START = "com.citywalk.app.START"
        const val PAUSE = "com.citywalk.app.PAUSE"
        const val RESUME = "com.citywalk.app.RESUME"
        const val FINISH = "com.citywalk.app.FINISH"
        const val RETRY = "com.citywalk.app.RETRY"
        const val RECOVER = "com.citywalk.app.RECOVER"
        @Volatile var isRunning = false
            private set
        private const val CHANNEL = "tracking"
    }

    private val scope = CoroutineScope(Dispatchers.IO.limitedParallelism(1) + Job())
    private val repository by lazy { (application as CitywalkApp).recordingRepository }
    private val diagnostics by lazy { (application as CitywalkApp).diagnostics }
    private val accelerometer by lazy { (application as CitywalkApp).accelerometerCapture }
    private val manager by lazy { getSystemService(LOCATION_SERVICE) as LocationManager }
    private val power by lazy { getSystemService(POWER_SERVICE) as PowerManager }
    private var listening = false
    private val commandMutex = Mutex()
    private val retryQueued = AtomicBoolean(false)
    private val retryFirstCallback = AtomicBoolean(false)
    private val retryRecovered = AtomicBoolean(false)
    private val retryTimeoutLogged = AtomicBoolean(false)
    @Volatile private var retryStartedElapsed = 0L
    private var lastLocationStatusCode: String? = null
    private val callbackIds = AtomicLong(0)
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            diagnostics.event(if (intent?.action == Intent.ACTION_SCREEN_OFF) "screen_off" else "screen_on",
                detail = "interactive=${power.isInteractive}")
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        diagnostics.event("service_created")
        scope.launch {
            repository.activeRoute.collectLatest { route ->
                if(route != null) repository.liveTrack(route.id).collect { result ->
                    diagnostics.event("live_filter_updated", detail = "version=${result.version};points=${result.edges.size};meters=${result.distanceMeters};transfers=${result.displayTransfers.size};lastReason=${result.edges.lastOrNull()?.reason}")
                }
            }
        }
        registerReceiver(screenReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON)
        })
        scope.launch {
            while (isActive) {
                delay(30_000)
                diagnostics.event("heartbeat", detail = "listening=$listening;interactive=${power.isInteractive}")
                try {
                    repository.locationSnapshot()?.let { (route, points) ->
                        if (route.recordingStatus == "recording") {
                            val status = locationStatus(route, points, System.currentTimeMillis())
                            if (status.code != lastLocationStatusCode) {
                                diagnostics.event("location_status_changed", detail = status.code)
                                lastLocationStatusCode = status.code
                            }
                        }
                    }
                } catch (error: Exception) { diagnostics.event("location_status_error", detail = error.javaClass.simpleName) }
                val retryAge = (SystemClock.elapsedRealtimeNanos() - retryStartedElapsed) / 1_000_000
                if (retryStartedElapsed > 0 && !retryRecovered.get() &&
                    retryAge > LOCATION_TIMEOUT_MS && retryTimeoutLogged.compareAndSet(false, true))
                    diagnostics.event("retry_timeout", detail = "no_new_accepted_gps_point")
            }
        }
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(
            NotificationChannel(CHANNEL, "实走轨迹记录", NotificationManager.IMPORTANCE_LOW))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        diagnostics.event("service_command", detail = action ?: "system_restart")
        if (action == RETRY && !retryQueued.compareAndSet(false, true)) {
            diagnostics.event("retry_ignored", detail = "already_queued")
            return START_STICKY
        }
        if (action == START || action == RESUME || action == RETRY || action == RECOVER || action == null) foreground()
        scope.launch {
            try { commandMutex.withLock {
                if (action != START) repository.activeRouteId()?.let(diagnostics::attach)
                when (action) {
                    START -> {
                        val routeId = repository.start()
                        if (routeId != null) { diagnostics.attach(routeId); diagnostics.event("recording_started"); accelerometer.start(routeId); listen() }
                        else repository.setError("已有未结束的记录")
                    }
                    RESUME -> if (repository.resume()) { diagnostics.event("recording_resumed"); repository.activeRouteId()?.let { accelerometer.start(it) }; listen() }
                    PAUSE -> { accelerometer.stop(); unlisten(); repository.pause(); diagnostics.event("recording_paused"); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
                    FINISH -> { accelerometer.stop(); unlisten(); repository.finish(); diagnostics.event("recording_finished"); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
                    RETRY -> {
                        if (!repository.isRecording()) {
                            diagnostics.event("retry_failed", detail = "route_not_recording")
                            stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
                        } else {
                            diagnostics.event("retry_started")
                            unlisten()
                            diagnostics.event("retry_listener_removed")
                            retryStartedElapsed = SystemClock.elapsedRealtimeNanos()
                            retryFirstCallback.set(false)
                            retryRecovered.set(false)
                            retryTimeoutLogged.set(false)
                            if (listen()) diagnostics.event("retry_listener_registered")
                            else {
                                retryStartedElapsed = 0L
                                diagnostics.event("retry_failed", detail = "registration_failed")
                            }
                        }
                    }
                    RECOVER -> if (!listening && repository.recover()) { diagnostics.event("recording_recovered"); repository.activeRouteId()?.let { accelerometer.start(it, forceNewEpoch = true) }; listen() }
                    else -> if (repository.recover()) { diagnostics.event("recording_recovered"); repository.activeRouteId()?.let { accelerometer.start(it, forceNewEpoch = true) }; listen() } else stopSelf()
                }
            } } catch (error: Exception) {
                diagnostics.event("service_error", detail = error.javaClass.simpleName)
                if (action == RETRY) diagnostics.event("retry_failed", detail = error.javaClass.simpleName)
                repository.setError("记录服务出错：${error.javaClass.simpleName}")
                accelerometer.stop()
                unlisten()
            } finally {
                if (action == RETRY) retryQueued.set(false)
            }
        }
        return START_STICKY
    }

    private fun foreground() {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("走一段 · 正在记录轨迹")
            .setContentText("轨迹保存在本机，点按返回记录页")
            .setContentIntent(open).setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        else startForeground(1, notification)
        diagnostics.event("foreground_started")
    }

    private suspend fun listen(): Boolean {
        if (listening) return true
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            diagnostics.event("listener_not_registered", detail = "fine_permission_missing")
            repository.setError("精确位置权限已关闭，请授权后重试"); return false
        }
        try {
            val gps = manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
            val network = manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            if (gps) { manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 5_000L, 0f, this, Looper.getMainLooper()); diagnostics.event("listener_registered", provider = "gps") }
            if (network) { manager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 5_000L, 0f, this, Looper.getMainLooper()); diagnostics.event("listener_registered", provider = "network") }
            listening = gps || network
            if (!listening) { diagnostics.event("listener_not_registered", detail = "providers_disabled"); repository.setError("系统定位已关闭，请开启后重试") }
            return listening
        } catch (error: Exception) {
            runCatching { manager.removeUpdates(this) }
            listening = false
            diagnostics.event("listener_error", detail = error.javaClass.simpleName)
            repository.setError("定位启动失败：${error.javaClass.simpleName}")
            return false
        }
    }

    private fun unlisten() {
        if (listening) { manager.removeUpdates(this); diagnostics.event("listener_removed", detail = "gps,network") }
        listening = false
    }

    override fun onLocationChanged(location: Location) {
        val callbackElapsed = SystemClock.elapsedRealtimeNanos()
        val fix = LocationFix(location.latitude, location.longitude, location.provider ?: "unknown",
            if (location.hasAccuracy()) location.accuracy else null,
            if (location.hasSpeed()) location.speed else null,
            if (location.hasAltitude()) location.altitude else null,
            location.time, System.currentTimeMillis(), location.elapsedRealtimeNanos,
            callbackElapsed, if (location.hasSpeedAccuracy()) location.speedAccuracyMetersPerSecond else null,
            accelerometer.currentEpochId)
        val callbackId = callbackIds.incrementAndGet()
        val retryStart = retryStartedElapsed
        if (retryStart > 0 && callbackElapsed >= retryStart && retryFirstCallback.compareAndSet(false, true))
            diagnostics.event("retry_first_callback", provider = fix.source, callbackId = callbackId)
        diagnostics.event("location_callback", provider = fix.source, accuracy = fix.accuracyMeters,
            callbackId = callbackId, detail = "fixTime=${fix.recordedAt}")
        scope.launch {
            try {
                val result = repository.record(fix)
                diagnostics.event(if (result.saved) "room_write_ok" else "room_write_skipped", callbackId = callbackId)
                result.newSegmentReason?.let { reason ->
                    diagnostics.event("track_segment_started", callbackId = callbackId, detail = reason)
                }
                result.elapsedRegressionNs?.let { delta ->
                    diagnostics.event("gps_elapsed_timestamp_regressed", provider = fix.source,
                        callbackId = callbackId, detail = "deltaNs=$delta;epoch=${fix.captureEpochId};previousSequence=${result.previousRawSequence};previousSource=${result.previousRawSource};fixElapsedNs=${fix.elapsedRealtimeNanos};receivedElapsedNs=${fix.receivedElapsedNanos};accepted=${result.accepted}")
                }
                result.duplicateOfSequence?.let { duplicate ->
                    diagnostics.event("gps_duplicate_elapsed_fix", provider = fix.source,
                        callbackId = callbackId, detail = "epoch=${fix.captureEpochId};duplicateOfSequence=$duplicate;sameCoordinate=${result.duplicateSameCoordinate};fixElapsedNs=${fix.elapsedRealtimeNanos};accepted=${result.accepted}")
                }
                if (result.saved && result.accepted && retryStart > 0 &&
                    callbackElapsed >= retryStart && fix.elapsedRealtimeNanos >= retryStart &&
                    retryRecovered.compareAndSet(false, true)) {
                    diagnostics.event("retry_recovered", provider = fix.source, callbackId = callbackId)
                    retryStartedElapsed = 0L
                }
            } catch (error: Exception) {
                diagnostics.event("room_write_failed", callbackId = callbackId, detail = error.javaClass.simpleName)
                if (retryStart > 0 && !retryRecovered.get())
                    diagnostics.event("retry_failed", callbackId = callbackId, detail = "room_write_${error.javaClass.simpleName}")
                repository.setError("轨迹写入失败：${error.javaClass.simpleName}")
            }
        }
    }

    override fun onProviderDisabled(provider: String) {
        diagnostics.event("provider_disabled", provider = provider)
        scope.launch { repository.setError("定位来源已关闭：$provider") }
    }

    override fun onProviderEnabled(provider: String) {
        diagnostics.event("provider_enabled", provider = provider)
    }

    override fun onDestroy() {
        isRunning = false
        accelerometer.stop()
        unlisten()
        diagnostics.event("service_destroyed")
        diagnostics.detach()
        unregisterReceiver(screenReceiver)
        scope.cancel()
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
