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

export type StartOptions = {
  intervalMs?: number;
  distanceFilterMeters?: number;
  notification: TrackingNotification;
};

export type BackgroundGeolocation = {
  requestPermission(): Promise<AuthorizationStatus>;
  getProviderState(): Promise<ProviderState>;
  getCurrentPosition(timeoutMs?: number): Promise<Location>;
  start(options: StartOptions): Promise<void>;
  stop(): Promise<void>;
  onLocation(listener: (location: Location) => void): EventSubscription;
  onProviderChange(
    listener: (providerState: ProviderState) => void,
  ): EventSubscription;
};
