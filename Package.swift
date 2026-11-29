// swift-tools-version: 5.9

import PackageDescription

let package = Package(
  name: "RNBackgroundGeolocation",
  platforms: [.iOS(.v15)],
  products: [
    .library(name: "RNBackgroundGeolocation", targets: ["RNBackgroundGeolocation"])
  ],
  targets: [
    .target(
      name: "RNBackgroundGeolocation",
      path: "ios",
      exclude: ["Tests", "RCTBackgroundGeolocation.h", "RCTBackgroundGeolocation.mm"],
      sources: ["BackgroundGeolocation.swift"]
    ),
    .testTarget(
      name: "RNBackgroundGeolocationTests",
      dependencies: ["RNBackgroundGeolocation"],
      path: "ios/Tests"
    ),
  ]
)
