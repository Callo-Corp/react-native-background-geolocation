package com.callocorp.backgroundgeolocation

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.location.LocationRequest
import android.os.Build
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationCompat
import androidx.core.location.LocationManagerCompat
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReadableMap
import com.facebook.react.bridge.UiThreadUtil
import com.facebook.react.bridge.WritableMap
import com.facebook.react.modules.core.PermissionAwareActivity

class BackgroundGeolocationModule(reactContext: ReactApplicationContext) :
  NativeBackgroundGeolocationSpec(reactContext) {

  private val locationManager = reactContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
  private val mainHandler = Handler(Looper.getMainLooper())

  private var providerChangeReceiver: BroadcastReceiver? = null
  private var lastProviderEnabled: Boolean? = null

  override fun getName() = NAME

  override fun initialize() {
    super.initialize()

    LocationForegroundService.onLocation = { location ->
      emitOnLocation(writeLocation(location, Arguments.createMap()))
    }

    val receiver = object : BroadcastReceiver() {
      override fun onReceive(context: Context, intent: Intent) {
        val enabled = LocationManagerCompat.isLocationEnabled(locationManager)

        if (enabled == lastProviderEnabled) {
          return
        }

        lastProviderEnabled = enabled
        emitOnProviderChange(createProviderState(enabled))
      }
    }

    lastProviderEnabled = LocationManagerCompat.isLocationEnabled(locationManager)
    ContextCompat.registerReceiver(
      reactApplicationContext,
      receiver,
      IntentFilter(LocationManager.PROVIDERS_CHANGED_ACTION),
      ContextCompat.RECEIVER_NOT_EXPORTED
    )
    providerChangeReceiver = receiver
  }

  override fun invalidate() {
    val receiver = providerChangeReceiver

    if (receiver != null) {
      reactApplicationContext.unregisterReceiver(receiver)
      providerChangeReceiver = null
    }

    LocationForegroundService.onLocation = null
    reactApplicationContext.stopService(Intent(reactApplicationContext, LocationForegroundService::class.java))

    super.invalidate()
  }

  override fun requestPermission(promise: Promise) {
    if (hasLocationPermission(reactApplicationContext)) {
      promise.resolve(authorizationStatus(reactApplicationContext))

      return
    }

    val activity = reactApplicationContext.currentActivity

    if (activity !is PermissionAwareActivity) {
      promise.reject(E_NO_ACTIVITY, "Location permission can only be requested while the app is in the foreground")

      return
    }

    UiThreadUtil.runOnUiThread {
      activity.requestPermissions(LOCATION_PERMISSIONS, PERMISSION_REQUEST_CODE) { requestCode, _, _ ->
        if (requestCode != PERMISSION_REQUEST_CODE) {
          return@requestPermissions false
        }

        promise.resolve(authorizationStatus(reactApplicationContext))

        true
      }
    }
  }

  override fun getProviderState(promise: Promise) {
    promise.resolve(createProviderState(LocationManagerCompat.isLocationEnabled(locationManager)))
  }

  @SuppressLint("MissingPermission")
  override fun getCurrentPosition(options: ReadableMap, promise: Promise) {
    if (!options.hasKey("timeout") || !options.hasKey("enableHighAccuracy") || !options.hasKey("maximumAge")) {
      promise.reject(E_INVALID_ARGUMENT, "timeout, enableHighAccuracy and maximumAge are required")

      return
    }

    val timeoutMs = options.getDouble("timeout")
    val enableHighAccuracy = options.getBoolean("enableHighAccuracy")
    val maximumAgeMs = options.getDouble("maximumAge")

    if (!timeoutMs.isFinite() || timeoutMs < 1) {
      promise.reject(E_INVALID_ARGUMENT, "timeout must be a finite number of at least 1")

      return
    }

    if (maximumAgeMs.isNaN() || maximumAgeMs < 0) {
      promise.reject(E_INVALID_ARGUMENT, "maximumAge must not be negative")

      return
    }

    if (!hasLocationPermission(reactApplicationContext)) {
      promise.reject(E_PERMISSION_DENIED, "Location permission is not granted")

      return
    }

    if (!LocationManagerCompat.isLocationEnabled(locationManager)) {
      promise.reject(E_LOCATION_DISABLED, "Location services are disabled")

      return
    }

    val fineLocationGranted = ContextCompat.checkSelfPermission(
      reactApplicationContext,
      Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED

    val provider = selectLocationProvider(locationManager, enableHighAccuracy && fineLocationGranted)
    val cancellationSignal = CancellationSignal()
    var settled = false

    val timeout = Runnable {
      if (settled) {
        return@Runnable
      }

      settled = true
      cancellationSignal.cancel()
      promise.reject(E_TIMEOUT, "Location request timed out")
    }

    fun settleCurrentPosition(location: Location?) {
      if (settled) {
        return
      }

      settled = true
      mainHandler.removeCallbacks(timeout)

      if (location == null) {
        promise.reject(E_LOCATION_UNAVAILABLE, "Location is unavailable")

        return
      }

      promise.resolve(writeLocation(location, Arguments.createMap()))
    }

    mainHandler.post {
      try {
        val lastKnownLocation = locationManager.getLastKnownLocation(provider)

        if (lastKnownLocation != null && locationAgeMs(lastKnownLocation) <= maximumAgeMs) {
          settleCurrentPosition(lastKnownLocation)

          return@post
        }

        mainHandler.postDelayed(timeout, timeoutMs.toLong())

        val executor = ContextCompat.getMainExecutor(reactApplicationContext)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          val quality = if (enableHighAccuracy) {
            LocationRequest.QUALITY_HIGH_ACCURACY
          } else {
            LocationRequest.QUALITY_BALANCED_POWER_ACCURACY
          }

          val locationRequest = LocationRequest.Builder(0)
            .setQuality(quality)
            .setDurationMillis(timeoutMs.toLong())
            .build()

          locationManager.getCurrentLocation(provider, locationRequest, cancellationSignal, executor) { location ->
            settleCurrentPosition(location)
          }
        } else {
          LocationManagerCompat.getCurrentLocation(
            locationManager,
            provider,
            cancellationSignal,
            executor
          ) { location ->
            settleCurrentPosition(location)
          }
        }
      } catch (exception: IllegalArgumentException) {
        settleCurrentPosition(null)
      }
    }
  }

  override fun start(options: ReadableMap, promise: Promise) {
    val trackingOptions = try {
      TrackingOptions.fromReadableMap(options)
    } catch (exception: IllegalArgumentException) {
      promise.reject(E_INVALID_ARGUMENT, exception.message, exception)

      return
    }

    val intent = trackingOptions.writeTo(Intent(reactApplicationContext, LocationForegroundService::class.java))

    val serviceDeclared = reactApplicationContext.packageManager.resolveService(intent, 0) != null
    val foregroundServiceDeclared = Build.VERSION.SDK_INT < Build.VERSION_CODES.P ||
      ContextCompat.checkSelfPermission(reactApplicationContext, Manifest.permission.FOREGROUND_SERVICE) ==
      PackageManager.PERMISSION_GRANTED
    val foregroundServiceLocationDeclared = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
      ContextCompat.checkSelfPermission(reactApplicationContext, Manifest.permission.FOREGROUND_SERVICE_LOCATION) ==
      PackageManager.PERMISSION_GRANTED

    if (!serviceDeclared || !foregroundServiceDeclared || !foregroundServiceLocationDeclared) {
      promise.reject(
        E_START_FAILED,
        "AndroidManifest.xml must declare FOREGROUND_SERVICE, FOREGROUND_SERVICE_LOCATION and LocationForegroundService"
      )

      return
    }

    if (!hasLocationPermission(reactApplicationContext)) {
      promise.reject(E_PERMISSION_DENIED, "Location permission is not granted")

      return
    }

    try {
      ContextCompat.startForegroundService(reactApplicationContext, intent)
    } catch (exception: IllegalStateException) {
      promise.reject(E_START_FAILED, "Location tracking can only start while the app is in the foreground", exception)

      return
    }

    promise.resolve(null)
  }

  override fun stop(promise: Promise) {
    reactApplicationContext.stopService(Intent(reactApplicationContext, LocationForegroundService::class.java))

    promise.resolve(null)
  }

  private fun createProviderState(enabled: Boolean): WritableMap {
    val providerState = Arguments.createMap()

    providerState.putBoolean("enabled", enabled)
    providerState.putString("status", authorizationStatus(reactApplicationContext))

    return providerState
  }

  companion object {
    const val NAME = NativeBackgroundGeolocationSpec.NAME

    const val E_INVALID_ARGUMENT = "E_INVALID_ARGUMENT"
    const val E_NO_ACTIVITY = "E_NO_ACTIVITY"
    const val E_PERMISSION_DENIED = "E_PERMISSION_DENIED"
    const val E_LOCATION_DISABLED = "E_LOCATION_DISABLED"
    const val E_LOCATION_UNAVAILABLE = "E_LOCATION_UNAVAILABLE"
    const val E_TIMEOUT = "E_TIMEOUT"
    const val E_START_FAILED = "E_START_FAILED"

    private const val PERMISSION_REQUEST_CODE = 7302

    private val LOCATION_PERMISSIONS = arrayOf(
      Manifest.permission.ACCESS_FINE_LOCATION,
      Manifest.permission.ACCESS_COARSE_LOCATION
    )
  }
}

