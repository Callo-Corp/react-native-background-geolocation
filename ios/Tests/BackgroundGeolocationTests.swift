import CoreLocation
import XCTest

@testable import RNBackgroundGeolocation

final class FakeLocationManager: CLLocationManager {
  var fakeAuthorizationStatus: CLAuthorizationStatus = .notDetermined
  var fakeAllowsBackgroundLocationUpdates = false
  var fakeLocation: CLLocation?
  var requestWhenInUseAuthorizationCount = 0
  var requestLocationCount = 0
  var startUpdatingLocationCount = 0
  var stopUpdatingLocationCount = 0

  override var authorizationStatus: CLAuthorizationStatus {
    return fakeAuthorizationStatus
  }

  override var location: CLLocation? {
    return fakeLocation
  }

  override var allowsBackgroundLocationUpdates: Bool {
    get {
      return fakeAllowsBackgroundLocationUpdates
    }
    set {
      fakeAllowsBackgroundLocationUpdates = newValue
    }
  }

  override func requestWhenInUseAuthorization() {
    requestWhenInUseAuthorizationCount += 1
  }

  override func requestLocation() {
    requestLocationCount += 1
  }

  override func startUpdatingLocation() {
    startUpdatingLocationCount += 1
  }

  override func stopUpdatingLocation() {
    stopUpdatingLocationCount += 1
  }
}

final class BackgroundGeolocationTests: XCTestCase {
  private var locationManager: FakeLocationManager!
  private var emittedLocations: [[String: Any]] = []

  override func setUp() {
    super.setUp()

    locationManager = FakeLocationManager()
    emittedLocations = []
  }

  private func createBackgroundGeolocation(
    backgroundModes: [String] = ["location"],
    locationServicesEnabled: Bool = true
  ) -> BackgroundGeolocation {
    return BackgroundGeolocation(
      locationManager: locationManager,
      backgroundModes: backgroundModes,
      isLocationServicesEnabled: { locationServicesEnabled },
      onLocation: { location in
        self.emittedLocations.append(location)
      },
      onProviderChange: { _ in }
    )
  }

  private func createLocation(
    altitude: CLLocationDistance = 760,
    verticalAccuracy: CLLocationAccuracy = 3,
    course: CLLocationDirection = 90,
    speed: CLLocationSpeed = 12.5,
    simulated: Bool = false,
    timestamp: Date = Date(timeIntervalSince1970: 1_764_400_000)
  ) -> CLLocation {
    return CLLocation(
      coordinate: CLLocationCoordinate2D(latitude: -23.55, longitude: -46.63),
      altitude: altitude,
      horizontalAccuracy: 4.5,
      verticalAccuracy: verticalAccuracy,
      course: course,
      courseAccuracy: 1,
      speed: speed,
      speedAccuracy: 1,
      timestamp: timestamp,
      sourceInfo: CLLocationSourceInformation(softwareSimulationState: simulated, andExternalAccessoryState: false)
    )
  }

  func testMapsEveryAuthorizationStatus() {
    XCTAssertEqual(BackgroundGeolocation.authorizationStatus(.notDetermined), "notDetermined")
    XCTAssertEqual(BackgroundGeolocation.authorizationStatus(.restricted), "restricted")
    XCTAssertEqual(BackgroundGeolocation.authorizationStatus(.denied), "denied")
    XCTAssertEqual(BackgroundGeolocation.authorizationStatus(.authorizedWhenInUse), "whenInUse")
    XCTAssertEqual(BackgroundGeolocation.authorizationStatus(.authorizedAlways), "always")
  }

  func testWritesEveryLocationField() {
    let payload = BackgroundGeolocation.locationPayload(createLocation(simulated: true))

    XCTAssertEqual(payload["latitude"] as? Double, -23.55)
    XCTAssertEqual(payload["longitude"] as? Double, -46.63)
    XCTAssertEqual(payload["accuracy"] as? Double, 4.5)
    XCTAssertEqual(payload["altitude"] as? Double, 760)
    XCTAssertEqual(payload["speed"] as? Double, 12.5)
    XCTAssertEqual(payload["heading"] as? Double, 90)
    XCTAssertEqual(payload["timestamp"] as? Double, 1_764_400_000_000)
    XCTAssertEqual(payload["mock"] as? Bool, true)
  }

