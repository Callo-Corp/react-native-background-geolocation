# TODO

## Improve the API for foreground location requests

- [ ] Support apps that only need single foreground location requests.
- [ ] Adapt `getCurrentPosition` on both Android and iOS to accept timeout,
      accuracy, and maximum cached location age options, supporting configurations
      such as:
      `{ timeout: 15000, enableHighAccuracy: true, maximumAge: 10000 }`.
- [ ] Preserve compatibility with `getCurrentPosition(timeoutMs)` and existing
      tracking functionality.
- [ ] Keep single location requests independent of `start()`, without starting
      a tracking service, displaying a notification, or requiring background
      location access.
- [ ] Document the Promise-based API in the README, including how to read
      `latitude` and `longitude` directly from the returned object, handle errors,
      and explicitly call `requestPermission()` to obtain foreground access on
      Android and iOS.
- [ ] Validate the options and single location requests on Android and iOS,
      including denied access, unavailable location, and timeout handling.

## Move platform configuration to consuming apps

- [ ] Remove the `ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION`,
      `FOREGROUND_SERVICE`, and `FOREGROUND_SERVICE_LOCATION` permission
      declarations and the `LocationForegroundService` service declaration from
      the library's `android/src/main/AndroidManifest.xml`.
- [ ] Update the README to explicitly state that each app importing the library
      must add the declarations required by the features it uses to its own
      `AndroidManifest.xml`; importing the library will not configure them.
- [ ] Include complete manifest examples in the README for both use cases:
      single location requests with location permissions, and tracking with the
      additional foreground service permissions and the
      `com.callocorp.backgroundgeolocation.LocationForegroundService` service
      declaration, preserving `android:exported="false"`,
      `android:foregroundServiceType="location"`, and
      `android:stopWithTask="true"`.
- [ ] Distinguish manifest declarations from runtime permission requests in the
      README, including the existing notification guidance for apps using
      tracking on Android 13 and later.
- [ ] Review the iOS implementation and package configuration to ensure that
      single foreground location requests require neither the background
      location mode nor background location authorization. Keep background
      tracking requirements scoped to `start()`.
- [ ] Document the required iOS configuration in the README with separate
      `Info.plist` examples: `NSLocationWhenInUseUsageDescription` for foreground
      location access, and `UIBackgroundModes` containing `location` additionally
      for apps using background tracking. Make clear that consuming apps must
      provide these entries themselves.
- [ ] Update the example and E2E apps with the required declarations and validate
      integration with configuration provided by the consuming app.
