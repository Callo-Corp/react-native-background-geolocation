/**
 * Sample React Native App
 * https://github.com/facebook/react-native
 *
 * @format
 */

import { useEffect, useState } from 'react';
import {
  Button,
  PermissionsAndroid,
  Platform,
  ScrollView,
  StatusBar,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import {
  SafeAreaProvider,
  useSafeAreaInsets,
} from 'react-native-safe-area-context';
import BackgroundGeolocation, {
  type Location,
  type ProviderState,
} from '@callo-corp/react-native-background-geolocation';

function App() {
  return (
    <SafeAreaProvider>
      <StatusBar barStyle="dark-content" />
      <AppContent />
    </SafeAreaProvider>
  );
}

function AppContent() {
  const safeAreaInsets = useSafeAreaInsets();

  const [providerState, setProviderState] = useState<ProviderState | null>(
    null,
  );
  const [lastLocation, setLastLocation] = useState<Location | null>(null);
  const [locationCount, setLocationCount] = useState(0);
  const [logs, setLogs] = useState<string[]>([]);

  function addLog(message: string) {
    const time = new Date().toLocaleTimeString();

    setLogs(current => [`${time} ${message}`, ...current].slice(0, 50));
  }

  useEffect(() => {
    const locationSubscription = BackgroundGeolocation.onLocation(location => {
      setLastLocation(location);
      setLocationCount(count => count + 1);
    });

    const providerSubscription = BackgroundGeolocation.onProviderChange(
      state => {
        setProviderState(state);
        addLog(`onProviderChange ${JSON.stringify(state)}`);
      },
    );

    return () => {
      locationSubscription.remove();
      providerSubscription.remove();
    };
  }, []);

  async function runAction(name: string, action: () => Promise<unknown>) {
    try {
      const result = await action();

      addLog(`${name} ${JSON.stringify(result ?? 'ok')}`);
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);

      addLog(`${name} failed: ${message}`);
    }
  }

  async function startTracking() {
    if (Platform.OS === 'android' && Platform.Version >= 33) {
      await PermissionsAndroid.request(
        PermissionsAndroid.PERMISSIONS.POST_NOTIFICATIONS,
      );
    }

    await BackgroundGeolocation.start({
      notification: {
        channelName: 'Location',
        title: 'Background geolocation example',
        text: 'Tracking your location',
      },
    });
  }

  return (
    <ScrollView
      contentContainerStyle={[
        styles.container,
        {
          paddingTop: safeAreaInsets.top + 16,
          paddingBottom: safeAreaInsets.bottom + 16,
        },
      ]}
    >
      <Text style={styles.title}>Background geolocation</Text>

      <View style={styles.actions}>
        <Button
          title="Request permission"
          onPress={() =>
            runAction('requestPermission', () =>
              BackgroundGeolocation.requestPermission(),
            )
          }
        />
        <Button
          title="Provider state"
          onPress={() =>
            runAction('getProviderState', async () => {
              const state = await BackgroundGeolocation.getProviderState();

              setProviderState(state);

              return state;
            })
          }
        />
        <Button
          title="Current position"
          onPress={() =>
            runAction('getCurrentPosition', () =>
              BackgroundGeolocation.getCurrentPosition(),
            )
          }
        />
        <Button
          title="Cached current position"
          onPress={() =>
            runAction('getCurrentPosition', () =>
              BackgroundGeolocation.getCurrentPosition({
                timeout: 15000,
                enableHighAccuracy: true,
                maximumAge: 10000,
              }),
            )
          }
        />
        <Button
          title="Start tracking"
          onPress={() => runAction('start', startTracking)}
        />
        <Button
          title="Stop tracking"
          onPress={() => runAction('stop', () => BackgroundGeolocation.stop())}
        />
      </View>

      <Text style={styles.label}>Provider</Text>
      <Text>{providerState ? JSON.stringify(providerState) : '-'}</Text>

      <Text style={styles.label}>Tracked locations</Text>
      <Text>{locationCount}</Text>

      <Text style={styles.label}>Last location</Text>
      <Text>{lastLocation ? JSON.stringify(lastLocation, null, 2) : '-'}</Text>

      <Text style={styles.label}>Log</Text>
      {logs.map((log, index) => (
        <Text key={`${index}-${log}`} style={styles.log}>
          {log}
        </Text>
      ))}
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: {
    paddingHorizontal: 16,
  },
  title: {
    fontSize: 22,
    fontWeight: '600',
  },
  actions: {
    gap: 8,
    marginVertical: 16,
  },
  label: {
    fontWeight: '600',
    marginTop: 12,
  },
  log: {
    fontFamily: Platform.select({ ios: 'Menlo', default: 'monospace' }),
    fontSize: 12,
  },
});

export default App;
