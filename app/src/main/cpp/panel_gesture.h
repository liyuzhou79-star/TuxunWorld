#pragma once

// Slider-vs-scroll gesture arbitration (v1.16.0), mirrored by
// GestureLogic.kt for the fallback settings page: a touch starting
// on a slider changes nothing until its direction is known.
// Horizontal-dominant movement drags the slider; vertical-dominant
// movement scrolls and leaves the value untouched; a tap still sets.

#include <cmath>

namespace tuxun_gesture {

enum Intent { kUndecided = 0, kSlider = 1, kScroll = 2 };

// Horizontal must beat vertical by this factor to own the touch.
constexpr float kHorizontalRatio = 1.4f;

inline int decide(float dx, float dy, float slopPx) {
    const float ax = std::fabs(dx);
    const float ay = std::fabs(dy);
    if (ax <= slopPx && ay <= slopPx) return kUndecided;
    return ax > ay * kHorizontalRatio ? kSlider : kScroll;
}

}  // namespace tuxun_gesture