  func testWritesNullForInvalidOptionalFields() {
    let payload = BackgroundGeolocation.locationPayload(
      createLocation(verticalAccuracy: -1, course: -1, speed: -1)
    )

    XCTAssertTrue(payload["altitude"] is NSNull)
    XCTAssertTrue(payload["speed"] is NSNull)
    XCTAssertTrue(payload["heading"] is NSNull)
    XCTAssertEqual(payload["mock"] as? Bool, false)
  }

  func testResolvesDeterminedPermissionWithoutPrompting() {
    locationManager.fakeAuthorizationStatus = .authorizedWhenInUse
    let backgroundGeolocation = createBackgroundGeolocation()

    var status: String?
    backgroundGeolocation.requestPermission { status = $0 }

    XCTAssertEqual(status, "whenInUse")
    XCTAssertEqual(locationManager.requestWhenInUseAuthorizationCount, 0)
  }

  func testResolvesPermissionAfterTheUserAnswersThePrompt() {
    let backgroundGeolocation = createBackgroundGeolocation()

    var statuses: [String] = []
    backgroundGeolocation.requestPermission { statuses.append($0) }
    backgroundGeolocation.requestPermission { statuses.append($0) }

    XCTAssertEqual(locationManager.requestWhenInUseAuthorizationCount, 1)
    XCTAssertTrue(statuses.isEmpty)

    locationManager.fakeAuthorizationStatus = .denied
    backgroundGeolocation.locationManagerDidChangeAuthorization(locationManager)

    XCTAssertEqual(statuses, ["denied", "denied"])
  }

  func testKeepsPermissionRequestsPendingWhileUndetermined() {
    let backgroundGeolocation = createBackgroundGeolocation()

    var status: String?
    backgroundGeolocation.requestPermission { status = $0 }
    backgroundGeolocation.locationManagerDidChangeAuthorization(locationManager)

    XCTAssertNil(status)
  }

  func testEmitsProviderChangesWhenAuthorizationChanges() {
    locationManager.fakeAuthorizationStatus = .authorizedAlways

    let emitted = expectation(description: "provider change emitted")
    emitted.assertForOverFulfill = false

    let backgroundGeolocation = BackgroundGeolocation(
      locationManager: locationManager,
      backgroundModes: [],
      isLocationServicesEnabled: { false },
      onLocation: { _ in },
      onProviderChange: { providerState in
        XCTAssertTrue(Thread.isMainThread)
        XCTAssertEqual(providerState["enabled"] as? Bool, false)
        XCTAssertEqual(providerState["status"] as? String, "always")
        emitted.fulfill()
      }
    )

    backgroundGeolocation.locationManagerDidChangeAuthorization(locationManager)

    wait(for: [emitted], timeout: 1)
  }

  func testResolvesTheProviderState() {
    locationManager.fakeAuthorizationStatus = .authorizedWhenInUse
    let backgroundGeolocation = createBackgroundGeolocation(locationServicesEnabled: true)

    let resolved = expectation(description: "provider state resolved")

    backgroundGeolocation.getProviderState { providerState in
      XCTAssertTrue(Thread.isMainThread)
      XCTAssertEqual(providerState["enabled"] as? Bool, true)
      XCTAssertEqual(providerState["status"] as? String, "whenInUse")
      resolved.fulfill()
    }

    wait(for: [resolved], timeout: 1)
  }

  func testRejectsCurrentPositionWithInvalidTimeout() {
    locationManager.fakeAuthorizationStatus = .authorizedWhenInUse
    let backgroundGeolocation = createBackgroundGeolocation()

    var rejectionCodes: [String] = []

    for timeoutMs in [0, Double.nan, Double.infinity] {
      backgroundGeolocation.getCurrentPosition(
        timeoutMs: timeoutMs,
        enableHighAccuracy: true,
        maximumAgeMs: 0,
        resolve: { _ in },
        reject: { code, _ in rejectionCodes.append(code) }
      )
    }

    XCTAssertEqual(rejectionCodes, Array(repeating: BackgroundGeolocation.errorInvalidArgument, count: 3))
    XCTAssertEqual(locationManager.requestLocationCount, 0)
  }

