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
import VASSAL.touch.api.TouchSource;

import java.awt.Component;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Connects a {@link TouchSource} to the maps: the entry point of touch support (DESIGN.md §6).
 *
 * <p>While the global preference {@link #TOUCH_ENABLED} is off, which is the default, it does nothing at all. While it is
 * on, the first map loads the sources and starts the best one that is available (DESIGN.md §5.1). If there is none,
 * or it does not start, that is logged and the maps keep their mouse behaviour.</p>
 *
 * <p>Every method runs on the Swing event thread. The source may deliver its events on any thread.</p>
 */
public final class TouchSupport {

  /** Key of the global preference that turns touch on. Off if the value is missing. */
  public static final String TOUCH_ENABLED = "touchEnabled"; //NON-NLS

  /** Runs a task once after a delay, on the Swing event thread. */
  @FunctionalInterface
  interface Scheduler {
    /**
     * Schedules a task.
     *
     * @param delayMillis the delay in milliseconds, 0 or more
     * @param task the task
     * @return cancels the task; harmless if it already ran
     */
    Runnable schedule(long delayMillis, Runnable task);
  }

  /**
   * What this class needs from outside. Tests replace it, so they need no preference, services file, clock, window or
   * event thread.
   *
   * @param enabled reads {@link #TOUCH_ENABLED}
   * @param sources loads every registered source; called only while touch is on
   * @param eventThread runs a task on the Swing event thread after the current event
   * @param scheduler starts the gesture timer
   * @param nanoTime the clock of {@code TouchEvent.timeNanos()}
   * @param windowOf finds the window that a map view is showing in, or null if there is none
   * @param dragThreshold VASSAL's drag threshold in pixels
   */
  record Environment(BooleanSupplier enabled, Supplier<List<TouchSource>> sources, Executor eventThread,
                     Scheduler scheduler, LongSupplier nanoTime, Function<Component, Object> windowOf,
                     IntSupplier dragThreshold) {
  }

  /**
   * Creates an instance that nothing else shares.
   *
   * @param env the outside world
   */
  TouchSupport(Environment env) {
    throw new UnsupportedOperationException();
  }

  /**
   * Gives a map touch support if touch is on. {@code Map.addTo} calls this once per map. It never throws a
   * {@code RuntimeException}, so a touch problem cannot stop a map from loading.
   *
   * @param map the map
   */
  public static void register(Map map) {
    throw new UnsupportedOperationException();
  }

  /**
   * Does what {@link #register(Map)} does, on this instance. If the map's view is showing in a window, the source is
   * attached to that window now. After that, every hierarchy event of the view compares {@code windowOf} with the
   * windows attached so far, and attaches or detaches the source.
   *
   * @param map the map
   */
  void add(Map map) {
    throw new UnsupportedOperationException();
  }
}
