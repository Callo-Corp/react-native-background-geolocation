# @callo-corp/react-native-background-geolocation

Native background geolocation for React Native. Built as a TurboModule
(New Architecture) with **Kotlin** on Android and **Swift** on iOS, following
the official React Native documentation. It has no third-party native
dependencies and needs no license key.

Location keeps flowing while the app is in the background. Tracking stops when
the app is terminated, so a backend that relies on these updates should treat a
stale location as offline.

## Installation

```sh
# npm
npm install github:Callo-Corp/react-native-background-geolocation#v1.0.0

# yarn
yarn add github:Callo-Corp/react-native-background-geolocation#v1.0.0

# pnpm
pnpm add github:Callo-Corp/react-native-background-geolocation#v1.0.0
```

The package is built on install by its `prepare` script. pnpm 10 only runs
build scripts of dependencies listed in `onlyBuiltDependencies`, so with pnpm
add it to your `package.json`:

```json
"pnpm": {
  "onlyBuiltDependencies": ["@callo-corp/react-native-background-geolocation"]
}
```

Then install the pods:

```sh
cd ios && bundle exec pod install
```

The module is autolinked on both platforms.

### Android

Importing the library does not add anything to the app manifest. Each app must
declare, in its own `android/app/src/main/AndroidManifest.xml`, what the features
it uses need.

Single location requests (`requestPermission` and `getCurrentPosition`) only
need the location permissions:

```xml
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
  <uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
  <uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />

  <application>
    <!-- ... -->
  </application>
</manifest>
```

Tracking (`start`) also needs the foreground service permissions and the
service declaration:

```xml
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
  <uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
  <uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
  <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
  <uses-permission android:name="android.permission.FOREGROUND_SERVICE_LOCATION" />
  <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />

  <application>
    <!-- ... -->
    <service
      android:name="com.callocorp.backgroundgeolocation.LocationForegroundService"
      android:exported="false"
      android:foregroundServiceType="location"
      android:stopWithTask="true" />
  </application>
</manifest>
```

Tracking runs inside that service, which shows an ongoing notification and stops
when the app task is removed. `start` rejects with `E_START_FAILED` when the
service, `FOREGROUND_SERVICE` or, on Android 14 and newer,
`FOREGROUND_SERVICE_LOCATION` is not declared.

Declaring a permission in the manifest does not grant it. `ACCESS_FINE_LOCATION`
and `ACCESS_COARSE_LOCATION` are runtime permissions that the app requests with
`requestPermission()`; it resolves `"denied"` when they are missing from the
manifest. `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_LOCATION` are granted at
install time once declared. On Android 13 and newer, `POST_NOTIFICATIONS` is a
runtime permission too: the library never requests it, so an app that tracks
must request it itself for the tracking notification to be visible.

### iOS

Importing the library does not add anything to `Info.plist` either. Each app
must provide the entries for the features it uses.

Single location requests only need the when in use usage description:

```xml
<key>NSLocationWhenInUseUsageDescription</key>
<string>Explain why the app uses the location.</string>
```

Tracking also needs the `location` background mode:

```xml
<key>NSLocationWhenInUseUsageDescription</key>
<string>Explain why the app uses the location.</string>
<key>UIBackgroundModes</key>
<array>
  <string>location</string>
</array>
```

Neither `requestPermission` nor `getCurrentPosition` needs the background mode
or background (always) authorization. `start` rejects with `E_START_FAILED` when
the `location` background mode is missing.

## Usage

### Single location requests

`getCurrentPosition` resolves one `Location` and is independent of `start()`: it
does not start the tracking service, does not show a notification and only
needs foreground location access. Apps that never track in the background can
use it on its own.

It does not ask for access by itself. Call `requestPermission()` first, which
shows the foreground prompt on Android (`ACCESS_FINE_LOCATION` and
`ACCESS_COARSE_LOCATION`) and on iOS (when in use), and resolves the resulting
`AuthorizationStatus`:

```ts
import BackgroundGeolocation from "@callo-corp/react-native-background-geolocation";

const status = await BackgroundGeolocation.requestPermission();

if (status === "whenInUse" || status === "always") {
  try {
    const { latitude, longitude } =
      await BackgroundGeolocation.getCurrentPosition({
        timeout: 15000,
        enableHighAccuracy: true,
        maximumAge: 10000,
      });

    console.log(latitude, longitude);
  } catch (error) {
    console.log((error as { code?: string }).code);
  }
}
```

