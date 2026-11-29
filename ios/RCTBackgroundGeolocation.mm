#import "RCTBackgroundGeolocation.h"

#import <CoreLocation/CoreLocation.h>

#if __has_include(<react_native_background_geolocation/react_native_background_geolocation-Swift.h>)
#import <react_native_background_geolocation/react_native_background_geolocation-Swift.h>
#else
#import "react_native_background_geolocation-Swift.h"
#endif

@implementation RCTBackgroundGeolocation {
  BackgroundGeolocation *_backgroundGeolocation;
}

+ (NSString *)moduleName {
  return @"NativeBackgroundGeolocation";
}

+ (BOOL)requiresMainQueueSetup {
  return YES;
}

- (instancetype)init {
  if (self = [super init]) {
    __weak RCTBackgroundGeolocation *weakSelf = self;

    _backgroundGeolocation = [[BackgroundGeolocation alloc]
        initWithOnLocation:^(NSDictionary<NSString *, id> *location) {
          [weakSelf emitOnLocation:location];
        }
        onProviderChange:^(NSDictionary<NSString *, id> *providerState) {
          [weakSelf emitOnProviderChange:providerState];
        }];
  }

  return self;
}

- (dispatch_queue_t)methodQueue {
  return dispatch_get_main_queue();
}

- (std::shared_ptr<facebook::react::TurboModule>)getTurboModule:
    (const facebook::react::ObjCTurboModule::InitParams &)params {
  return std::make_shared<facebook::react::NativeBackgroundGeolocationSpecJSI>(params);
}

- (void)requestPermission:(RCTPromiseResolveBlock)resolve reject:(RCTPromiseRejectBlock)reject {
  [_backgroundGeolocation requestPermissionWithResolve:^(NSString *status) {
    resolve(status);
  }];
}

- (void)getProviderState:(RCTPromiseResolveBlock)resolve reject:(RCTPromiseRejectBlock)reject {
  [_backgroundGeolocation getProviderStateWithResolve:^(NSDictionary<NSString *, id> *providerState) {
    resolve(providerState);
  }];
}

- (void)getCurrentPosition:(JS::NativeBackgroundGeolocation::PositionOptions &)options
                   resolve:(RCTPromiseResolveBlock)resolve
                    reject:(RCTPromiseRejectBlock)reject {
  [_backgroundGeolocation getCurrentPositionWithTimeoutMs:options.timeout()
      enableHighAccuracy:options.enableHighAccuracy()
      maximumAgeMs:options.maximumAge()
      resolve:^(NSDictionary<NSString *, id> *location) {
        resolve(location);
      }
      reject:^(NSString *code, NSString *message) {
        reject(code, message, nil);
      }];
}

- (void)start:(JS::NativeBackgroundGeolocation::TrackingOptions &)options
      resolve:(RCTPromiseResolveBlock)resolve
       reject:(RCTPromiseRejectBlock)reject {
  [_backgroundGeolocation startWithIntervalMs:options.intervalMs()
      distanceFilterMeters:options.distanceFilterMeters()
      resolve:^{
        resolve(nil);
      }
      reject:^(NSString *code, NSString *message) {
        reject(code, message, nil);
      }];
}

- (void)stop:(RCTPromiseResolveBlock)resolve reject:(RCTPromiseRejectBlock)reject {
  [_backgroundGeolocation stop];

  resolve(nil);
}

- (void)invalidate {
  [_backgroundGeolocation invalidate];
}

@end
