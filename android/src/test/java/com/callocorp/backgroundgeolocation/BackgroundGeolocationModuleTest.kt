package com.callocorp.backgroundgeolocation

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import com.facebook.react.bridge.JavaOnlyMap
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.modules.core.PermissionAwareActivity
import com.facebook.react.modules.core.PermissionListener
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

class PermissionRequestActivity :
  Activity(),
  PermissionAwareActivity {

  var requestedPermissions: Array<String>? = null
  var permissionListener: PermissionListener? = null
  var requestCode = 0

  override fun checkPermission(permission: String, pid: Int, uid: Int) = super.checkPermission(permission, pid, uid)

  override fun checkSelfPermission(permission: String) = super.checkSelfPermission(permission)

  override fun shouldShowRequestPermissionRationale(permission: String) = false

  override fun requestPermissions(permissions: Array<String>, requestCode: Int, listener: PermissionListener?) {
    requestedPermissions = permissions
    permissionListener = listener
    this.requestCode = requestCode
  }
}

@RunWith(RobolectricTestRunner::class)
class BackgroundGeolocationModuleTest {

  private lateinit var application: Application
  private lateinit var reactContext: ReactApplicationContext
  private lateinit var locationManager: LocationManager
  private lateinit var module: BackgroundGeolocationModule

  private val trackingOptions = JavaOnlyMap.of(
    "intervalMs",
    1000.0,
    "distanceFilterMeters",
    0.0,
    "notification",
    JavaOnlyMap.of("channelName", "Location", "title", "You are online", "text", "Sharing your location")
  )

  private fun createPositionOptions(
    timeout: Double = 1000.0,
    enableHighAccuracy: Boolean = true,
    maximumAge: Double = 0.0
  ) = JavaOnlyMap.of("timeout", timeout, "enableHighAccuracy", enableHighAccuracy, "maximumAge", maximumAge)

  private fun createFusedLocation(): Location {
    val location = Location(LocationManager.FUSED_PROVIDER)
    location.latitude = -23.55
    location.longitude = -46.63
    location.accuracy = 4.5f
    location.time = 1764400000000
    location.elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()

    return location
  }

  private fun declareTracking() {
    shadowOf(application.packageManager).addServiceIfNotPresent(
      ComponentName(application, LocationForegroundService::class.java)
    )
    shadowOf(application).grantPermissions(
      Manifest.permission.FOREGROUND_SERVICE,
      Manifest.permission.FOREGROUND_SERVICE_LOCATION
    )
  }

  @Before
  @Suppress("DEPRECATION")
  fun setUp() {
    application = RuntimeEnvironment.getApplication()
    reactContext = com.facebook.react.bridge.BridgeReactContext(application)
    locationManager = application.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    module = BackgroundGeolocationModule(reactContext)

    shadowOf(locationManager).setLocationEnabled(true)
  }

  @Test
  fun usesTheCodegenModuleName() {
    assertEquals("NativeBackgroundGeolocation", module.name)
  }

