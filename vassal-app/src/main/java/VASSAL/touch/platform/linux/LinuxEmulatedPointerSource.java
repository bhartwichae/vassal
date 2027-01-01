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

import java.awt.AWTError;
import java.awt.AWTEvent;
import java.awt.Component;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.dnd.DragSource;
import java.awt.dnd.DragSourceAdapter;
import java.awt.dnd.DragSourceContext;
import java.awt.dnd.DragSourceDragEvent;
import java.awt.dnd.DragSourceDropEvent;
import java.awt.event.AWTEventListener;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import VASSAL.touch.api.TouchEvent;
import VASSAL.touch.api.TouchPoint;
import VASSAL.touch.api.TouchSource;

/**
 * Linux Tier 1 (docs/touch/DESIGN.md §5.2): turns the mouse events that X11 emulates from the first finger into touch events.
 *
 * <p>There is one finger, id 0, always with {@code pointerEmulated = true}, because Swing gets the same
 * touch as mouse events. This source sees each of them just before the component does.
 * The source cannot tell a finger from a mouse, so a mouse button counts as a finger too. It only watches: it never consumes,
 * changes or posts a mouse event, and never sees key events.</p>
 *
 * <p>A finger belongs to the window of its DOWN. It ends with an UP when button 1 is released, or with a CANCEL when a drag-and-drop
 * takes over the mouse, when its window is detached, when the source stops, or when button 1 is pressed again in an attached window
 * although no release was seen (DECISIONS.md, "Tier 1 listens through the toolkit, and when its finger ends").</p>
 *
 * <p>Preconditions: every method except {@link #probe()} is called on the Swing event thread, and no sink throws or calls
 * back into this source. An exception from a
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

  /** The real AWT. */
  private static final class DesktopAwt implements Awt {
    @Override
    public String toolkitClassName() {
      return Toolkit.getDefaultToolkit().getClass().getName();
    }

    @Override
    public void addEventListener(AWTEventListener listener, long eventMask) {
      Toolkit.getDefaultToolkit().addAWTEventListener(listener, eventMask);
    }

    @Override
    public void removeEventListener(AWTEventListener listener) {
      Toolkit.getDefaultToolkit().removeAWTEventListener(listener);
    }

    @Override
    public void addDragListener(DragSourceAdapter listener) {
      DragSource.getDefaultDragSource().addDragSourceListener(listener);
      DragSource.getDefaultDragSource().addDragSourceMotionListener(listener);
    }

    @Override
    public void removeDragListener(DragSourceAdapter listener) {
      DragSource.getDefaultDragSource().removeDragSourceListener(listener);
      DragSource.getDefaultDragSource().removeDragSourceMotionListener(listener);
    }

    @Override
    public long nanoTime() {
      return System.nanoTime();
    }
  }

  private static final String X_TOOLKIT = "sun.awt.X11.XToolkit"; //NON-NLS
  private static final String WAYLAND_TOOLKIT = "sun.awt.wl.WLToolkit"; //NON-NLS
  private static final int TOUCH_ID = 0;

  private final Awt awt;
  private final AWTEventListener mouseListener = this::onAwtEvent;
  private final DragSourceAdapter dragListener = new DragSourceAdapter() {
    @Override
    public void dragMouseMoved(DragSourceDragEvent e) {
      onDrag(e.getDragSourceContext());
    }

    @Override
    public void dragDropEnd(DragSourceDropEvent e) {
      onDrag(e.getDragSourceContext());
      // the last notification of a drag, so there is nothing left to recognise it by
      currentDrag = null;
    }
  };

  private boolean started;
  private final Map<Object, Consumer<TouchEvent>> sinks = new HashMap<>();

  /** The window of the finger, that window's sink, and the finger's last known position. All null while no finger is down. */
  private Window fingerWindow;
  private Consumer<TouchEvent> fingerSink;
  private TouchPoint finger;

  /** The drag-and-drop that has already ended a finger, until it is over. */
  private DragSourceContext currentDrag;

  /** Creates the source for {@code ServiceLoader}. Does no work. */
  public LinuxEmulatedPointerSource() {
    this(new DesktopAwt());
  }

  /**
   * Creates a source that uses something else than the real AWT. Does no work.
   *
   * @param awt what the source needs from AWT
   */
  LinuxEmulatedPointerSource(Awt awt) {
    this.awt = awt;
  }

  @Override
  public String id() {
    return "linux-emulated"; //NON-NLS
  }

  @Override
  public int priority() {
    return 100;
  }

  /**
   * Checks the toolkit: available only if its class is {@code sun.awt.X11.XToolkit}. Never throws, also without a display. It has no
   * side effects if AWT is already running, as it is when a map loads; otherwise AWT creates its toolkit now.
   *
   * @return the availability; {@code FAILED} if the toolkit cannot be created
   */
  @Override
  public Availability probe() {
    final String toolkit;
    try {
      toolkit = awt.toolkitClassName();
    }
    catch (RuntimeException | AWTError | LinkageError e) {
      return Availability.no(Reason.FAILED, e.toString());
    }
    if (X_TOOLKIT.equals(toolkit)) {
      return Availability.yes();
    }
    return Availability.no(Reason.UNSUPPORTED_TOOLKIT,
      WAYLAND_TOOLKIT.equals(toolkit) ? "WLToolkit has no wl_touch support" : toolkit); //NON-NLS
  }

  /**
   * Starts listening. If it throws for another reason than its state, {@link #stop()} removes what was added so far.
   *
   * @param onFailure never called
   * @throws IllegalStateException if {@link #probe()} does not report the source as available, or if it is already started
   */
  @Override
  public void start(Consumer<Availability> onFailure) {
    if (started) {
      throw new IllegalStateException("already started"); //NON-NLS
    }
    final Availability availability = probe();
    if (!availability.available()) {
      throw new IllegalStateException("not available: " + availability); //NON-NLS
    }
    started = true;
    awt.addEventListener(mouseListener, AWTEvent.MOUSE_EVENT_MASK | AWTEvent.MOUSE_MOTION_EVENT_MASK);
    awt.addDragListener(dragListener);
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
    if (!started) {
      throw new IllegalStateException("not started"); //NON-NLS
    }
    detach(awtWindow);
    sinks.put(awtWindow, sink);
  }

  /**
   * {@inheritDoc}
   *
   * <p>Does nothing for a window that is not attached.</p>
   */
  @Override
  public void detach(Object awtWindow) {
    sinks.remove(awtWindow);
    if (isFingerIn(awtWindow)) {
      cancelFinger();
    }
  }

  @Override
  public void stop() {
    if (!started) {
      return;
    }
    started = false;
    try {
      cancelFinger();
    }
    finally {
      sinks.clear();
      currentDrag = null;
      awt.removeEventListener(mouseListener);
      awt.removeDragListener(dragListener);
    }
  }

  private void onAwtEvent(AWTEvent e) {
    if (!(e instanceof MouseEvent)) {
      return;
    }
    final MouseEvent m = (MouseEvent) e;
    final boolean button1 = m.getButton() == MouseEvent.BUTTON1;
    final Window window = windowOf(m.getComponent());

    switch (m.getID()) {
    case MouseEvent.MOUSE_PRESSED:
      if (button1 && sinks.containsKey(window)) {
        // a finger that is still down lost its release
        cancelFinger();
        fingerWindow = window;
        fingerSink = sinks.get(window);
        send(TouchEvent.Type.DOWN, m);
      }
      break;
    case MouseEvent.MOUSE_DRAGGED:
      // X11 names no button in this event
      if (isFingerIn(window) && (m.getModifiersEx() & InputEvent.BUTTON1_DOWN_MASK) != 0) {
        send(TouchEvent.Type.MOVE, m);
      }
      break;
    case MouseEvent.MOUSE_RELEASED:
      if (button1 && isFingerIn(window)) {
        send(TouchEvent.Type.UP, m);
      }
      break;
    default:
      break;
    }
  }

  private boolean isFingerIn(Object window) {
    return fingerWindow != null && fingerWindow.equals(window);
  }

  /**
   * Finds the window of a component. A window is its own, because its parent is its owner: a dialog does not belong to the
   * window that owns it. ({@code SwingUtilities.getWindowAncestor} starts at the parent.)
   */
  private static Window windowOf(Component component) {
    for (Component c = component; c != null; c = c.getParent()) {
      if (c instanceof Window) {
        return (Window) c;
      }
    }
    return null;
  }

  /** Sends an event of the finger to its window. The state changes first, so a sink that throws cannot leave a finger behind. */
  private void send(TouchEvent.Type type, MouseEvent m) {
    final TouchPoint point = new TouchPoint(TOUCH_ID, m.getXOnScreen(), m.getYOnScreen(), true);
    final Consumer<TouchEvent> sink = fingerSink;
    if (type == TouchEvent.Type.UP) {
      forgetFinger();
    }
    else {
      finger = point;
    }
    sink.accept(new TouchEvent(type, TOUCH_ID, List.of(point), awt.nanoTime()));
  }

  /** Cancels the finger if it is down. */
  private void cancelFinger() {
    if (fingerWindow == null) {
      return;
    }
    final Consumer<TouchEvent> sink = fingerSink;
    final TouchPoint last = finger;
    forgetFinger();
    sink.accept(new TouchEvent(TouchEvent.Type.CANCEL, -1, List.of(last), awt.nanoTime()));
  }

  private void forgetFinger() {
    fingerWindow = null;
    fingerSink = null;
    finger = null;
  }

  /**
   * Ends the finger when a drag-and-drop has taken the mouse over, because no release comes then. Only the first notification
   * of a drag does this: the last one can come when the next finger is already down.
   */
  private void onDrag(DragSourceContext drag) {
    if (!drag.equals(currentDrag)) {
      currentDrag = drag;
      cancelFinger();
    }
  }
}
