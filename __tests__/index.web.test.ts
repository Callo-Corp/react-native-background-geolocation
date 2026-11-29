import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import BackgroundGeolocation from "../src/index.web";

const position = {
  coords: {
    latitude: -23.55,
    longitude: -46.63,
    accuracy: 5,
    altitude: null,
    speed: null,
    heading: null,
  },
  timestamp: 1764400000000,
};

const location = {
  latitude: -23.55,
  longitude: -46.63,
  accuracy: 5,
  altitude: null,
  speed: null,
  heading: null,
  timestamp: 1764400000000,
  mock: false,
};

const notification = { channelName: "", title: "", text: "" };

const geolocation = {
  getCurrentPosition: vi.fn(),
  watchPosition: vi.fn((_onPosition: (watched: typeof position) => void) => 7),
  clearWatch: vi.fn(),
};

describe("index.web.ts", () => {
  beforeEach(() => {
    vi.stubGlobal("navigator", { geolocation });
  });

  afterEach(async () => {
    await BackgroundGeolocation.stop();
    vi.unstubAllGlobals();
    vi.clearAllMocks();
  });

  it("should report when in use authorization when the browser supports geolocation", async () => {
    await expect(BackgroundGeolocation.requestPermission()).resolves.toBe(
      "whenInUse",
    );
    await expect(BackgroundGeolocation.getProviderState()).resolves.toEqual({
      enabled: true,
      status: "whenInUse",
    });
  });

  it("should report restricted authorization when the browser has no geolocation", async () => {
    vi.stubGlobal("navigator", {});

    await expect(BackgroundGeolocation.requestPermission()).resolves.toBe(
      "restricted",
    );
    await expect(BackgroundGeolocation.getProviderState()).resolves.toEqual({
      enabled: false,
      status: "restricted",
    });
  });

  it("should resolve the browser position as a real location", async () => {
    geolocation.getCurrentPosition.mockImplementationOnce(onSuccess => {
      onSuccess(position);
    });

    await expect(
      BackgroundGeolocation.getCurrentPosition({
        timeout: 15000,
        enableHighAccuracy: false,
        maximumAge: 10000,
      }),
    ).resolves.toEqual(location);
    expect(geolocation.getCurrentPosition).toHaveBeenCalledWith(
      expect.any(Function),
      expect.any(Function),
      { enableHighAccuracy: false, timeout: 15000, maximumAge: 10000 },
    );
  });

  it("should request a fresh high accuracy position within 30 seconds by default", async () => {
    geolocation.getCurrentPosition.mockImplementationOnce(onSuccess => {
      onSuccess(position);
    });

    await BackgroundGeolocation.getCurrentPosition();

    expect(geolocation.getCurrentPosition).toHaveBeenCalledWith(
      expect.any(Function),
      expect.any(Function),
      { enableHighAccuracy: true, timeout: 30000, maximumAge: 0 },
    );
  });

  it("should reject with the browser error message", async () => {
    geolocation.getCurrentPosition.mockImplementationOnce((_, onError) => {
      onError({ message: "User denied Geolocation" });
    });

    await expect(BackgroundGeolocation.getCurrentPosition()).rejects.toThrow(
      "User denied Geolocation",
    );
  });

  it("should deliver watched positions to every location listener until removed", async () => {
    const firstListener = vi.fn();
    const secondListener = vi.fn();

    const firstSubscription = BackgroundGeolocation.onLocation(firstListener);
    BackgroundGeolocation.onLocation(secondListener);

    await BackgroundGeolocation.start({ notification });

    const onPosition = geolocation.watchPosition.mock.calls[0]?.[0];

    onPosition?.(position);
    firstSubscription.remove();
    onPosition?.(position);

    expect(firstListener).toHaveBeenCalledTimes(1);
    expect(secondListener).toHaveBeenCalledTimes(2);
    expect(secondListener).toHaveBeenCalledWith(location);
  });

  it("should watch the position only once while tracking", async () => {
    await BackgroundGeolocation.start({ notification });
    await BackgroundGeolocation.start({ notification });

    expect(geolocation.watchPosition).toHaveBeenCalledTimes(1);
  });

  it("should clear the watch when tracking stops", async () => {
    await BackgroundGeolocation.start({ notification });
    await BackgroundGeolocation.stop();
    await BackgroundGeolocation.stop();

    expect(geolocation.clearWatch).toHaveBeenCalledTimes(1);
    expect(geolocation.clearWatch).toHaveBeenCalledWith(7);
  });

  it("should return a removable provider subscription", () => {
    const subscription = BackgroundGeolocation.onProviderChange(vi.fn());

    expect(() => subscription.remove()).not.toThrow();
  });
});
