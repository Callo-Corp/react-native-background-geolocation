import CoreLocation
import Foundation

@objcMembers
public final class BackgroundGeolocation: NSObject, CLLocationManagerDelegate {
  public static let errorInvalidArgument = "E_INVALID_ARGUMENT"
  public static let errorPermissionDenied = "E_PERMISSION_DENIED"
  public static let errorLocationUnavailable = "E_LOCATION_UNAVAILABLE"
  public static let errorTimeout = "E_TIMEOUT"
  public static let errorStartFailed = "E_START_FAILED"

  private struct PositionRequest {
    let resolve: ([String: Any]) -> Void
    let reject: (String, String) -> Void
    let timeout: DispatchWorkItem
  }

  private let locationManager: CLLocationManager
  private let backgroundModes: [String]
  private let isLocationServicesEnabled: () -> Bool
  private let onLocation: ([String: Any]) -> Void
  private let onProviderChange: ([String: Any]) -> Void

  private var permissionRequests: [(String) -> Void] = []
  private var positionRequests: [UUID: PositionRequest] = [:]
  private var tracking = false

  @objc(initWithOnLocation:onProviderChange:)
  public convenience init(
    onLocation: @escaping ([String: Any]) -> Void,
    onProviderChange: @escaping ([String: Any]) -> Void
  ) {
    self.init(
      locationManager: CLLocationManager(),
      backgroundModes: Bundle.main.object(forInfoDictionaryKey: "UIBackgroundModes") as? [String] ?? [],
      isLocationServicesEnabled: CLLocationManager.locationServicesEnabled,
      onLocation: onLocation,
      onProviderChange: onProviderChange
    )
  }

  init(
    locationManager: CLLocationManager,
    backgroundModes: [String],
    isLocationServicesEnabled: @escaping () -> Bool,
    onLocation: @escaping ([String: Any]) -> Void,
    onProviderChange: @escaping ([String: Any]) -> Void
  ) {
    self.locationManager = locationManager
    self.backgroundModes = backgroundModes
    self.isLocationServicesEnabled = isLocationServicesEnabled
    self.onLocation = onLocation
    self.onProviderChange = onProviderChange

    super.init()

    locationManager.delegate = self
  }

  @objc(requestPermissionWithResolve:)
  public func requestPermission(resolve: @escaping (String) -> Void) {
    if locationManager.authorizationStatus != .notDetermined {
      resolve(Self.authorizationStatus(locationManager.authorizationStatus))

      return
    }

    permissionRequests.append(resolve)

    if permissionRequests.count == 1 {
      locationManager.requestWhenInUseAuthorization()
    }
  }

  @objc(getProviderStateWithResolve:)
  public func getProviderState(resolve: @escaping ([String: Any]) -> Void) {
    let status = Self.authorizationStatus(locationManager.authorizationStatus)

    DispatchQueue.global(qos: .userInitiated).async {
      let enabled = self.isLocationServicesEnabled()

      DispatchQueue.main.async {
        resolve(["enabled": enabled, "status": status])
      }
    }
  }

  @objc(getCurrentPositionWithTimeoutMs:enableHighAccuracy:maximumAgeMs:resolve:reject:)
  public func getCurrentPosition(
    timeoutMs: Double,
    enableHighAccuracy: Bool,
    maximumAgeMs: Double,
    resolve: @escaping ([String: Any]) -> Void,
    reject: @escaping (String, String) -> Void
  ) {
    if !timeoutMs.isFinite || timeoutMs < 1 {
      reject(Self.errorInvalidArgument, "timeout must be a finite number of at least 1")

      return
    }

    if maximumAgeMs.isNaN || maximumAgeMs < 0 {
      reject(Self.errorInvalidArgument, "maximumAge must not be negative")

      return
    }

    if !isAuthorized() {
      reject(Self.errorPermissionDenied, "Location permission is not granted")

      return
    }

    let cachedLocation = locationManager.location

    if let cachedLocation, -cachedLocation.timestamp.timeIntervalSinceNow * 1000 <= maximumAgeMs {
      resolve(Self.locationPayload(cachedLocation))

      return
    }

    let requestID = UUID()

    let timeout = DispatchWorkItem { [weak self] in
      guard let request = self?.positionRequests.removeValue(forKey: requestID) else {
        return
      }

      request.reject(Self.errorTimeout, "Location request timed out")
    }

    positionRequests[requestID] = PositionRequest(resolve: resolve, reject: reject, timeout: timeout)

    DispatchQueue.main.asyncAfter(deadline: .now() + timeoutMs / 1000, execute: timeout)

    if !tracking {
      locationManager.desiredAccuracy = enableHighAccuracy ? kCLLocationAccuracyBest : kCLLocationAccuracyHundredMeters
    }

    locationManager.requestLocation()
  }

