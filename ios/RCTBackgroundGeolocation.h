#import <Foundation/Foundation.h>
#import <RNBackgroundGeolocationSpec/RNBackgroundGeolocationSpec.h>
#import <React/RCTInvalidating.h>

NS_ASSUME_NONNULL_BEGIN

@interface RCTBackgroundGeolocation
    : NativeBackgroundGeolocationSpecBase <NativeBackgroundGeolocationSpec, RCTInvalidating>

@end

NS_ASSUME_NONNULL_END