  @Test
  fun resolvesWhenInUseWhenForegroundPermissionIsGranted() {
    shadowOf(application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

    val promise = TestPromise()
    module.requestPermission(promise)

    assertEquals("whenInUse", promise.value)
  }

  @Test
  fun resolvesAlwaysWhenBackgroundPermissionIsGranted() {
    shadowOf(application).grantPermissions(
      Manifest.permission.ACCESS_COARSE_LOCATION,
      Manifest.permission.ACCESS_BACKGROUND_LOCATION
    )

    val promise = TestPromise()
    module.requestPermission(promise)

    assertEquals("always", promise.value)
  }

  @Test
  @Config(sdk = [28])
  fun resolvesAlwaysBeforeAndroidTenWhenForegroundPermissionIsGranted() {
    shadowOf(application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

    val promise = TestPromise()
    module.requestPermission(promise)

    assertEquals("always", promise.value)
  }

  @Test
  fun rejectsPermissionRequestWithoutActivity() {
    val promise = TestPromise()
    module.requestPermission(promise)

    assertEquals(BackgroundGeolocationModule.E_NO_ACTIVITY, promise.rejectionCode)
  }

  @Test
  fun requestsFineAndCoarsePermissionsFromTheActivity() {
    val activity = Robolectric.buildActivity(PermissionRequestActivity::class.java).setup().get()
    reactContext.onHostResume(activity)

    val promise = TestPromise()
    module.requestPermission(promise)
    shadowOf(Looper.getMainLooper()).idle()

    assertEquals(
      listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
      activity.requestedPermissions?.toList()
    )
    assertFalse(promise.resolved)

    shadowOf(application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
    val handled = activity.permissionListener?.onRequestPermissionsResult(
      activity.requestCode,
      activity.requestedPermissions ?: arrayOf(),
      intArrayOf(0, 0)
    )

    assertEquals(true, handled)
    assertEquals("whenInUse", promise.value)
  }

  @Test
  fun resolvesDeniedWhenThePermissionRequestIsDenied() {
    val activity = Robolectric.buildActivity(PermissionRequestActivity::class.java).setup().get()
    reactContext.onHostResume(activity)

    val promise = TestPromise()
    module.requestPermission(promise)
    shadowOf(Looper.getMainLooper()).idle()

    activity.permissionListener?.onRequestPermissionsResult(
      activity.requestCode,
      activity.requestedPermissions ?: arrayOf(),
      intArrayOf(-1, -1)
    )

    assertEquals("denied", promise.value)
  }

  @Test
  fun ignoresPermissionResultsFromOtherRequests() {
    val activity = Robolectric.buildActivity(PermissionRequestActivity::class.java).setup().get()
    reactContext.onHostResume(activity)

    val promise = TestPromise()
    module.requestPermission(promise)
    shadowOf(Looper.getMainLooper()).idle()

    val handled = activity.permissionListener?.onRequestPermissionsResult(1, arrayOf(), intArrayOf())

    assertEquals(false, handled)
    assertFalse(promise.resolved)
  }

  @Test
  fun rejectsCurrentPositionWithMissingOptions() {
    shadowOf(application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

    val promise = TestPromise()
    module.getCurrentPosition(JavaOnlyMap.of("timeout", 1000.0), promise)

    assertEquals(BackgroundGeolocationModule.E_INVALID_ARGUMENT, promise.rejectionCode)
  }

  @Test
  fun rejectsCurrentPositionWithInvalidTimeout() {
    shadowOf(application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

    for (timeout in listOf(0.0, Double.NaN, Double.POSITIVE_INFINITY)) {
      val promise = TestPromise()
      module.getCurrentPosition(createPositionOptions(timeout = timeout), promise)

      assertEquals(BackgroundGeolocationModule.E_INVALID_ARGUMENT, promise.rejectionCode)
    }
  }

  @Test
  fun rejectsCurrentPositionWithInvalidMaximumAge() {
    shadowOf(application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

    for (maximumAge in listOf(-1.0, Double.NaN)) {
      val promise = TestPromise()
      module.getCurrentPosition(createPositionOptions(maximumAge = maximumAge), promise)

      assertEquals(BackgroundGeolocationModule.E_INVALID_ARGUMENT, promise.rejectionCode)
    }
  }

  @Test
  fun rejectsCurrentPositionWithoutPermission() {
    val promise = TestPromise()
    module.getCurrentPosition(createPositionOptions(), promise)

    assertEquals(BackgroundGeolocationModule.E_PERMISSION_DENIED, promise.rejectionCode)
  }

  @Test
  fun rejectsCurrentPositionWhenLocationIsDisabled() {
    shadowOf(application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
    shadowOf(locationManager).setLocationEnabled(false)

    val promise = TestPromise()
    module.getCurrentPosition(createPositionOptions(), promise)

    assertEquals(BackgroundGeolocationModule.E_LOCATION_DISABLED, promise.rejectionCode)
  }

  @Test
  fun rejectsCurrentPositionWhenNoFixArrivesBeforeTheTimeout() {
    shadowOf(application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

    val promise = TestPromise()
    module.getCurrentPosition(createPositionOptions(), promise)
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))

    assertEquals(BackgroundGeolocationModule.E_TIMEOUT, promise.rejectionCode)
    assertFalse(promise.resolved)
  }

  @Test
  fun ignoresACachedLocationOlderThanTheMaximumAge() {
    shadowOf(application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
    shadowOf(locationManager).setProviderEnabled(LocationManager.FUSED_PROVIDER, true)
    shadowOf(locationManager).simulateLocation(createFusedLocation())
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(20))

    val promise = TestPromise()
    module.getCurrentPosition(createPositionOptions(maximumAge = 10000.0), promise)
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))

    assertFalse(promise.resolved)
    assertEquals(BackgroundGeolocationModule.E_TIMEOUT, promise.rejectionCode)
  }

  @Test
  fun rejectsStartWithInvalidOptions() {
    shadowOf(application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

    val promise = TestPromise()
    module.start(JavaOnlyMap.of("intervalMs", 1000.0), promise)

    assertEquals(BackgroundGeolocationModule.E_INVALID_ARGUMENT, promise.rejectionCode)
    assertNull(shadowOf(application).nextStartedService)
  }

  @Test
  fun rejectsStartWhenTheServiceIsNotDeclared() {
    shadowOf(application).grantPermissions(
      Manifest.permission.ACCESS_FINE_LOCATION,
      Manifest.permission.FOREGROUND_SERVICE,
      Manifest.permission.FOREGROUND_SERVICE_LOCATION
    )

    val promise = TestPromise()
    module.start(trackingOptions, promise)

    assertEquals(BackgroundGeolocationModule.E_START_FAILED, promise.rejectionCode)
    assertNull(shadowOf(application).nextStartedService)
  }

  @Test
  fun rejectsStartWhenTheForegroundServicePermissionsAreNotDeclared() {
    shadowOf(application.packageManager).addServiceIfNotPresent(
      ComponentName(application, LocationForegroundService::class.java)
    )
    shadowOf(application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

    val promise = TestPromise()
    module.start(trackingOptions, promise)

    assertEquals(BackgroundGeolocationModule.E_START_FAILED, promise.rejectionCode)
    assertNull(shadowOf(application).nextStartedService)
  }

  @Test
  @Config(sdk = [33])
  fun startsWithoutTheForegroundServiceLocationPermissionBeforeAndroidFourteen() {
    shadowOf(application.packageManager).addServiceIfNotPresent(
      ComponentName(application, LocationForegroundService::class.java)
    )
    shadowOf(application).grantPermissions(
      Manifest.permission.ACCESS_FINE_LOCATION,
      Manifest.permission.FOREGROUND_SERVICE
    )

    val promise = TestPromise()
    module.start(trackingOptions, promise)

    assertTrue(promise.resolved)
  }

  @Test
  fun rejectsStartWithoutPermission() {
    declareTracking()

    val promise = TestPromise()
    module.start(trackingOptions, promise)

    assertEquals(BackgroundGeolocationModule.E_PERMISSION_DENIED, promise.rejectionCode)
    assertNull(shadowOf(application).nextStartedService)
  }

  @Test
  fun startsTheForegroundServiceWithTheTrackingOptions() {
    declareTracking()
    shadowOf(application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

    val promise = TestPromise()
    module.start(trackingOptions, promise)

    val startedService = shadowOf(application).nextStartedService

    assertTrue(promise.resolved)
    assertEquals(LocationForegroundService::class.java.name, startedService.component?.className)
    assertEquals(TrackingOptions.fromReadableMap(trackingOptions), TrackingOptions.fromIntent(startedService))
  }

  @Test
  fun stopsTheForegroundService() {
    val promise = TestPromise()
    module.stop(promise)

    assertTrue(promise.resolved)
    assertEquals(
      LocationForegroundService::class.java.name,
      shadowOf(application).nextStoppedService.component?.className
    )
  }

  @Test
  fun writesEveryLocationField() {
    val location = Location(LocationManager.GPS_PROVIDER)
    location.latitude = -23.55
    location.longitude = -46.63
    location.accuracy = 4.5f
    location.altitude = 760.0
    location.speed = 12.5f
    location.bearing = 90f
    location.time = 1764400000000
    location.isMock = true

    val map = writeLocation(location, JavaOnlyMap())

    assertEquals(-23.55, map.getDouble("latitude"), 0.0)
    assertEquals(-46.63, map.getDouble("longitude"), 0.0)
    assertEquals(4.5, map.getDouble("accuracy"), 0.0)
    assertEquals(760.0, map.getDouble("altitude"), 0.0)
    assertEquals(12.5, map.getDouble("speed"), 0.0)
    assertEquals(90.0, map.getDouble("heading"), 0.0)
    assertEquals(1764400000000.0, map.getDouble("timestamp"), 0.0)
    assertTrue(map.getBoolean("mock"))
  }

  @Test
  fun writesNullForMissingOptionalFields() {
    val location = Location(LocationManager.GPS_PROVIDER)
    location.latitude = -23.55
    location.longitude = -46.63

    val map = writeLocation(location, JavaOnlyMap())

    assertTrue(map.isNull("altitude"))
    assertTrue(map.isNull("speed"))
    assertTrue(map.isNull("heading"))
    assertFalse(map.getBoolean("mock"))
  }

  @Test
  fun selectsTheFusedProviderWhenAvailable() {
    shadowOf(locationManager).setProviderEnabled(LocationManager.FUSED_PROVIDER, true)

    assertEquals(LocationManager.FUSED_PROVIDER, selectLocationProvider(locationManager, preferGps = false))
  }

  @Test
  @Config(sdk = [28])
  fun selectsGpsBeforeAndroidTwelveWhenPreferred() {
    shadowOf(locationManager).setProviderEnabled(LocationManager.GPS_PROVIDER, true)

    assertEquals(LocationManager.GPS_PROVIDER, selectLocationProvider(locationManager, preferGps = true))
  }

  @Test
  @Config(sdk = [28])
  fun selectsNetworkBeforeAndroidTwelveWhenGpsIsNotPreferred() {
    shadowOf(locationManager).setProviderEnabled(LocationManager.GPS_PROVIDER, true)

    assertEquals(LocationManager.NETWORK_PROVIDER, selectLocationProvider(locationManager, preferGps = false))
  }

  @Test
  @Config(sdk = [28])
  fun selectsNetworkWhenGpsIsDisabledBeforeAndroidTwelve() {
    shadowOf(locationManager).setProviderEnabled(LocationManager.GPS_PROVIDER, false)

    assertEquals(LocationManager.NETWORK_PROVIDER, selectLocationProvider(locationManager, preferGps = true))
  }
}
