import { useEffect } from "react";
import { StyleSheet, Text, View } from "react-native";
import BackgroundGeolocation, {
  type Location,
} from "@callo-corp/react-native-background-geolocation";

const EVENTS_URL = "http://localhost:8099/events";

const STOP_LATITUDE = -22.9068;
const STOP_LONGITUDE = -43.1729;

async function report(name: string, payload: unknown) {
  await fetch(EVENTS_URL, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ name, payload }),
  });
}

function isAtStopLocation(location: Location) {
  return (
    Math.abs(location.latitude - STOP_LATITUDE) < 0.001 &&
    Math.abs(location.longitude - STOP_LONGITUDE) < 0.001
  );
}

async function runEndToEndTest() {
  let stopped = false;

  BackgroundGeolocation.onProviderChange(async providerState => {
    await report("providerChange", providerState);
  });

  BackgroundGeolocation.onLocation(async location => {
    await report("location", location);

    if (stopped || !isAtStopLocation(location)) {
      return;
    }

    stopped = true;

    await report("stopping", null);

    try {
      await BackgroundGeolocation.stop();
    } catch (error) {
      await report("error", error instanceof Error ? error.message : error);

      return;
    }

    await report("stopped", null);
  });

  await report("permission", await BackgroundGeolocation.requestPermission());
  await report("providerState", await BackgroundGeolocation.getProviderState());
  await report(
    "currentPosition",
    await BackgroundGeolocation.getCurrentPosition(60000),
  );

  await BackgroundGeolocation.start({
    notification: {
      channelName: "Location",
      title: "End-to-end test",
      text: "Tracking location",
    },
  });
  await report("started", null);
}

export default function App() {
  useEffect(() => {
    runEndToEndTest().catch(async error => {
      await report("error", error instanceof Error ? error.message : error);
    });
  }, []);

  return (
    <View style={styles.screen}>
      <Text>Background geolocation end-to-end test</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  screen: {
    flex: 1,
    alignItems: "center",
    justifyContent: "center",
  },
});
