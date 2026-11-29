import { useEffect } from "react";
import { StyleSheet, Text, View } from "react-native";
import BackgroundGeolocation, {
  type Location,
} from "@callo-corp/react-native-background-geolocation";

const EVENTS_URL = "http://localhost:8099/events";

const STOP_LATITUDE = -22.9068;
const STOP_LONGITUDE = -43.1729;

function report(name: string, payload: unknown) {
  const request = new XMLHttpRequest();

  request.open("POST", EVENTS_URL);
  request.setRequestHeader("Content-Type", "application/json");
  request.send(JSON.stringify({ name, payload }));
}

function isAtStopLocation(location: Location) {
  return (
    Math.abs(location.latitude - STOP_LATITUDE) < 0.001 &&
    Math.abs(location.longitude - STOP_LONGITUDE) < 0.001
  );
}

async function runEndToEndTest() {
  let stopped = false;

  BackgroundGeolocation.onProviderChange(providerState => {
    report("providerChange", providerState);
  });

  BackgroundGeolocation.onLocation(location => {
    report("location", location);

    if (stopped || !isAtStopLocation(location)) {
      return;
    }

    stopped = true;
    report("stopping", null);

    BackgroundGeolocation.stop().then(
      () => {
        report("stopped", null);
      },
      error => {
        report("error", error instanceof Error ? error.message : error);
      },
    );
  });

  report("permission", await BackgroundGeolocation.requestPermission());
  report("providerState", await BackgroundGeolocation.getProviderState());
  report(
    "currentPosition",
    await BackgroundGeolocation.getCurrentPosition({ timeout: 60000 }),
  );
  report(
    "cachedPosition",
    await BackgroundGeolocation.getCurrentPosition({
      timeout: 60000,
      enableHighAccuracy: false,
      maximumAge: 60000,
    }),
  );

  await BackgroundGeolocation.start({
    notification: {
      channelName: "Location",
      title: "End-to-end test",
      text: "Tracking location",
    },
  });
  report("started", null);
}

export default function App() {
  useEffect(() => {
    runEndToEndTest().catch(error => {
      report("error", error instanceof Error ? error.message : error);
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