  @objc(startWithIntervalMs:distanceFilterMeters:resolve:reject:)
  public func start(
    intervalMs: Double,
    distanceFilterMeters: Double,
    resolve: @escaping () -> Void,
    reject: @escaping (String, String) -> Void
  ) {
    if intervalMs < 1 {
      reject(Self.errorInvalidArgument, "intervalMs must be at least 1")

      return
    }

    if distanceFilterMeters < 0 {
      reject(Self.errorInvalidArgument, "distanceFilterMeters must not be negative")

      return
    }

    if !isAuthorized() {
      reject(Self.errorPermissionDenied, "Location permission is not granted")

      return
    }

    if !backgroundModes.contains("location") {
      reject(Self.errorStartFailed, "UIBackgroundModes in Info.plist must include location")

      return
    }

    locationManager.desiredAccuracy = kCLLocationAccuracyBestForNavigation
    locationManager.distanceFilter = distanceFilterMeters > 0 ? distanceFilterMeters : kCLDistanceFilterNone
    locationManager.activityType = .automotiveNavigation
    locationManager.pausesLocationUpdatesAutomatically = false
    locationManager.allowsBackgroundLocationUpdates = true
    locationManager.showsBackgroundLocationIndicator = true

    tracking = true
    locationManager.startUpdatingLocation()

    resolve()
  }

  public func stop() {
    if !tracking {
      return
    }

    tracking = false
    locationManager.stopUpdatingLocation()
    locationManager.allowsBackgroundLocationUpdates = false
  }

  public func invalidate() {
    stop()

    for request in positionRequests.values {
      request.timeout.cancel()
      request.reject(Self.errorLocationUnavailable, "Location module was invalidated")
    }

    positionRequests.removeAll()
    permissionRequests.removeAll()
  }

  public func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
    let status = Self.authorizationStatus(manager.authorizationStatus)

    if manager.authorizationStatus != .notDetermined {
      let requests = permissionRequests
      permissionRequests.removeAll()

      for resolve in requests {
        resolve(status)
      }
    }

    DispatchQueue.global(qos: .utility).async {
      let enabled = self.isLocationServicesEnabled()

      DispatchQueue.main.async {
        self.onProviderChange(["enabled": enabled, "status": status])
      }
    }
  }

  public func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
    guard let location = locations.last else {
      return
    }

    let payload = Self.locationPayload(location)

    let requests = positionRequests.values
    positionRequests.removeAll()

    for request in requests {
      request.timeout.cancel()
      request.resolve(payload)
    }

    if tracking {
      onLocation(payload)
    }
  }

  public func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
    if positionRequests.isEmpty {
      return
    }

    if tracking && (error as? CLError)?.code == .locationUnknown {
      return
    }

    let code = (error as? CLError)?.code == .denied ? Self.errorPermissionDenied : Self.errorLocationUnavailable

    let requests = positionRequests.values
    positionRequests.removeAll()

    for request in requests {
      request.timeout.cancel()
      request.reject(code, error.localizedDescription)
    }
  }

  private func isAuthorized() -> Bool {
    let status = locationManager.authorizationStatus

    return status == .authorizedWhenInUse || status == .authorizedAlways
  }

  static func authorizationStatus(_ status: CLAuthorizationStatus) -> String {
    switch status {
    case .notDetermined:
      return "notDetermined"
    case .restricted:
      return "restricted"
    case .denied:
      return "denied"
    case .authorizedWhenInUse:
      return "whenInUse"
    case .authorizedAlways:
      return "always"
    @unknown default:
      return "denied"
    }
  }

  static func locationPayload(_ location: CLLocation) -> [String: Any] {
    return [
      "latitude": location.coordinate.latitude,
      "longitude": location.coordinate.longitude,
      "accuracy": location.horizontalAccuracy,
      "altitude": location.verticalAccuracy >= 0 ? location.altitude : NSNull(),
      "speed": location.speed >= 0 ? location.speed : NSNull(),
      "heading": location.course >= 0 ? location.course : NSNull(),
      "timestamp": location.timestamp.timeIntervalSince1970 * 1000,
      "mock": location.sourceInformation?.isSimulatedBySoftware ?? false,
    ]
  }
}
