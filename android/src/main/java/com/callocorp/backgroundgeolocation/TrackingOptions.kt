package com.callocorp.backgroundgeolocation

import android.content.Intent
import com.facebook.react.bridge.ReadableMap

internal data class TrackingOptions(
  val intervalMs: Long,
  val distanceFilterMeters: Float,
  val notificationChannelName: String,
  val notificationTitle: String,
  val notificationText: String
) {

  fun writeTo(intent: Intent): Intent = intent
    .putExtra(EXTRA_INTERVAL_MS, intervalMs)
    .putExtra(EXTRA_DISTANCE_FILTER_METERS, distanceFilterMeters)
    .putExtra(EXTRA_NOTIFICATION_CHANNEL_NAME, notificationChannelName)
    .putExtra(EXTRA_NOTIFICATION_TITLE, notificationTitle)
    .putExtra(EXTRA_NOTIFICATION_TEXT, notificationText)

  companion object {
    private const val EXTRA_INTERVAL_MS = "intervalMs"
    private const val EXTRA_DISTANCE_FILTER_METERS = "distanceFilterMeters"
    private const val EXTRA_NOTIFICATION_CHANNEL_NAME = "notificationChannelName"
    private const val EXTRA_NOTIFICATION_TITLE = "notificationTitle"
    private const val EXTRA_NOTIFICATION_TEXT = "notificationText"

    fun fromReadableMap(options: ReadableMap): TrackingOptions {
      require(
        options.hasKey("intervalMs") && options.hasKey("distanceFilterMeters") && options.hasKey("notification")
      ) {
        "intervalMs, distanceFilterMeters and notification are required"
      }

      val intervalMs = options.getDouble("intervalMs")
      val distanceFilterMeters = options.getDouble("distanceFilterMeters")
      val notification = requireNotNull(options.getMap("notification")) {
        "notification is required"
      }

      require(intervalMs >= 1) {
        "intervalMs must be at least 1"
      }

      require(distanceFilterMeters >= 0) {
        "distanceFilterMeters must not be negative"
      }

      val channelName = notification.getString("channelName").orEmpty()
      val title = notification.getString("title").orEmpty()
      val text = notification.getString("text").orEmpty()

      require(channelName.isNotBlank() && title.isNotBlank()) {
        "notification channelName and title must not be blank"
      }

      return TrackingOptions(
        intervalMs = intervalMs.toLong(),
        distanceFilterMeters = distanceFilterMeters.toFloat(),
        notificationChannelName = channelName,
        notificationTitle = title,
        notificationText = text
      )
    }

    fun fromIntent(intent: Intent): TrackingOptions? {
      val channelName = intent.getStringExtra(EXTRA_NOTIFICATION_CHANNEL_NAME)
      val title = intent.getStringExtra(EXTRA_NOTIFICATION_TITLE)
      val text = intent.getStringExtra(EXTRA_NOTIFICATION_TEXT)

      if (!intent.hasExtra(EXTRA_INTERVAL_MS) || channelName == null || title == null || text == null) {
        return null
      }

      return TrackingOptions(
        intervalMs = intent.getLongExtra(EXTRA_INTERVAL_MS, 0),
        distanceFilterMeters = intent.getFloatExtra(EXTRA_DISTANCE_FILTER_METERS, 0f),
        notificationChannelName = channelName,
        notificationTitle = title,
        notificationText = text
      )
    }
  }
}
