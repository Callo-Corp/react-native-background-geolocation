package com.callocorp.backgroundgeolocation

import android.Manifest
import android.app.Application
import android.app.Notification
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class LocationForegroundServiceTest {

  private lateinit var application: Application
  private lateinit var locationManager: LocationManager

  private val receivedLocations = mutableListOf<Location>()

  private val trackingOptions = TrackingOptions(
    intervalMs = 1000,
    distanceFilterMeters = 0f,
    notificationChannelName = "Location",
    notificationTitle = "You are online",
    notificationText = "Sharing your location"
  )

  @Before
  fun setUp() {
    application = RuntimeEnvironment.getApplication()
    locationManager = application.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    shadowOf(locationManager).setLocationEnabled(true)
    shadowOf(locationManager).setProviderEnabled(LocationManager.GPS_PROVIDER, true)

    LocationForegroundService.onLocation = { location ->
      receivedLocations.add(location)
    }
  }

  @After
  fun tearDown() {
    LocationForegroundService.onLocation = null
  }

  private fun createIntent() = trackingOptions.writeTo(Intent(application, LocationForegroundService::class.java))

  private fun createLocation(): Location {
    val location = Location(LocationManager.GPS_PROVIDER)
    location.latitude = -23.55
    location.longitude = -46.63
    location.time = System.currentTimeMillis()

    return location
  }

  @Test
  fun runsInTheForegroundWithTheConfiguredNotification() {
    shadowOf(application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

    val service = Robolectric.buildService(LocationForegroundService::class.java, createIntent())
      .create()
      .startCommand(0, 1)
      .get()

    val notification = shadowOf(service).lastForegroundNotification

    assertEquals(LocationForegroundService.NOTIFICATION_ID, shadowOf(service).lastForegroundNotificationId)
    assertEquals("You are online", notification.extras.getString(Notification.EXTRA_TITLE))
    assertEquals("Sharing your location", notification.extras.getString(Notification.EXTRA_TEXT))
    assertEquals(LocationForegroundService.NOTIFICATION_CHANNEL_ID, notification.channelId)
    assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
  }

  @Test
  fun forwardsLocationUpdatesWhileRunning() {
    shadowOf(application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

    Robolectric.buildService(LocationForegroundService::class.java, createIntent())
      .create()
      .startCommand(0, 1)

    shadowOf(locationManager).simulateLocation(createLocation())
    shadowOf(Looper.getMainLooper()).idle()

    assertEquals(1, receivedLocations.size)
    assertEquals(-23.55, receivedLocations[0].latitude, 0.0)
  }

  @Test
  fun forwardsLocationUpdatesAfterLocationIsTurnedOn() {
    shadowOf(application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
    shadowOf(locationManager).setLocationEnabled(false)

    Robolectric.buildService(LocationForegroundService::class.java, createIntent())
      .create()
      .startCommand(0, 1)

    shadowOf(locationManager).setLocationEnabled(true)
    application.sendBroadcast(Intent(LocationManager.PROVIDERS_CHANGED_ACTION))
    shadowOf(Looper.getMainLooper()).idle()

    shadowOf(locationManager).simulateLocation(createLocation())
    shadowOf(Looper.getMainLooper()).idle()

    assertEquals(1, receivedLocations.size)
  }

  @Test
  fun stopsForwardingLocationUpdatesAfterDestroy() {
    shadowOf(application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

    Robolectric.buildService(LocationForegroundService::class.java, createIntent())
      .create()
      .startCommand(0, 1)
      .destroy()

    shadowOf(locationManager).simulateLocation(createLocation())
    shadowOf(Looper.getMainLooper()).idle()

    assertTrue(receivedLocations.isEmpty())
  }

  @Test
  fun stopsItselfWithoutLocationPermission() {
    val service = Robolectric.buildService(LocationForegroundService::class.java, createIntent())
      .create()
      .startCommand(0, 1)
      .get()

    assertTrue(shadowOf(service).isStoppedBySelf)
    assertNull(shadowOf(service).lastForegroundNotification)
  }

  @Test
  fun stopsItselfWithoutTrackingOptions() {
    shadowOf(application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

    val service = Robolectric.buildService(LocationForegroundService::class.java, Intent())
      .create()
      .startCommand(0, 1)
      .get()

    assertTrue(shadowOf(service).isStoppedBySelf)
    assertNull(shadowOf(service).lastForegroundNotification)
  }
}