internal fun hasLocationPermission(context: Context): Boolean {
  val fineGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
    PackageManager.PERMISSION_GRANTED
  val coarseGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
    PackageManager.PERMISSION_GRANTED

  return fineGranted || coarseGranted
}

internal fun authorizationStatus(context: Context): String {
  if (!hasLocationPermission(context)) {
    return "denied"
  }

  if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
    return "always"
  }

  val backgroundGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) ==
    PackageManager.PERMISSION_GRANTED

  if (backgroundGranted) {
    return "always"
  }

  return "whenInUse"
}

internal fun selectLocationProvider(locationManager: LocationManager, preferGps: Boolean): String {
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && locationManager.hasProvider(LocationManager.FUSED_PROVIDER)) {
    return LocationManager.FUSED_PROVIDER
  }

  if (preferGps && locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
    return LocationManager.GPS_PROVIDER
  }

  return LocationManager.NETWORK_PROVIDER
}

internal fun locationAgeMs(location: Location): Long =
  SystemClock.elapsedRealtime() - LocationCompat.getElapsedRealtimeMillis(location)

internal fun writeLocation(location: Location, map: WritableMap): WritableMap {
  map.putDouble("latitude", location.latitude)
  map.putDouble("longitude", location.longitude)
  map.putDouble("accuracy", location.accuracy.toDouble())

  if (location.hasAltitude()) {
    map.putDouble("altitude", location.altitude)
  } else {
    map.putNull("altitude")
  }

  if (location.hasSpeed()) {
    map.putDouble("speed", location.speed.toDouble())
  } else {
    map.putNull("speed")
  }

  if (location.hasBearing()) {
    map.putDouble("heading", location.bearing.toDouble())
  } else {
    map.putNull("heading")
  }

  map.putDouble("timestamp", location.time.toDouble())
  map.putBoolean("mock", LocationCompat.isMock(location))

  return map
}
