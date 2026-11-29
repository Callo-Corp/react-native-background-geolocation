/**
 * @format
 */

import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import App from '../App';

jest.mock('@callo-corp/react-native-background-geolocation', () => ({
  __esModule: true,
  default: {
    requestPermission: jest.fn(async () => 'whenInUse'),
    getProviderState: jest.fn(async () => ({
      enabled: true,
      status: 'whenInUse',
    })),
    getCurrentPosition: jest.fn(),
    start: jest.fn(async () => {}),
    stop: jest.fn(async () => {}),
    onLocation: jest.fn(() => ({ remove: jest.fn() })),
    onProviderChange: jest.fn(() => ({ remove: jest.fn() })),
  },
}));

test('renders correctly', async () => {
  await ReactTestRenderer.act(() => {
    ReactTestRenderer.create(<App />);
  });
});
