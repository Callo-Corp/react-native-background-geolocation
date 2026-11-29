#!/bin/sh
set -eu

simulator_id=$(sh "$(dirname "$0")/find-ios-simulator.sh")

scheme="RNBackgroundGeolocation"

if xcodebuild -list | grep -q "RNBackgroundGeolocation-Package"; then
  scheme="RNBackgroundGeolocation-Package"
fi

xcodebuild test -scheme "$scheme" -destination "id=$simulator_id"
