package com.callocorp.backgroundgeolocation

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat

class LocationForegroundService : Service() {

  private lateinit var locationManager: LocationManager

  private var locationRequest: LocationRequestCompat? = null
  private var locationEnabled = false

  private val locationListener = LocationListenerCompat { location ->
    onLocation?.invoke(location)
  }

  private val providerChangeReceiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
      val enabled = LocationManagerCompat.isLocationEnabled(locationManager)

      if (enabled == locationEnabled) {
        return
      }

      locationEnabled = enabled

      if (enabled) {
        requestLocationUpdates()
      }
    }
  }

  override fun onCreate() {
    super.onCreate()

    locationManager = getSystemService(LOCATION_SERVICE) as LocationManager
    locationEnabled = LocationManagerCompat.isLocationEnabled(locationManager)

    ContextCompat.registerReceiver(
      this,
      providerChangeReceiver,
      IntentFilter(LocationManager.PROVIDERS_CHANGED_ACTION),
      ContextCompat.RECEIVER_NOT_EXPORTED
    )
  }

  override fun onBind(intent: Intent?): IBinder? = null

  @SuppressLint("MissingPermission")
  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val options = intent?.let { TrackingOptions.fromIntent(it) }

    if (options == null || !hasLocationPermission(this)) {
      stopSelf()

      return START_NOT_STICKY
    }

    try {
      ServiceCompat.startForeground(this, NOTIFICATION_ID, createNotification(options), foregroundServiceType())
    } catch (exception: IllegalStateException) {
      stopSelf()

      return START_NOT_STICKY
    } catch (exception: SecurityException) {
      stopSelf()

      return START_NOT_STICKY
    }

    locationRequest = LocationRequestCompat.Builder(options.intervalMs)
      .setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY)
      .setMinUpdateIntervalMillis(options.intervalMs)
      .setMinUpdateDistanceMeters(options.distanceFilterMeters)
      .build()

    requestLocationUpdates()

    return START_NOT_STICKY
  }

  @SuppressLint("MissingPermission")
  override fun onDestroy() {
    unregisterReceiver(providerChangeReceiver)
    LocationManagerCompat.removeUpdates(locationManager, locationListener)

    super.onDestroy()
  }

  @SuppressLint("MissingPermission")
  private fun requestLocationUpdates() {
    val request = locationRequest

    if (request == null) {
      return
    }

    LocationManagerCompat.removeUpdates(locationManager, locationListener)
    LocationManagerCompat.requestLocationUpdates(
      locationManager,
      selectLocationProvider(locationManager, preferGps = true),
      request,
      ContextCompat.getMainExecutor(this),
      locationListener
    )
  }

  private fun createNotification(options: TrackingOptions): Notification {
    val channel = NotificationChannelCompat.Builder(NOTIFICATION_CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
      .setName(options.notificationChannelName)
      .setShowBadge(false)
      .build()

    NotificationManagerCompat.from(this).createNotificationChannel(channel)

    val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
    val contentIntent = launchIntent?.let {
      PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
      .setContentTitle(options.notificationTitle)
      .setContentText(options.notificationText)
      .setSmallIcon(applicationInfo.icon)
      .setContentIntent(contentIntent)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setCategory(NotificationCompat.CATEGORY_SERVICE)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
      .build()
  }

  private fun foregroundServiceType(): Int {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      return ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
    }

    return 0
  }

  companion object {
    const val NOTIFICATION_ID = 7301
    const val NOTIFICATION_CHANNEL_ID = "background_geolocation"

    @Volatile
    var onLocation: ((Location) -> Unit)? = null
  }
}