  func testRejectsCurrentPositionWithInvalidMaximumAge() {
    locationManager.fakeAuthorizationStatus = .authorizedWhenInUse
    let backgroundGeolocation = createBackgroundGeolocation()

    var rejectionCodes: [String] = []

    for maximumAgeMs in [-1, Double.nan] {
      backgroundGeolocation.getCurrentPosition(
        timeoutMs: 1000,
        enableHighAccuracy: true,
        maximumAgeMs: maximumAgeMs,
        resolve: { _ in },
        reject: { code, _ in rejectionCodes.append(code) }
      )
    }

    XCTAssertEqual(rejectionCodes, Array(repeating: BackgroundGeolocation.errorInvalidArgument, count: 2))
    XCTAssertEqual(locationManager.requestLocationCount, 0)
  }

  func testRejectsCurrentPositionWithoutPermission() {
    locationManager.fakeAuthorizationStatus = .denied
    let backgroundGeolocation = createBackgroundGeolocation()

    var rejectionCode: String?
    backgroundGeolocation.getCurrentPosition(
      timeoutMs: 1000,
      enableHighAccuracy: true,
      maximumAgeMs: 0,
      resolve: { _ in },
      reject: { code, _ in rejectionCode = code }
    )

    XCTAssertEqual(rejectionCode, BackgroundGeolocation.errorPermissionDenied)
    XCTAssertEqual(locationManager.requestLocationCount, 0)
  }

  func testResolvesCurrentPositionWithTheNextLocation() {
    locationManager.fakeAuthorizationStatus = .authorizedWhenInUse
    let backgroundGeolocation = createBackgroundGeolocation()

    var resolvedLocation: [String: Any]?
    backgroundGeolocation.getCurrentPosition(
      timeoutMs: 1000,
      enableHighAccuracy: true,
      maximumAgeMs: 0,
      resolve: { resolvedLocation = $0 },
      reject: { _, _ in XCTFail("current position should not be rejected") }
    )

    backgroundGeolocation.locationManager(locationManager, didUpdateLocations: [createLocation()])

    XCTAssertEqual(locationManager.requestLocationCount, 1)
    XCTAssertEqual(resolvedLocation?["latitude"] as? Double, -23.55)
    XCTAssertTrue(emittedLocations.isEmpty)
  }

  func testResolvesCurrentPositionWithACachedLocationWithinTheMaximumAge() {
    locationManager.fakeAuthorizationStatus = .authorizedWhenInUse
    locationManager.fakeLocation = createLocation(timestamp: Date(timeIntervalSinceNow: -5))
    let backgroundGeolocation = createBackgroundGeolocation()

    var resolvedLocation: [String: Any]?
    backgroundGeolocation.getCurrentPosition(
      timeoutMs: 1000,
      enableHighAccuracy: true,
      maximumAgeMs: 10000,
      resolve: { resolvedLocation = $0 },
      reject: { _, _ in XCTFail("current position should not be rejected") }
    )

    XCTAssertEqual(resolvedLocation?["longitude"] as? Double, -46.63)
    XCTAssertEqual(locationManager.requestLocationCount, 0)
  }

  func testRequestsANewLocationWhenTheCachedLocationIsOlderThanTheMaximumAge() {
    locationManager.fakeAuthorizationStatus = .authorizedWhenInUse
    locationManager.fakeLocation = createLocation(timestamp: Date(timeIntervalSinceNow: -20))
    let backgroundGeolocation = createBackgroundGeolocation()

    var resolvedLocation: [String: Any]?
    backgroundGeolocation.getCurrentPosition(
      timeoutMs: 1000,
      enableHighAccuracy: true,
      maximumAgeMs: 10000,
      resolve: { resolvedLocation = $0 },
      reject: { _, _ in XCTFail("current position should not be rejected") }
    )

    XCTAssertNil(resolvedLocation)
    XCTAssertEqual(locationManager.requestLocationCount, 1)
  }

  func testRequestsTheAccuracyAskedForTheCurrentPosition() {
    locationManager.fakeAuthorizationStatus = .authorizedWhenInUse
    let backgroundGeolocation = createBackgroundGeolocation()

    backgroundGeolocation.getCurrentPosition(
      timeoutMs: 1000,
      enableHighAccuracy: false,
      maximumAgeMs: 0,
      resolve: { _ in },
      reject: { _, _ in }
    )

    XCTAssertEqual(locationManager.desiredAccuracy, kCLLocationAccuracyHundredMeters)

    backgroundGeolocation.getCurrentPosition(
      timeoutMs: 1000,
      enableHighAccuracy: true,
      maximumAgeMs: 0,
      resolve: { _ in },
      reject: { _, _ in }
    )

    XCTAssertEqual(locationManager.desiredAccuracy, kCLLocationAccuracyBest)
  }

