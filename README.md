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
pnpm add github:Callo-Corp/react-native-background-geolocation#v<version>
cd ios && bundle exec pod install
```

The module is autolinked on both platforms.

### Android

The library manifest adds `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`,
`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION` and a `location` foreground
service. Tracking runs inside that service, which shows an ongoing notification
and stops when the app task is removed.

On Android 13 and newer the app must request `POST_NOTIFICATIONS` itself for the
tracking notification to be visible.

### iOS

Add the usage description and the `location` background mode to `Info.plist`:

```xml
<key>NSLocationWhenInUseUsageDescription</key>
<string>Explain why the app uses the location.</string>
<key>UIBackgroundModes</key>
<array>
  <string>location</string>
</array>
```

`start` rejects with `E_START_FAILED` when the `location` background mode is
missing.

## Usage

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

| Method                                  | Description                                                                                     |
| --------------------------------------- | ----------------------------------------------------------------------------------------------- |
| `requestPermission()`                   | Asks for foreground location access and resolves the `AuthorizationStatus`.                     |
| `getProviderState()`                    | Resolves `{ enabled, status }`: whether location services are on and the current authorization. |
| `getCurrentPosition(timeoutMs = 30000)` | Resolves a single high-accuracy `Location`.                                                     |
| `start(options)`                        | Starts tracking. `intervalMs` defaults to `1000` and `distanceFilterMeters` to `0`.             |
| `stop()`                                | Stops tracking.                                                                                 |
| `onLocation(listener)`                  | Receives every tracked `Location`. Returns an `EventSubscription`.                              |
| `onProviderChange(listener)`            | Receives `ProviderState` when location services or authorization change.                        |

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

| Code                     | Meaning                                                                                                            |
| ------------------------ | ------------------------------------------------------------------------------------------------------------------ |
| `E_INVALID_ARGUMENT`     | A timeout, interval, distance filter or notification field is invalid.                                             |
| `E_NO_ACTIVITY`          | Android: permission was requested without a foreground activity.                                                   |
| `E_PERMISSION_DENIED`    | Location access is not granted.                                                                                    |
| `E_LOCATION_DISABLED`    | Android: location services are turned off.                                                                         |
| `E_LOCATION_UNAVAILABLE` | No position could be determined.                                                                                   |
| `E_TIMEOUT`              | `getCurrentPosition` did not get a position in time.                                                               |
| `E_START_FAILED`         | Tracking could not start: the app is in the background on Android, or `UIBackgroundModes` lacks `location` on iOS. |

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
there and tracking uses `watchPosition`.

## Contributing

See [CONTRIBUTING.md](./CONTRIBUTING.md).

## License

BSD-3-Clause