| Option               | Default | Description                                                                                                       |
| -------------------- | ------- | ----------------------------------------------------------------------------------------------------------------- |
| `timeout`            | `30000` | Milliseconds to wait for a position before rejecting with `E_TIMEOUT`. Must be finite and at least `1`.           |
| `enableHighAccuracy` | `true`  | `true` asks for the most precise position. `false` accepts a less precise one that is faster and uses less power. |
| `maximumAge`         | `0`     | Milliseconds a cached position may be old to be returned right away. `0` always asks for a new position.          |

The returned promise rejects with one of the [error codes](#error-codes).
Without access it rejects with `E_PERMISSION_DENIED` instead of prompting. When
the user grants only approximate location, the position is approximate whatever
`enableHighAccuracy` says.

### Background tracking

```ts
import BackgroundGeolocation from "@callo-corp/react-native-background-geolocation";

const status = await BackgroundGeolocation.requestPermission();

if (status === "whenInUse" || status === "always") {
  const subscription = BackgroundGeolocation.onLocation(location => {
    console.log(location.latitude, location.longitude, location.mock);
  });

  await BackgroundGeolocation.start({
    notification: {
      channelName: "Location",
      title: "You are online",
      text: "Sharing your location",
    },
  });

  await BackgroundGeolocation.stop();
  subscription.remove();
}
```

## API

| Method                        | Description                                                                                                     |
| ----------------------------- | --------------------------------------------------------------------------------------------------------------- |
| `requestPermission()`         | Asks for foreground location access and resolves the `AuthorizationStatus`.                                     |
| `getProviderState()`          | Resolves `{ enabled, status }`: whether location services are on and the current authorization.                 |
| `getCurrentPosition(options)` | Resolves a single `Location`. `options` is optional, see [single location requests](#single-location-requests). |
| `start(options)`              | Starts tracking. `intervalMs` defaults to `1000` and `distanceFilterMeters` to `0`.                             |
| `stop()`                      | Stops tracking.                                                                                                 |
| `onLocation(listener)`        | Receives every tracked `Location`. Returns an `EventSubscription`.                                              |
| `onProviderChange(listener)`  | Receives `ProviderState` when location services or authorization change.                                        |

`AuthorizationStatus` is `"notDetermined" | "restricted" | "denied" | "whenInUse" | "always"`.
Android has no undetermined state, so it reports `"denied"` until access is granted.

`Location` has `latitude`, `longitude`, `accuracy`, `altitude`, `speed`,
`heading`, `timestamp` (Unix milliseconds) and `mock`. `altitude`, `speed` and
`heading` are `null` when the platform has no valid value. `mock` is `true` when
the position comes from a mock provider (Android) or is simulated by software
(iOS).

iOS has no update interval: `intervalMs` is validated but updates arrive as
Core Location delivers them, filtered by `distanceFilterMeters`.

### Error codes

| Code                     | Meaning                                                                                                                                               |
| ------------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------- |
| `E_INVALID_ARGUMENT`     | A timeout, maximum age, interval, distance filter or notification field is invalid.                                                                   |
| `E_NO_ACTIVITY`          | Android: permission was requested without a foreground activity.                                                                                      |
| `E_PERMISSION_DENIED`    | Location access is not granted.                                                                                                                       |
| `E_LOCATION_DISABLED`    | Android: location services are turned off.                                                                                                            |
| `E_LOCATION_UNAVAILABLE` | No position could be determined.                                                                                                                      |
| `E_TIMEOUT`              | `getCurrentPosition` did not get a position in time.                                                                                                  |
| `E_START_FAILED`         | Tracking could not start: the app is in the background or lacks the manifest declarations on Android, or `UIBackgroundModes` lacks `location` on iOS. |

### JavaScript in the background

Location events keep reaching JavaScript while the app is in the background,
but React Native pauses JavaScript timers on Android until the app returns to
the foreground. Code that runs in an `onLocation` listener must not wait on
`setTimeout`. The `fetch` polyfill resolves its promise with a timer, so on
Android a background `await fetch(...)` does not settle until the app is
foregrounded, even though the request is sent. Clients built on
`XMLHttpRequest` events, such as axios, keep working.

## Web

`index.web.ts` implements the same API with `navigator.geolocation`, so apps
that render on the web for previews keep working. Locations are never mocked
there, `getCurrentPosition` passes its options to the browser and tracking uses
`watchPosition`.

## Contributing

See [CONTRIBUTING.md](./CONTRIBUTING.md).

## License

BSD-3-Clause
