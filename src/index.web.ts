import type { BackgroundGeolocation, Location } from "./types";

export type * from "./types";

const DEFAULT_CURRENT_POSITION_TIMEOUT_MS = 30000;
const DEFAULT_CURRENT_POSITION_MAXIMUM_AGE_MS = 0;

const locationListeners = new Set<(location: Location) => void>();

let watchID: number | null = null;

function toLocation(position: GeolocationPosition): Location {
  return {
    latitude: position.coords.latitude,
    longitude: position.coords.longitude,
    accuracy: position.coords.accuracy,
    altitude: position.coords.altitude,
    speed: position.coords.speed,
    heading: position.coords.heading,
    timestamp: position.timestamp,
    mock: false,
  };
}

const backgroundGeolocation: BackgroundGeolocation = {
  requestPermission: async () => {
    if (!("geolocation" in navigator)) {
      return "restricted";
    }

    return "whenInUse";
  },

  getProviderState: async () => {
    if (!("geolocation" in navigator)) {
      return { enabled: false, status: "restricted" };
    }

    return { enabled: true, status: "whenInUse" };
  },

  getCurrentPosition: (options = {}) =>
    new Promise((resolve, reject) => {
      navigator.geolocation.getCurrentPosition(
        position => {
          resolve(toLocation(position));
        },
        error => {
          reject(new Error(error.message));
        },
        {
          enableHighAccuracy: options.enableHighAccuracy ?? true,
          timeout: options.timeout ?? DEFAULT_CURRENT_POSITION_TIMEOUT_MS,
          maximumAge:
            options.maximumAge ?? DEFAULT_CURRENT_POSITION_MAXIMUM_AGE_MS,
        },
      );
    }),

  start: async () => {
    if (watchID !== null) {
      return;
    }

    watchID = navigator.geolocation.watchPosition(
      position => {
        const location = toLocation(position);

        for (const listener of locationListeners) {
          listener(location);
        }
      },
      undefined,
      { enableHighAccuracy: true, maximumAge: 0 },
    );
  },

  stop: async () => {
    if (watchID === null) {
      return;
    }

    navigator.geolocation.clearWatch(watchID);
    watchID = null;
  },

  onLocation: listener => {
    locationListeners.add(listener);

    return {
      remove: () => {
        locationListeners.delete(listener);
      },
    };
  },

  onProviderChange: () => ({
    remove: () => {},
  }),
};

export default backgroundGeolocation;
