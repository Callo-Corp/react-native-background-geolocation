import { beforeEach, describe, expect, it, vi } from "vitest";

import BackgroundGeolocation, { type Location } from "../src/index";

const nativeModule = vi.hoisted(() => ({
  requestPermission: vi.fn(async () => "whenInUse"),
  getProviderState: vi.fn(async () => ({ enabled: true, status: "always" })),
  getCurrentPosition: vi.fn(),
  start: vi.fn(async () => {}),
  stop: vi.fn(async () => {}),
  onLocation: vi.fn(() => ({ remove: vi.fn() })),
  onProviderChange: vi.fn(() => ({ remove: vi.fn() })),
}));

vi.mock("react-native", () => ({
  TurboModuleRegistry: { getEnforcing: () => nativeModule },
}));

const location: Location = {
  latitude: -23.55,
  longitude: -46.63,
  accuracy: 5,
  altitude: 760,
  speed: 12.5,
  heading: 90,
  timestamp: 1764400000000,
  mock: false,
};

const notification = {
  channelName: "Location",
  title: "You are online",
  text: "Sharing your location",
};

describe("index.ts", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it("should resolve the authorization status from the native permission request", async () => {
    await expect(BackgroundGeolocation.requestPermission()).resolves.toBe(
      "whenInUse",
    );
    expect(nativeModule.requestPermission).toHaveBeenCalledTimes(1);
  });

  it("should resolve the native provider state", async () => {
    await expect(BackgroundGeolocation.getProviderState()).resolves.toEqual({
      enabled: true,
      status: "always",
    });
  });

  it("should request a fresh high accuracy position within 30 seconds by default", async () => {
    nativeModule.getCurrentPosition.mockResolvedValueOnce(location);

    await expect(BackgroundGeolocation.getCurrentPosition()).resolves.toEqual(
      location,
    );
    expect(nativeModule.getCurrentPosition).toHaveBeenCalledWith({
      timeout: 30000,
      enableHighAccuracy: true,
      maximumAge: 0,
    });
  });

  it("should request the current position with custom options", async () => {
    nativeModule.getCurrentPosition.mockResolvedValueOnce(location);

    await BackgroundGeolocation.getCurrentPosition({
      timeout: 15000,
      enableHighAccuracy: false,
      maximumAge: 10000,
    });

    expect(nativeModule.getCurrentPosition).toHaveBeenCalledWith({
      timeout: 15000,
      enableHighAccuracy: false,
      maximumAge: 10000,
    });
  });

  it("should fill the omitted current position options with the defaults", async () => {
    nativeModule.getCurrentPosition.mockResolvedValueOnce(location);

    await BackgroundGeolocation.getCurrentPosition({ maximumAge: 10000 });

    expect(nativeModule.getCurrentPosition).toHaveBeenCalledWith({
      timeout: 30000,
      enableHighAccuracy: true,
      maximumAge: 10000,
    });
  });

  it("should propagate native current position failures", async () => {
    nativeModule.getCurrentPosition.mockRejectedValueOnce(
      new Error("location request timed out"),
    );

    await expect(BackgroundGeolocation.getCurrentPosition()).rejects.toThrow(
      "location request timed out",
    );
  });

  it("should start tracking every second with no distance filter by default", async () => {
    await BackgroundGeolocation.start({ notification });

    expect(nativeModule.start).toHaveBeenCalledWith({
      intervalMs: 1000,
      distanceFilterMeters: 0,
      notification,
    });
  });

  it("should start tracking with custom interval and distance filter", async () => {
    await BackgroundGeolocation.start({
      intervalMs: 5000,
      distanceFilterMeters: 10,
      notification,
    });

    expect(nativeModule.start).toHaveBeenCalledWith({
      intervalMs: 5000,
      distanceFilterMeters: 10,
      notification,
    });
  });

  it("should stop native tracking", async () => {
    await BackgroundGeolocation.stop();

    expect(nativeModule.stop).toHaveBeenCalledTimes(1);
  });

  it("should subscribe location listeners to the native event emitter", () => {
    const listener = vi.fn();

    const subscription = BackgroundGeolocation.onLocation(listener);

    expect(nativeModule.onLocation).toHaveBeenCalledWith(listener);
    expect(subscription).toBe(nativeModule.onLocation.mock.results[0]?.value);
  });

  it("should subscribe provider listeners to the native event emitter", () => {
    const listener = vi.fn();

    const subscription = BackgroundGeolocation.onProviderChange(listener);

    expect(nativeModule.onProviderChange).toHaveBeenCalledWith(listener);
    expect(subscription).toBe(
      nativeModule.onProviderChange.mock.results[0]?.value,
    );
  });
});
