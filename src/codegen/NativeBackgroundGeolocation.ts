import type { CodegenTypes, TurboModule } from "react-native";
import { TurboModuleRegistry } from "react-native";

export type AuthorizationStatus =
  "notDetermined" | "restricted" | "denied" | "whenInUse" | "always";

export type Location = {
  latitude: number;
  longitude: number;
  accuracy: number;
  altitude: number | null;
  speed: number | null;
  heading: number | null;
  timestamp: number;
  mock: boolean;
};

export type ProviderState = {
  enabled: boolean;
  status: AuthorizationStatus;
};

export type PositionOptions = {
  timeout: number;
  enableHighAccuracy: boolean;
  maximumAge: number;
};

export type TrackingNotification = {
  channelName: string;
  title: string;
  text: string;
};

export type TrackingOptions = {
  intervalMs: number;
  distanceFilterMeters: number;
  notification: TrackingNotification;
};

export interface Spec extends TurboModule {
  requestPermission(): Promise<AuthorizationStatus>;
  getProviderState(): Promise<ProviderState>;
  getCurrentPosition(options: PositionOptions): Promise<Location>;
  start(options: TrackingOptions): Promise<void>;
  stop(): Promise<void>;

  readonly onLocation: CodegenTypes.EventEmitter<Location>;
  readonly onProviderChange: CodegenTypes.EventEmitter<ProviderState>;
}

export default TurboModuleRegistry.getEnforcing<Spec>(
  "NativeBackgroundGeolocation",
);
