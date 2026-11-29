import { execFileSync } from "node:child_process";
import http from "node:http";

const platform = process.argv[2];
const appID = process.env.E2E_APP_ID;
const deviceID = process.env.E2E_DEVICE_ID;

const SAO_PAULO = { latitude: -23.5505, longitude: -46.6333 };
const RIO_DE_JANEIRO = { latitude: -22.9068, longitude: -43.1729 };
const BRASILIA = { latitude: -15.7939, longitude: -47.8828 };

const FIRST_EVENT_TIMEOUT_MS = 240000;
const EVENT_TIMEOUT_MS = 90000;
const STOPPED_OBSERVATION_MS = 15000;

const events = [];

let targetLocation = SAO_PAULO;

function run(command, args) {
  console.log(`$ ${command} ${args.join(" ")}`);

  return execFileSync(command, args, { encoding: "utf8" });
}

function setDeviceLocation(location) {
  if (platform === "android") {
    run("adb", [
      "emu",
      "geo",
      "fix",
      String(location.longitude),
      String(location.latitude),
    ]);

    return;
  }

  run("xcrun", [
    "simctl",
    "location",
    deviceID,
    "set",
    `${location.latitude},${location.longitude}`,
  ]);
}

function isNear(location, target) {
  return (
    Math.abs(location.latitude - target.latitude) < 0.001 &&
    Math.abs(location.longitude - target.longitude) < 0.001
  );
}

function assert(condition, message) {
  if (!condition) {
    throw new Error(message);
  }
}

function findEvent(predicate) {
  const errorEvent = events.find(event => event.name === "error");

  if (errorEvent) {
    throw new Error(
      `App reported an error: ${JSON.stringify(errorEvent.payload)}`,
    );
  }

  return events.find(predicate);
}

async function waitForEvent(description, predicate, timeoutMs) {
  const deadline = Date.now() + timeoutMs;

  while (Date.now() < deadline) {
    const event = findEvent(predicate);

    if (event) {
      console.log(`✓ ${description}`);

      return event;
    }

    await new Promise(resolve => setTimeout(resolve, 500));
  }

  throw new Error(`Timed out waiting for ${description}`);
}

function readForegroundServices() {
  return run("adb", ["shell", "dumpsys", "activity", "services", appID]);
}

function startEventServer() {
  const server = http.createServer((request, response) => {
    let body = "";

    request.on("data", chunk => {
      body += chunk;
    });

    request.on("end", () => {
      const event = { ...JSON.parse(body), receivedAt: Date.now() };

      console.log(`event ${JSON.stringify(event)}`);
      events.push(event);

      response.end();
    });
  });

  server.listen(8099);

  return server;
}

function prepareDevice() {
  if (platform === "android") {
    run("adb", ["reverse", "tcp:8081", "tcp:8081"]);
    run("adb", ["reverse", "tcp:8099", "tcp:8099"]);
    run("adb", ["shell", "cmd", "location", "set-location-enabled", "true"]);
    run("adb", [
      "shell",
      "pm",
      "grant",
      appID,
      "android.permission.ACCESS_FINE_LOCATION",
    ]);
    run("adb", [
      "shell",
      "pm",
      "grant",
      appID,
      "android.permission.ACCESS_COARSE_LOCATION",
    ]);

    return;
  }

  run("xcrun", ["simctl", "privacy", deviceID, "grant", "location", appID]);
}

function launchApp() {
  if (platform === "android") {
    run("adb", ["shell", "am", "start", "-W", "-n", `${appID}/.MainActivity`]);

    return;
  }

  run("xcrun", ["simctl", "launch", deviceID, appID]);
}

function sendAppToBackground() {
  if (platform === "android") {
    run("adb", ["shell", "input", "keyevent", "KEYCODE_HOME"]);

    return;
  }

  run("xcrun", ["simctl", "launch", deviceID, "com.apple.Preferences"]);
}

