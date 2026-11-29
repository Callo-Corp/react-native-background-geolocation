package com.callocorp.backgroundgeolocation

import android.content.Intent
import com.facebook.react.bridge.JavaOnlyMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TrackingOptionsTest {

  private fun createOptions(
    intervalMs: Double = 1000.0,
    distanceFilterMeters: Double = 5.0,
    channelName: String = "Location",
    title: String = "You are online"
  ) = JavaOnlyMap.of(
    "intervalMs",
    intervalMs,
    "distanceFilterMeters",
    distanceFilterMeters,
    "notification",
    JavaOnlyMap.of("channelName", channelName, "title", title, "text", "Sharing your location")
  )

  @Test
  fun parsesValidOptions() {
    val options = TrackingOptions.fromReadableMap(createOptions())

    assertEquals(
      TrackingOptions(
        intervalMs = 1000,
        distanceFilterMeters = 5f,
        notificationChannelName = "Location",
        notificationTitle = "You are online",
        notificationText = "Sharing your location"
      ),
      options
    )
  }

  @Test
  fun rejectsMissingFields() {
    assertThrows(IllegalArgumentException::class.java) {
      TrackingOptions.fromReadableMap(JavaOnlyMap.of("intervalMs", 1000.0))
    }
  }

  @Test
  fun rejectsIntervalBelowOneMillisecond() {
    assertThrows(IllegalArgumentException::class.java) {
      TrackingOptions.fromReadableMap(createOptions(intervalMs = 0.0))
    }
  }

  @Test
  fun rejectsNegativeDistanceFilter() {
    assertThrows(IllegalArgumentException::class.java) {
      TrackingOptions.fromReadableMap(createOptions(distanceFilterMeters = -1.0))
    }
  }

  @Test
  fun rejectsBlankNotificationTitle() {
    assertThrows(IllegalArgumentException::class.java) {
      TrackingOptions.fromReadableMap(createOptions(title = " "))
    }
  }

  @Test
  fun rejectsBlankNotificationChannelName() {
    assertThrows(IllegalArgumentException::class.java) {
      TrackingOptions.fromReadableMap(createOptions(channelName = ""))
    }
  }

  @Test
  fun survivesIntentRoundTrip() {
    val options = TrackingOptions.fromReadableMap(createOptions())

    val intent = options.writeTo(Intent())

    assertEquals(options, TrackingOptions.fromIntent(intent))
  }

  @Test
  fun returnsNullForIntentWithoutOptions() {
    assertNull(TrackingOptions.fromIntent(Intent()))
  }
}
