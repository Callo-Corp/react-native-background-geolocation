import type { EventSubscription } from "react-native";

import type {
  AuthorizationStatus,
  Location,
  ProviderState,
  TrackingNotification,
} from "./codegen/NativeBackgroundGeolocation";

export type {
  AuthorizationStatus,
  Location,
  ProviderState,
  TrackingNotification,
};

export type CurrentPositionOptions = {
  timeout?: number;
  enableHighAccuracy?: boolean;
  maximumAge?: number;
};

export type StartOptions = {
  intervalMs?: number;
  distanceFilterMeters?: number;
  notification: TrackingNotification;
};

export type BackgroundGeolocation = {
  requestPermission(): Promise<AuthorizationStatus>;
  getProviderState(): Promise<ProviderState>;
  getCurrentPosition(options?: CurrentPositionOptions): Promise<Location>;
  start(options: StartOptions): Promise<void>;
  stop(): Promise<void>;
  onLocation(listener: (location: Location) => void): EventSubscription;
  onProviderChange(
    listener: (providerState: ProviderState) => void,
  ): EventSubscription;
};
