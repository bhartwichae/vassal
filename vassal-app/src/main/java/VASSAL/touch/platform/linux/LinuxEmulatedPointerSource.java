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
package VASSAL.touch.platform.linux;

import java.awt.dnd.DragSourceAdapter;
import java.awt.event.AWTEventListener;
import java.util.function.Consumer;

import VASSAL.touch.api.TouchEvent;
import VASSAL.touch.api.TouchSource;

/**
 * Linux Tier 1 (docs/touch/DESIGN.md §5.2): turns the mouse events that X11 emulates from the first finger into touch events.
 *
 * <p>There is one finger, id 0, always with {@code pointerEmulated = true}, because Swing has already received it as mouse events.
 * The source cannot tell a finger from a mouse, so a mouse button counts as a finger too. It only watches: it never consumes,
 * changes or posts a mouse event, and never sees key events.</p>
 *
 * <p>A finger belongs to the window of its DOWN. It ends with an UP when button 1 is released, or with a CANCEL when a drag-and-drop
 * takes over the mouse, when its window is detached, when the source stops, or when button 1 is pressed again although no release was
 * seen (DECISIONS.md, "Tier 1 listens through the toolkit, and when its finger ends").</p>
 *
 * <p>Preconditions: every method except {@link #probe()} is called on the Swing event thread, and no sink throws. An exception from a
 * sink would reach AWT while it dispatches the mouse event. The source never reports a failure after {@link #start(Consumer)},
 * because nothing it depends on can fail later.</p>
 */
public final class LinuxEmulatedPointerSource implements TouchSource {

  /** What the source needs from AWT. Tests replace it, so they need no display. */
  interface Awt {
    /**
     * Returns the class name of the running toolkit.
     *
     * @return the full class name
     */
    String toolkitClassName();

    /**
     * Adds a listener that hears events before the component they are for.
     *
     * @param listener the listener
     * @param eventMask the {@code AWTEvent} masks of the events it hears
     */
    void addEventListener(AWTEventListener listener, long eventMask);

    /**
     * Removes a listener added with {@link #addEventListener}. Does nothing if it is not there.
     *
     * @param listener the listener
     */
    void removeEventListener(AWTEventListener listener);

    /**
     * Adds a listener for every drag-and-drop that this program starts, both as a {@code DragSourceListener} and as a
     * {@code DragSourceMotionListener}.
     *
     * @param listener the listener
     */
    void addDragListener(DragSourceAdapter listener);

    /**
     * Removes a listener added with {@link #addDragListener}. Does nothing if it is not there.
     *
     * @param listener the listener
     */
    void removeDragListener(DragSourceAdapter listener);

    /**
     * Returns the time on the {@code System.nanoTime()} base.
     *
     * @return the time in nanoseconds
     */
    long nanoTime();
  }

  /** Creates the source for {@code ServiceLoader}. Does no work. */
  public LinuxEmulatedPointerSource() {
  }

  /**
   * Creates a source that uses something else than the real AWT. Does no work.
   *
   * @param awt what the source needs from AWT
   */
  LinuxEmulatedPointerSource(Awt awt) {
  }

  @Override
  public String id() {
    throw new UnsupportedOperationException();
  }

  @Override
  public int priority() {
    throw new UnsupportedOperationException();
  }

  /**
   * Checks the toolkit: available only if its class is {@code sun.awt.X11.XToolkit}. Never throws, also without a display. It has no
   * side effects if AWT is already running, as it is when a map loads; otherwise AWT creates its toolkit now.
   *
   * @return the availability; {@code FAILED} if the toolkit cannot be created
   */
  @Override
  public Availability probe() {
    throw new UnsupportedOperationException();
  }

  /**
   * Starts listening. If it throws for another reason than its state, {@link #stop()} removes what was added so far.
   *
   * @param onFailure never called
   * @throws IllegalStateException if {@link #probe()} does not report the source as available, or if it is already started
   */
  @Override
  public void start(Consumer<Availability> onFailure) {
    throw new UnsupportedOperationException();
  }

  /**
   * {@inheritDoc}
   *
   * <p>For a window that is already attached it acts as {@link #detach(Object)} and then as a first attach.</p>
   *
   * @throws IllegalStateException if the source is not started
   */
  @Override
  public void attach(Object awtWindow, Consumer<TouchEvent> sink) {
    throw new UnsupportedOperationException();
  }

  /**
   * {@inheritDoc}
   *
   * <p>Does nothing for a window that is not attached.</p>
   */
  @Override
  public void detach(Object awtWindow) {
    throw new UnsupportedOperationException();
  }

  @Override
  public void stop() {
    throw new UnsupportedOperationException();
  }
}
