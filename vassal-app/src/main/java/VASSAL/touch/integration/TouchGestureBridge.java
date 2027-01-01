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

import VASSAL.build.GameModule;
import VASSAL.build.module.Map;
import VASSAL.build.module.map.Zoomer;
import VASSAL.touch.api.Gesture;
import VASSAL.touch.api.GestureHandler;
import VASSAL.touch.api.TouchEvent;
import VASSAL.touch.api.TouchPoint;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.util.Arrays;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.function.IntSupplier;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Turns the gestures of one window into VASSAL actions (DESIGN.md §6, mode A).
 *
 * <p>It acts only where the mouse events that the OS already sent lack something. Synthetic mouse events go through
 * {@link Map#mouseReleased} only. They are posted to the event thread's queue, not sent at once, and one that is due
 * while a real button is down on the view is dropped (DECISIONS.md, "Bridge rules that DESIGN.md §6 leaves open"). So is one that is
 * due when something covers the map or blocks its window (DESIGN.md §6, "Which map a touch belongs to").</p>
 *
 * <p>Every method runs on the Swing event thread.</p>
 */
final class TouchGestureBridge implements GestureHandler {

  private static final Logger logger = LoggerFactory.getLogger(TouchGestureBridge.class);

  /** A pinch goes no further than these zoom factors, unless the map was already outside them. */
  private static final double MIN_ZOOM = 0.05;
  private static final double MAX_ZOOM = 8.0;

  /**
   * A map that a gesture can act on.
   *
   * @param map the map
   * @param mouse follows the real mouse events of the map's view
   */
  record Target(Map map, RealMouse mouse) {

    /**
     * Tells whether the map gets the mouse events of its view now. A private map that the player may not use does not;
     * {@code Map.mouseReleased} would not check that.
     */
    private boolean receivesMouse() {
      return Arrays.asList(map.getView().getMouseListeners()).contains(map);
    }
  }

  /** The zoom and the map point under the fingers when a pinch began. The point is not rounded. */
  private record PinchStart(Target target, double zoom, double mapX, double mapY) {
  }

  /** The latest zoom step that has not run yet, with the pinch it belongs to. */
  private record PendingZoom(PinchStart start, Gesture.Pinch pinch) {
  }

  private final Function<Point, Target> targetAt;
  private final Executor eventThread;
  private final IntSupplier dragThreshold;

  /** Goes up when pending work is dropped; a posted task runs only if it is unchanged. */
  private int generation;

  private TouchPoint pressPoint;
  private boolean passedDragThreshold;

  private Target panTarget;
  private double panRestX;
  private double panRestY;

  private PinchStart pinchStart;
  private PendingZoom pendingZoom;

  /**
   * Creates the bridge for one window.
   *
   * @param targetAt finds the map that a finger at a screen point may act on now, or null if there is none. It is asked when a
   *                 gesture begins, and again when a synthetic mouse event is due
   * @param eventThread runs a task on the Swing event thread after the current event
   * @param dragThreshold VASSAL's drag threshold in pixels
   */
  TouchGestureBridge(Function<Point, Target> targetAt, Executor eventThread, IntSupplier dragThreshold) {
    this.targetAt = targetAt;
    this.eventThread = eventThread;
    this.dragThreshold = dragThreshold;
  }

  /**
   * Follows the raw touch stream. Call it with each event before the recognizer gets that event. It keeps the first finger's
   * DOWN point and whether that finger passed the drag threshold; a CANCEL drops what is pending.
   *
   * @param e the event the recognizer gets next
   */
  void beforeEvent(TouchEvent e) {
    if (e.type() == TouchEvent.Type.CANCEL) {
      dropPending();
      return;
    }
    for (final TouchPoint p : e.points()) {
      if (p.id() == e.changedId()) {
        followPress(e, p);
      }
    }
  }

  /** Drops every synthetic mouse event and zoom step that is posted but has not run yet. */
  void dropPending() {
    ++generation;
    pendingZoom = null;
  }

  /**
   * Does the VASSAL action for a gesture. A {@code RuntimeException} on the way, also from a posted action, is logged
   * and not thrown.
   *
   * @param gesture the gesture
   */
  @Override
  public void onGesture(Gesture gesture) {
    logFailure(() -> act(gesture));
  }

  private void followPress(TouchEvent e, TouchPoint p) {
    if (e.type() == TouchEvent.Type.DOWN) {
      if (e.points().size() == 1) {
        pressPoint = p;
        passedDragThreshold = false;
      }
    }
    else if (pressPoint != null && p.id() == pressPoint.id()) {
      final int threshold = dragThreshold.getAsInt();
      if (Math.abs(p.x() - pressPoint.x()) > threshold || Math.abs(p.y() - pressPoint.y()) > threshold) {
        passedDragThreshold = true;
      }
    }
  }

  private void act(Gesture gesture) {
    if (gesture instanceof Gesture.DoubleTap) {
      final Gesture.DoubleTap tap = (Gesture.DoubleTap) gesture;
      postRelease(screenPoint(tap.x(), tap.y()), 2, false, MouseEvent.BUTTON1);
    }
    else if (gesture instanceof Gesture.LongPress) {
      longPress((Gesture.LongPress) gesture);
    }
    else if (gesture instanceof Gesture.Pan) {
      pan((Gesture.Pan) gesture);
    }
    else if (gesture instanceof Gesture.Pinch) {
      pinch((Gesture.Pinch) gesture);
    }
    else if (gesture instanceof Gesture.Drag && ((Gesture.Drag) gesture).phase() == Gesture.Phase.CANCEL) {
      dropPending();
    }
    // Tap, and Drag otherwise: Swing already got the emulated mouse events
  }

  private void longPress(Gesture.LongPress press) {
    if (press.phase() == Gesture.Phase.CANCEL) {
      dropPending();
    }
    else if (press.phase() == Gesture.Phase.END && !passedDragThreshold) {
      final Point p = pressPoint == null ?
        screenPoint(press.x(), press.y()) : screenPoint(pressPoint.x(), pressPoint.y());
      postRelease(p, 1, true, MouseEvent.BUTTON3);
    }
  }

  /**
   * Posts a synthetic release. The real release must be handled first: a synthetic one before it would end a band-select, or make
   * PieceMover take the real one for a drop. So it is posted, and not sent if a real button is down by then, or if the map is no longer
   * what a finger there would act on.
   */
  private void postRelease(Point screen, int clickCount, boolean popupTrigger, int button) {
    final Target target = targetAt.apply(screen);
    if (target == null) {
      return;
    }
    final Component view = target.map().getView();
    final Point p = new Point(screen);
    SwingUtilities.convertPointFromScreen(p, view);

    post(() -> {
      if (target.mouse().isButtonDown()) {
        logger.debug("Synthetic touch release dropped: a mouse button is down"); //NON-NLS
        return;
      }
      if (!target.equals(targetAt.apply(screen))) {
        logger.debug("Synthetic touch release dropped: the map is covered or blocked"); //NON-NLS
        return;
      }
      if (clickCount == 2 && target.mouse().lastReleaseClickCount() >= 2) {
        return; // Swing already saw a double click
      }
      if (target.receivesMouse()) {
        target.map().mouseReleased(new MouseEvent(
          view, MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), 0,
          p.x, p.y, screen.x, screen.y, clickCount, popupTrigger, button
        ));
      }
    });
  }

  private void pan(Gesture.Pan pan) {
    if (pan.phase() == Gesture.Phase.BEGIN) {
      panTarget = targetAt.apply(screenPoint(pan.centroidX(), pan.centroidY()));
      panRestX = 0;
      panRestY = 0;
    }
    if (pan.phase() == Gesture.Phase.CANCEL) {
      dropPending();
    }
    else if (panTarget != null && panTarget.receivesMouse()) {
      scroll(viewport(panTarget.map()), pan.dx(), pan.dy());
    }
    if (pan.phase() == Gesture.Phase.CANCEL || pan.phase() == Gesture.Phase.END) {
      panTarget = null;
    }
  }

  private void scroll(JViewport viewport, double dx, double dy) {
    panRestX += dx;
    panRestY += dy;
    final int wholeX = (int) panRestX;
    final int wholeY = (int) panRestY;
    panRestX -= wholeX;
    panRestY -= wholeY;

    final Dimension size = viewport.getViewSize();
    final Dimension extent = viewport.getExtentSize();
    final Point p = viewport.getViewPosition();
    p.x = clamp(p.x - wholeX, size.width - extent.width);
    p.y = clamp(p.y - wholeY, size.height - extent.height);

    // The user scrolls, so the next zoom must keep the new centre (as in VASSAL.tools.ScrollPane)
    GameModule.getGameModule().setSuppressAutoCenterUpdate(false);
    viewport.setViewPosition(p);
  }

  private static int clamp(int value, int max) {
    return Math.max(0, Math.min(value, max));
  }

  private void pinch(Gesture.Pinch pinch) {
    switch (pinch.phase()) {
    case BEGIN:
      // the pinch before this one may still have a step waiting, and this one starts from its result
      runPendingZoom();
      pinchStart = startOf(pinch);
      break;
    case CANCEL:
      dropPending();
      pinchStart = null;
      break;
    default:
      if (pinchStart != null) {
        postZoom(pinchStart, pinch);
      }
      if (pinch.phase() == Gesture.Phase.END) {
        pinchStart = null;
      }
      break;
    }
  }

  private PinchStart startOf(Gesture.Pinch pinch) {
    final Target target = targetAt.apply(screenPoint(pinch.centroidX(), pinch.centroidY()));
    if (target == null || target.map().getZoomer() == null || !target.receivesMouse()) {
      return null;
    }
    final double zoom = target.map().getZoom();
    final Point origin = screenOrigin(target.map().getView());
    return new PinchStart(target, zoom,
      (pinch.centroidX() + origin.x) / zoom, (pinch.centroidY() + origin.y) / zoom);
  }

  /** Posts one zoom step for all the pinch updates that arrive before it runs; it uses the last one. */
  private void postZoom(PinchStart start, Gesture.Pinch pinch) {
    final boolean posted = pendingZoom != null;
    pendingZoom = new PendingZoom(start, pinch);
    if (!posted) {
      post(this::runPendingZoom);
    }
  }

  private void runPendingZoom() {
    final PendingZoom step = pendingZoom;
    if (step != null) {
      pendingZoom = null;
      zoom(step.start(), step.pinch());
    }
  }

  private void zoom(PinchStart start, Gesture.Pinch pinch) {
    final Map map = start.target().map();
    final Zoomer zoomer = map.getZoomer();
    if (zoomer == null || !start.target().receivesMouse()) {
      return;
    }

    // Where the fingers are in the viewport; the zoom moves the view, not the viewport
    final Point origin = screenOrigin(viewport(map));
    final double fingersX = pinch.centroidX() + origin.x;
    final double fingersY = pinch.centroidY() + origin.y;

    zoomer.setZoomFactor(Math.max(Math.min(MIN_ZOOM, start.zoom()),
      Math.min(Math.max(MAX_ZOOM, start.zoom()), start.zoom() * pinch.scale())));

    // Zoomer may have snapped to a level. The halves are those that Map.centerAt uses.
    final double zoom = map.getZoom();
    final Rectangle visible = map.getView().getVisibleRect();
    map.centerAt(new Point(
      centre(start.mapX(), zoom, visible.width / 2, fingersX),
      centre(start.mapY(), zoom, visible.height / 2, fingersY)
    ), 0, 0);
  }

  /**
   * Finds the map coordinate to centre on, so that {@code mapped} comes to be at {@code fingers} in the viewport.
   * Map.centerAt keeps to the far edges of the map only, so this keeps to the near ones.
   */
  private static int centre(double mapped, double zoom, int half, double fingers) {
    return (int) Math.round(Math.max(half, mapped * zoom + half - fingers) / zoom);
  }

  private void post(Runnable task) {
    final int posted = generation;
    eventThread.execute(() -> {
      if (posted == generation) {
        logFailure(task);
      }
    });
  }

  private static void logFailure(Runnable task) {
    try {
      task.run();
    }
    catch (RuntimeException e) {
      logger.error("Touch gesture failed", e); //NON-NLS
    }
  }

  private static JViewport viewport(Map map) {
    return (JViewport) SwingUtilities.getAncestorOfClass(JViewport.class, map.getView());
  }

  private static Point screenPoint(double x, double y) {
    return new Point((int) Math.round(x), (int) Math.round(y));
  }

  /** The screen's origin in the coordinates of a component. */
  private static Point screenOrigin(Component c) {
    final Point p = new Point(0, 0);
    SwingUtilities.convertPointFromScreen(p, c);
    return p;
  }
}
