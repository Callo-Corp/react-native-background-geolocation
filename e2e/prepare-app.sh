#!/bin/sh
set -eu

app_dir="$1"
library_dir=$(cd "$(dirname "$0")/.." && pwd)

cd "$app_dir"

echo "node-linker=hoisted" > .npmrc

node -e '
const fs = require("node:fs");

const packageJson = JSON.parse(fs.readFileSync("package.json", "utf8"));

packageJson.pnpm = {
  onlyBuiltDependencies: ["@callo-corp/react-native-background-geolocation"],
};

fs.writeFileSync("package.json", JSON.stringify(packageJson, null, 2));

const manifestPath = "android/app/src/main/AndroidManifest.xml";

const manifest = fs
  .readFileSync(manifestPath, "utf8")
  .replace(
    "<application",
    `<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
    <uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_LOCATION" />

    <application`,
  )
  .replace(
    "</application>",
    `  <service
        android:name="com.callocorp.backgroundgeolocation.LocationForegroundService"
        android:exported="false"
        android:foregroundServiceType="location"
        android:stopWithTask="true" />
    </application>`,
  );

fs.writeFileSync(manifestPath, manifest);
'

pnpm install
pnpm add "github:$GITHUB_REPOSITORY#$GITHUB_SHA"

cp "$library_dir/e2e/App.tsx" App.tsx
