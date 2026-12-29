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
package VASSAL.touch.api;

/**
 * One finger on the touch surface.
 *
 * @param id touch id, not negative, unique while the finger is down; it may be reused afterwards
 * @param x screen x in AWT logical pixels (the space of {@code MouseEvent.getXOnScreen()})
 * @param y screen y in AWT logical pixels
 * @param pointerEmulated true if the OS has already delivered this touch to Swing as mouse events
 */
public record TouchPoint(int id, double x, double y, boolean pointerEmulated) {

  /**
   * Validates the point.
   *
   * @throws IllegalArgumentException if {@code id} is negative or a coordinate is not finite
   */
  public TouchPoint {
    if (id < 0) {
      throw new IllegalArgumentException("id must not be negative: " + id);
    }
    if (!Double.isFinite(x) || !Double.isFinite(y)) {
      throw new IllegalArgumentException("coordinates must be finite: " + x + ", " + y);
    }
  }
}
