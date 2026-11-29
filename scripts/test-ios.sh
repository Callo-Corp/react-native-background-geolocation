#!/bin/sh
set -eu

simulator_id=$(xcrun simctl list devices available --json | python3 -c '
import json
import sys

devices = json.load(sys.stdin)["devices"]

for runtime in sorted(devices, reverse=True):
    if "iOS" not in runtime:
        continue

    for device in devices[runtime]:
        if device["name"].startswith("iPhone"):
            print(device["udid"])
            sys.exit(0)

sys.exit("No available iPhone simulator")
')

scheme="RNBackgroundGeolocation"

if xcodebuild -list | grep -q "RNBackgroundGeolocation-Package"; then
  scheme="RNBackgroundGeolocation-Package"
fi

xcodebuild test -scheme "$scheme" -destination "id=$simulator_id"
