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
package VASSAL.touch.integration;

import VASSAL.build.module.Map;
import VASSAL.touch.api.Gesture;
import VASSAL.touch.api.GestureHandler;
import VASSAL.touch.api.TouchEvent;

import java.awt.Point;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.function.IntSupplier;

/**
 * Turns the gestures of one window into VASSAL actions (DESIGN.md §6, mode A).
 *
 * <p>It acts only where the mouse events that the OS already sent lack something. Synthetic mouse events go through
 * {@link Map#mouseReleased} only. They are posted to the event thread's queue, not sent at once, and one that is due
 * while a real button is down on the view is dropped (DECISIONS.md, "Bridge rules that DESIGN.md §6 leaves open").</p>
 *
 * <p>Every method runs on the Swing event thread.</p>
 */
final class TouchGestureBridge implements GestureHandler {

  /**
   * A map that a gesture can act on.
   *
   * @param map the map
   * @param mouse follows the real mouse events of the map's view
   */
  record Target(Map map, RealMouse mouse) {
  }

  /**
   * Creates the bridge for one window.
   *
   * @param targetAt finds the map whose view is at a screen point, or null if there is none
   * @param eventThread runs a task on the Swing event thread after the current event
   * @param dragThreshold VASSAL's drag threshold in pixels
   */
  TouchGestureBridge(Function<Point, Target> targetAt, Executor eventThread, IntSupplier dragThreshold) {
    throw new UnsupportedOperationException();
  }

  /**
   * Follows the raw touch stream. Call it with each event before the recognizer gets that event. It keeps the first finger's
   * DOWN point and whether that finger passed the drag threshold; a CANCEL drops what is pending.
   *
   * @param e the event the recognizer gets next
   */
  void beforeEvent(TouchEvent e) {
    throw new UnsupportedOperationException();
  }

  /** Drops every synthetic mouse event and zoom step that is posted but has not run yet. */
  void dropPending() {
    throw new UnsupportedOperationException();
  }

  /**
   * Does the VASSAL action for a gesture. A {@code RuntimeException} on the way, also from a posted action, is logged
   * and not thrown.
   *
   * @param gesture the gesture
   */
  @Override
  public void onGesture(Gesture gesture) {
    throw new UnsupportedOperationException();
  }
}