  func testRejectsCurrentPositionWhenNoLocationArrivesBeforeTheTimeout() {
    locationManager.fakeAuthorizationStatus = .authorizedWhenInUse
    let backgroundGeolocation = createBackgroundGeolocation()

    let rejected = expectation(description: "current position rejected")

    backgroundGeolocation.getCurrentPosition(
      timeoutMs: 10,
      enableHighAccuracy: true,
      maximumAgeMs: 0,
      resolve: { _ in XCTFail("current position should not be resolved") },
      reject: { code, _ in
        XCTAssertEqual(code, BackgroundGeolocation.errorTimeout)
        rejected.fulfill()
      }
    )

    wait(for: [rejected], timeout: 1)

    backgroundGeolocation.locationManager(locationManager, didUpdateLocations: [createLocation()])
  }

  func testRejectsCurrentPositionWhenTheLocationRequestFails() {
    locationManager.fakeAuthorizationStatus = .authorizedWhenInUse
    let backgroundGeolocation = createBackgroundGeolocation()

    var rejectionCode: String?
    backgroundGeolocation.getCurrentPosition(
      timeoutMs: 1000,
      enableHighAccuracy: true,
      maximumAgeMs: 0,
      resolve: { _ in },
      reject: { code, _ in rejectionCode = code }
    )

    backgroundGeolocation.locationManager(locationManager, didFailWithError: CLError(.locationUnknown))

    XCTAssertEqual(rejectionCode, BackgroundGeolocation.errorLocationUnavailable)
  }

  func testRejectsCurrentPositionWithPermissionDeniedWhenTheRequestIsDenied() {
    locationManager.fakeAuthorizationStatus = .authorizedWhenInUse
    let backgroundGeolocation = createBackgroundGeolocation()

    var rejectionCode: String?
    backgroundGeolocation.getCurrentPosition(
      timeoutMs: 1000,
      enableHighAccuracy: true,
      maximumAgeMs: 0,
      resolve: { _ in },
      reject: { code, _ in rejectionCode = code }
    )

    backgroundGeolocation.locationManager(locationManager, didFailWithError: CLError(.denied))

    XCTAssertEqual(rejectionCode, BackgroundGeolocation.errorPermissionDenied)
  }

  func testIgnoresTransientFailuresWhileTracking() {
    locationManager.fakeAuthorizationStatus = .authorizedWhenInUse
    let backgroundGeolocation = createBackgroundGeolocation()

    backgroundGeolocation.start(intervalMs: 1000, distanceFilterMeters: 0, resolve: {}, reject: { _, _ in })

    var rejectionCode: String?
    backgroundGeolocation.getCurrentPosition(
      timeoutMs: 1000,
      enableHighAccuracy: true,
      maximumAgeMs: 0,
      resolve: { _ in },
      reject: { code, _ in rejectionCode = code }
    )

    backgroundGeolocation.locationManager(locationManager, didFailWithError: CLError(.locationUnknown))

    XCTAssertNil(rejectionCode)
  }

  func testRejectsStartWithInvalidOptions() {
    locationManager.fakeAuthorizationStatus = .authorizedWhenInUse
    let backgroundGeolocation = createBackgroundGeolocation()

    var rejectionCodes: [String] = []
    backgroundGeolocation.start(
      intervalMs: 0, distanceFilterMeters: 0, resolve: {}, reject: { code, _ in rejectionCodes.append(code) })
    backgroundGeolocation.start(
      intervalMs: 1000, distanceFilterMeters: -1, resolve: {}, reject: { code, _ in rejectionCodes.append(code) })

    XCTAssertEqual(
      rejectionCodes, [BackgroundGeolocation.errorInvalidArgument, BackgroundGeolocation.errorInvalidArgument])
    XCTAssertEqual(locationManager.startUpdatingLocationCount, 0)
  }

  func testRejectsStartWithoutPermission() {
    locationManager.fakeAuthorizationStatus = .notDetermined
    let backgroundGeolocation = createBackgroundGeolocation()

    var rejectionCode: String?
    backgroundGeolocation.start(
      intervalMs: 1000, distanceFilterMeters: 0, resolve: {}, reject: { code, _ in rejectionCode = code })

    XCTAssertEqual(rejectionCode, BackgroundGeolocation.errorPermissionDenied)
    XCTAssertEqual(locationManager.startUpdatingLocationCount, 0)
  }

