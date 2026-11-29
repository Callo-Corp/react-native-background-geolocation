import NativeBackgroundGeolocation from "./codegen/NativeBackgroundGeolocation";
import type { BackgroundGeolocation } from "./types";

export type * from "./types";

const DEFAULT_CURRENT_POSITION_TIMEOUT_MS = 30000;
const DEFAULT_INTERVAL_MS = 1000;
const DEFAULT_DISTANCE_FILTER_METERS = 0;

const backgroundGeolocation: BackgroundGeolocation = {
  requestPermission: () => NativeBackgroundGeolocation.requestPermission(),

  getProviderState: () => NativeBackgroundGeolocation.getProviderState(),

  getCurrentPosition: (timeoutMs = DEFAULT_CURRENT_POSITION_TIMEOUT_MS) =>
    NativeBackgroundGeolocation.getCurrentPosition(timeoutMs),

  start: options =>
    NativeBackgroundGeolocation.start({
      intervalMs: options.intervalMs ?? DEFAULT_INTERVAL_MS,
      distanceFilterMeters:
        options.distanceFilterMeters ?? DEFAULT_DISTANCE_FILTER_METERS,
      notification: options.notification,
    }),

  stop: () => NativeBackgroundGeolocation.stop(),

  onLocation: listener => NativeBackgroundGeolocation.onLocation(listener),

  onProviderChange: listener =>
    NativeBackgroundGeolocation.onProviderChange(listener),
};

export default backgroundGeolocation;
