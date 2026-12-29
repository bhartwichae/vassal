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

import java.util.Objects;

/**
 * A recognized gesture. Coordinates are screen coordinates in AWT logical pixels, times are on the
 * {@code System.nanoTime()} base.
 */
public sealed interface Gesture {

  /** The phase of a continuous gesture. */
  enum Phase {
    /** The gesture started. */
    BEGIN,
    /** The gesture continues. */
    UPDATE,
    /** The gesture finished normally. */
    END,
    /** The gesture was abandoned; its effects should be undone if possible. */
    CANCEL
  }

  /**
   * Returns the time of the gesture event.
   *
   * @return time on the {@code System.nanoTime()} base
   */
  long timeNanos();

  /**
   * Tells whether Swing has already seen the gesture's input as mouse events.
   *
   * @return true if any finger in the gesture was already delivered to Swing as mouse events
   */
  boolean pointerEmulated();

  /**
   * A single short touch without movement.
   *
   * @param x screen x of the touch
   * @param y screen y of the touch
   * @param timeNanos time of the lift
   * @param pointerEmulated see {@link Gesture#pointerEmulated()}
   */
  record Tap(double x, double y, long timeNanos, boolean pointerEmulated) implements Gesture {
    /**
     * Validates the coordinates.
     *
     * @throws IllegalArgumentException if a coordinate is not finite
     */
    public Tap {
      requireFinite(x, y);
    }
  }

  /**
   * A second tap close to the first one in place and time. It always follows a {@link Tap}.
   *
   * @param x screen x of the second touch
   * @param y screen y of the second touch
   * @param timeNanos time of the second lift
   * @param pointerEmulated see {@link Gesture#pointerEmulated()}
   */
  record DoubleTap(double x, double y, long timeNanos, boolean pointerEmulated) implements Gesture {
    /**
     * Validates the coordinates.
     *
     * @throws IllegalArgumentException if a coordinate is not finite
     */
    public DoubleTap {
      requireFinite(x, y);
    }
  }

  /**
   * A touch held in place.
   *
   * @param phase BEGIN when the hold time is reached, END on lift, CANCEL on movement or a second finger
   * @param x screen x of the current position
   * @param y screen y of the current position
   * @param timeNanos time of this phase
   * @param pointerEmulated see {@link Gesture#pointerEmulated()}
   */
  record LongPress(Phase phase, double x, double y, long timeNanos, boolean pointerEmulated) implements Gesture {
    /**
     * Validates the arguments.
     *
     * @throws NullPointerException if {@code phase} is null
     * @throws IllegalArgumentException if a coordinate is not finite
     */
    public LongPress {
      Objects.requireNonNull(phase, "phase");
      requireFinite(x, y);
    }
  }

  /**
   * One finger moved beyond the tap slop.
   *
   * @param phase phase of the drag
   * @param startX screen x where the finger went down
   * @param startY screen y where the finger went down
   * @param x current screen x
   * @param y current screen y
   * @param timeNanos time of this phase
   * @param pointerEmulated see {@link Gesture#pointerEmulated()}
   */
  record Drag(Phase phase, double startX, double startY, double x, double y, long timeNanos,
              boolean pointerEmulated) implements Gesture {
    /**
     * Validates the arguments.
     *
     * @throws NullPointerException if {@code phase} is null
     * @throws IllegalArgumentException if a coordinate is not finite
     */
    public Drag {
      Objects.requireNonNull(phase, "phase");
      requireFinite(startX, startY);
      requireFinite(x, y);
    }
  }

  /**
   * Two fingers moved together.
   *
   * @param phase phase of the pan
   * @param dx change of the centroid x since the last Pan event (for BEGIN: since the second finger went down)
   * @param dy change of the centroid y since the last Pan event (for BEGIN: since the second finger went down)
   * @param centroidX current centroid x of the two fingers
   * @param centroidY current centroid y of the two fingers
   * @param timeNanos time of this phase
   * @param pointerEmulated see {@link Gesture#pointerEmulated()}
   */
  record Pan(Phase phase, double dx, double dy, double centroidX, double centroidY, long timeNanos,
             boolean pointerEmulated) implements Gesture {
    /**
     * Validates the arguments.
     *
     * @throws NullPointerException if {@code phase} is null
     * @throws IllegalArgumentException if a value is not finite
     */
    public Pan {
      Objects.requireNonNull(phase, "phase");
      requireFinite(dx, dy);
      requireFinite(centroidX, centroidY);
    }
  }

  /**
   * Two fingers moved apart or together.
   *
   * @param phase phase of the pinch
   * @param scale distance between the fingers now, divided by the distance at BEGIN (1.0 at BEGIN)
   * @param centroidX current centroid x of the two fingers
   * @param centroidY current centroid y of the two fingers
   * @param timeNanos time of this phase
   * @param pointerEmulated see {@link Gesture#pointerEmulated()}
   */
  record Pinch(Phase phase, double scale, double centroidX, double centroidY, long timeNanos,
               boolean pointerEmulated) implements Gesture {
    /**
     * Validates the arguments.
     *
     * @throws NullPointerException if {@code phase} is null
     * @throws IllegalArgumentException if {@code scale} is not finite and positive, or a coordinate is not finite
     */
    public Pinch {
      Objects.requireNonNull(phase, "phase");
      if (!Double.isFinite(scale) || scale <= 0) {
        throw new IllegalArgumentException("scale must be finite and positive: " + scale);
      }
      requireFinite(centroidX, centroidY);
    }
  }

  /**
   * Checks that both values are finite.
   *
   * @param a first value
   * @param b second value
   * @throws IllegalArgumentException if a value is NaN or infinite
   */
  private static void requireFinite(double a, double b) {
    if (!Double.isFinite(a) || !Double.isFinite(b)) {
      throw new IllegalArgumentException("values must be finite: " + a + ", " + b);
    }
  }
}