  func testRejectsStartWithoutTheLocationBackgroundMode() {
    locationManager.fakeAuthorizationStatus = .authorizedWhenInUse
    let backgroundGeolocation = createBackgroundGeolocation(backgroundModes: ["remote-notification"])

    var rejectionCode: String?
    backgroundGeolocation.start(
      intervalMs: 1000, distanceFilterMeters: 0, resolve: {}, reject: { code, _ in rejectionCode = code })

    XCTAssertEqual(rejectionCode, BackgroundGeolocation.errorStartFailed)
    XCTAssertEqual(locationManager.startUpdatingLocationCount, 0)
  }

  func testConfiguresNavigationTrackingWhenStarted() {
    locationManager.fakeAuthorizationStatus = .authorizedWhenInUse
    let backgroundGeolocation = createBackgroundGeolocation()

    var resolved = false
    backgroundGeolocation.start(
      intervalMs: 1000, distanceFilterMeters: 0, resolve: { resolved = true }, reject: { _, _ in })

    XCTAssertTrue(resolved)
    XCTAssertEqual(locationManager.startUpdatingLocationCount, 1)
    XCTAssertEqual(locationManager.desiredAccuracy, kCLLocationAccuracyBestForNavigation)
    XCTAssertEqual(locationManager.distanceFilter, kCLDistanceFilterNone)
    XCTAssertEqual(locationManager.activityType, .automotiveNavigation)
    XCTAssertFalse(locationManager.pausesLocationUpdatesAutomatically)
    XCTAssertTrue(locationManager.allowsBackgroundLocationUpdates)
    XCTAssertTrue(locationManager.showsBackgroundLocationIndicator)
  }

  func testAppliesThePositiveDistanceFilter() {
    locationManager.fakeAuthorizationStatus = .authorizedAlways
    let backgroundGeolocation = createBackgroundGeolocation()

    backgroundGeolocation.start(intervalMs: 1000, distanceFilterMeters: 15, resolve: {}, reject: { _, _ in })

    XCTAssertEqual(locationManager.distanceFilter, 15)
  }

  func testEmitsLocationsOnlyWhileTracking() {
    locationManager.fakeAuthorizationStatus = .authorizedWhenInUse
    let backgroundGeolocation = createBackgroundGeolocation()

    backgroundGeolocation.locationManager(locationManager, didUpdateLocations: [createLocation()])
    backgroundGeolocation.start(intervalMs: 1000, distanceFilterMeters: 0, resolve: {}, reject: { _, _ in })
    backgroundGeolocation.locationManager(
      locationManager, didUpdateLocations: [createLocation(), createLocation(simulated: true)])
    backgroundGeolocation.locationManager(locationManager, didUpdateLocations: [])
    backgroundGeolocation.stop()
    backgroundGeolocation.locationManager(locationManager, didUpdateLocations: [createLocation()])

    XCTAssertEqual(emittedLocations.count, 1)
    XCTAssertEqual(emittedLocations.first?["mock"] as? Bool, true)
  }

  func testStopsUpdatesOnlyWhenTracking() {
    locationManager.fakeAuthorizationStatus = .authorizedWhenInUse
    let backgroundGeolocation = createBackgroundGeolocation()

    backgroundGeolocation.stop()
    backgroundGeolocation.start(intervalMs: 1000, distanceFilterMeters: 0, resolve: {}, reject: { _, _ in })
    backgroundGeolocation.stop()
    backgroundGeolocation.stop()

    XCTAssertEqual(locationManager.stopUpdatingLocationCount, 1)
    XCTAssertFalse(locationManager.allowsBackgroundLocationUpdates)
  }

  func testInvalidateStopsTrackingAndRejectsPendingRequests() {
    locationManager.fakeAuthorizationStatus = .authorizedWhenInUse
    let backgroundGeolocation = createBackgroundGeolocation()

    backgroundGeolocation.start(intervalMs: 1000, distanceFilterMeters: 0, resolve: {}, reject: { _, _ in })

    var rejectionCode: String?
    backgroundGeolocation.getCurrentPosition(
      timeoutMs: 1000,
      enableHighAccuracy: true,
      maximumAgeMs: 0,
      resolve: { _ in },
      reject: { code, _ in rejectionCode = code }
    )

    backgroundGeolocation.invalidate()

    XCTAssertEqual(rejectionCode, BackgroundGeolocation.errorLocationUnavailable)
    XCTAssertEqual(locationManager.stopUpdatingLocationCount, 1)
  }
}
