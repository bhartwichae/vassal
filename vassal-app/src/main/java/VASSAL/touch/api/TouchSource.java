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
 * Lifecycle: {@link #probe()}, {@link #start(Consumer)}, {@link #attach(Object, Consumer)} per map window,
 * {@link #detach(Object)}, {@link #stop()}.
 *
 * <p>A source may call a sink or the failure callback on any thread. It must call them in the order in which things happened.</p>
 *
 * <p>A source that fails after {@link #start(Consumer)} says so once, through the callback given to that method, or by an exception
 * from {@link #attach(Object, Consumer)}. Either way the whole source has failed, also if only one window could not be attached.
 * It is then stopped, and another source may take its place. A CANCEL event is routine and does not report a failure.</p>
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
    /** The probe failed for another reason, or the source failed while it was starting or running. */
    FAILED
  }

  /**
   * The result of {@link TouchSource#probe()}, or the report of a source that failed after it was started.
   *
   * @param available true if the source can be started; always false in a failure report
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
   * Starts the source. No events are delivered before a window is attached. An exception counts as a failure of the source.
   *
   * @param onFailure called at most once, on any thread, if the source stops working after this method was called, with
   *                  {@code available = false}, a reason and a detail. Before the call the source sends a CANCEL to each
   *                  sink that has active touches; after it, the source sends nothing more
   * @throws IllegalStateException if {@link #probe()} does not report the source as available
   */
  void start(Consumer<Availability> onFailure);

  /**
   * Starts listening on a window. May be called for several windows, each with its own sink. An exception counts as a failure of
   * the whole source, not only of this window.
   *
   * <p>A touch belongs to the window that the OS delivered it to, from DOWN to UP, even if the finger leaves that window. Only
   * that window's sink gets it. A touch that no attached window got is not reported at all.</p>
   *
   * @param awtWindow a {@code java.awt.Window} that shows a map
   * @param sink receives, in order and on any thread, every touch event of this window and of no other
   */
  void attach(Object awtWindow, Consumer<TouchEvent> sink);

  /**
   * Stops listening on a window. Sends a CANCEL event to that window's sink if it has active touches, and nothing after that.
   *
   * @param awtWindow a window earlier passed to {@link #attach(Object, Consumer)}
   */
  void detach(Object awtWindow);

  /**
   * Stops the source: like {@link #detach(Object)} for every attached window. Idempotent, and allowed after a failure.
   */
  void stop();
}