async function testTracking() {
  const permissionEvent = await waitForEvent(
    "permission is granted",
    event => event.name === "permission",
    FIRST_EVENT_TIMEOUT_MS,
  );

  assert(
    permissionEvent.payload === "whenInUse" ||
      permissionEvent.payload === "always",
    `unexpected permission ${permissionEvent.payload}`,
  );

  const providerStateEvent = await waitForEvent(
    "provider state is reported",
    event => event.name === "providerState",
    EVENT_TIMEOUT_MS,
  );

  assert(
    providerStateEvent.payload.enabled === true,
    "location services are disabled",
  );

  const currentPositionEvent = await waitForEvent(
    "current position is resolved",
    event => event.name === "currentPosition",
    EVENT_TIMEOUT_MS,
  );

  assert(
    isNear(currentPositionEvent.payload, SAO_PAULO),
    "current position is not the simulated location",
  );
  assert(
    typeof currentPositionEvent.payload.mock === "boolean",
    "current position has no mock flag",
  );

  if (platform === "android") {
    assert(
      currentPositionEvent.payload.mock === false,
      "emulator GPS position is reported as mocked",
    );
  }

  const cachedPositionEvent = await waitForEvent(
    "cached position is resolved",
    event => event.name === "cachedPosition",
    EVENT_TIMEOUT_MS,
  );

  assert(
    isNear(cachedPositionEvent.payload, SAO_PAULO),
    "cached position is not the simulated location",
  );

  await waitForEvent(
    "tracking is started",
    event => event.name === "started",
    EVENT_TIMEOUT_MS,
  );

  await waitForEvent(
    "foreground location is tracked",
    event => event.name === "location" && isNear(event.payload, SAO_PAULO),
    EVENT_TIMEOUT_MS,
  );

  if (platform === "android") {
    const services = readForegroundServices();

    assert(
      services.includes("LocationForegroundService"),
      "location foreground service is not running",
    );
    assert(
      services.includes("isForeground=true"),
      "location service is not in the foreground",
    );
  }

  sendAppToBackground();

  const backgroundedAt = Date.now();
  targetLocation = RIO_DE_JANEIRO;
  setDeviceLocation(targetLocation);

  await waitForEvent(
    "background location is tracked",
    event =>
      event.name === "location" &&
      event.receivedAt > backgroundedAt &&
      isNear(event.payload, RIO_DE_JANEIRO),
    EVENT_TIMEOUT_MS,
  );

  const stoppedEvent = await waitForEvent(
    "tracking is stopped",
    event => event.name === "stopped",
    EVENT_TIMEOUT_MS,
  );

  targetLocation = BRASILIA;
  setDeviceLocation(targetLocation);

  await new Promise(resolve => setTimeout(resolve, STOPPED_OBSERVATION_MS));

  const locationAfterStop = findEvent(
    event =>
      event.name === "location" &&
      event.receivedAt > stoppedEvent.receivedAt &&
      isNear(event.payload, BRASILIA),
  );

  assert(!locationAfterStop, "location was tracked after stop");
  console.log("✓ no location is tracked after stop");

  if (platform === "android") {
    assert(
      !readForegroundServices().includes("LocationForegroundService"),
      "foreground service survived stop",
    );
    console.log("✓ foreground service is stopped");

    const disabledAt = Date.now();
    run("adb", ["shell", "cmd", "location", "set-location-enabled", "false"]);

    await waitForEvent(
      "provider change is emitted",
      event =>
        event.name === "providerChange" &&
        event.receivedAt > disabledAt &&
        event.payload.enabled === false,
      EVENT_TIMEOUT_MS,
    );

    run("adb", ["shell", "cmd", "location", "set-location-enabled", "true"]);
  }
}

const server = startEventServer();

prepareDevice();
setDeviceLocation(targetLocation);

const locationRefresher = setInterval(() => {
  setDeviceLocation(targetLocation);
}, 2000);

let exitCode = 0;

try {
  launchApp();

  await testTracking();

  console.log(`End-to-end test passed on ${platform}`);
} catch (error) {
  exitCode = 1;

  console.error(`End-to-end test failed on ${platform}: ${error.message}`);
  console.error(JSON.stringify(events, null, 2));

  if (platform === "android") {
    console.error(
      run("adb", [
        "logcat",
        "-d",
        "-t",
        "500",
        "-v",
        "time",
        "*:W",
        "ReactNativeJS:V",
      ]),
    );
  }
} finally {
  clearInterval(locationRefresher);
  server.close();
}

process.exit(exitCode);
