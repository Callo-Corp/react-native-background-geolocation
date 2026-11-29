import { describe, expect, it, vi } from "vitest";

const { getEnforcing, nativeModule } = vi.hoisted(() => {
  const hoistedNativeModule = { requestPermission: () => {} };

  return {
    nativeModule: hoistedNativeModule,
    getEnforcing: vi.fn((_name: string) => hoistedNativeModule),
  };
});

vi.mock("react-native", () => ({
  TurboModuleRegistry: { getEnforcing },
}));

describe("NativeBackgroundGeolocation.ts", () => {
  it("should load the TurboModule registered as NativeBackgroundGeolocation", async () => {
    const { default: NativeBackgroundGeolocation } =
      await import("../../src/codegen/NativeBackgroundGeolocation.js");

    expect(getEnforcing).toHaveBeenCalledWith("NativeBackgroundGeolocation");
    expect(NativeBackgroundGeolocation).toBe(nativeModule);
  });
});
