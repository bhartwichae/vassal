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
import java.util.function.Consumer;

/**
 * A provider of raw touch events, one implementation per OS, registered through {@code ServiceLoader}.
 * Lifecycle: {@link #probe()}, {@link #start(Consumer)}, {@link #attach(Object)} per map window,
 * {@link #detach(Object)}, {@link #stop()}.
 */
public interface TouchSource {

  /** Why a source is not available. */
  enum Reason {
    /** The source is available. */
    NONE,
    /** The source does not support this operating system. */
    UNSUPPORTED_OS,
    /** The source does not support the running AWT toolkit. */
    UNSUPPORTED_TOOLKIT,
    /** No touch device was found. */
    NO_TOUCH_DEVICE,
    /** A required native library could not be loaded. */
    NATIVE_LIBRARY_MISSING,
    /** The probe failed for another reason. */
    FAILED
  }

  /**
   * The result of {@link TouchSource#probe()}.
   *
   * @param available true if the source can be started
   * @param reason {@link Reason#NONE} if available, otherwise why not
   * @param detail technical detail for the log only, never shown to the user; may be empty
   */
  record Availability(boolean available, Reason reason, String detail) {

    /**
     * Validates the arguments.
     *
     * @throws NullPointerException if {@code reason} or {@code detail} is null
     * @throws IllegalArgumentException if {@code available} does not match {@code reason == NONE}
     */
    public Availability {
      Objects.requireNonNull(reason, "reason");
      Objects.requireNonNull(detail, "detail");
      if (available != (reason == Reason.NONE)) {
        throw new IllegalArgumentException("available " + available + " does not match reason " + reason);
      }
    }

    /**
     * Returns an available result.
     *
     * @return availability with reason {@link Reason#NONE}
     */
    public static Availability yes() {
      return new Availability(true, Reason.NONE, "");
    }

    /**
     * Returns an unavailable result.
     *
     * @param reason why the source is not available; not {@link Reason#NONE}
     * @param detail technical detail for the log
     * @return availability that is not available
     */
    public static Availability no(Reason reason, String detail) {
      return new Availability(false, reason, detail);
    }
  }

  /**
   * Returns the source's id, for example {@code "linux-emulated"}.
   *
   * @return a stable id for logs and preferences
   */
  String id();

  /**
   * Returns the source's priority. Among available sources the highest wins.
   *
   * @return the priority
   */
  int priority();

  /**
   * Checks whether the source can run. Cheap, without side effects, callable on any thread.
   *
   * @return the availability
   */
  Availability probe();

  /**
   * Starts delivering events. The sink may be called on any thread.
   *
   * @param sink receives every touch event in order
   * @throws IllegalStateException if {@link #probe()} does not report the source as available
   */
  void start(Consumer<TouchEvent> sink);

  /**
   * Starts listening on a window. May be called for several windows.
   *
   * @param awtWindow a {@code java.awt.Window} that shows a map
   */
  void attach(Object awtWindow);

  /**
   * Stops listening on a window.
   *
   * @param awtWindow a window earlier passed to {@link #attach(Object)}
   */
  void detach(Object awtWindow);

  /**
   * Stops delivering events. Idempotent. Sends a CANCEL event if touches are active.
   */
  void stop();
}
