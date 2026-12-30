/*
 *
 * Copyright (c) 2026 by The VASSAL Development Team
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Library General Public
 * License (LGPL) as published by the Free Software Foundation.
 *
 * This library is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Library General Public License for more details.
 *
 * You should have received a copy of the GNU Library General Public
 * License along with this library; if not, copies are available
 * at http://www.opensource.org.
 */
package VASSAL.touch.gesture;

/**
 * Thresholds for {@link GestureRecognizer}. Distances are in AWT logical pixels.
 * See docs/touch/DESIGN.md section 4 for the reasons behind the defaults.
 *
 * @param tapSlopPx how far a finger may move from its down point and still be a tap or long press
 * @param doubleTapDistancePx how far the second tap may land from the first
 * @param doubleTapIntervalMillis how long after the first lift the second tap may start
 * @param longPressMillis how long a finger must be held for a long press
 * @param pinchMinSpanChangePx how much the distance between two fingers must change to start a pinch
 * @param panMinMovePx how far the centroid of two fingers must move to start a pan
 */
public record GestureConfig(double tapSlopPx, double doubleTapDistancePx, long doubleTapIntervalMillis,
                            long longPressMillis, double pinchMinSpanChangePx, double panMinMovePx) {

  /**
   * The longest allowed duration: one hour. It keeps every deadline far from overflowing a {@code long} of nanoseconds.
   */
  public static final long MAX_DURATION_MILLIS = 3_600_000L;

  /**
   * Validates the thresholds.
   *
   * @throws IllegalArgumentException if a value is not finite and positive,
   *     or a duration is above {@link #MAX_DURATION_MILLIS}
   */
  public GestureConfig {
    requirePositive(tapSlopPx, "tapSlopPx");
    requirePositive(doubleTapDistancePx, "doubleTapDistancePx");
    requirePositive(pinchMinSpanChangePx, "pinchMinSpanChangePx");
    requirePositive(panMinMovePx, "panMinMovePx");
    requireDuration(doubleTapIntervalMillis, "doubleTapIntervalMillis");
    requireDuration(longPressMillis, "longPressMillis");
  }

  /**
   * Returns the default thresholds: slop 20 px, double tap 40 px and 400 ms, long press 600 ms, pinch and pan 20 px.
   *
   * @return the defaults
   */
  public static GestureConfig defaults() {
    return new GestureConfig(20, 40, 400, 600, 20, 20);
  }

  private static void requireDuration(long millis, String name) {
    if (millis <= 0 || millis > MAX_DURATION_MILLIS) {
      throw new IllegalArgumentException(
        name + " must be positive and at most " + MAX_DURATION_MILLIS + " ms: " + millis);
    }
  }

  private static void requirePositive(double value, String name) {
    if (!Double.isFinite(value) || value <= 0) {
      throw new IllegalArgumentException(name + " must be finite and positive: " + value);
    }
  }
}
