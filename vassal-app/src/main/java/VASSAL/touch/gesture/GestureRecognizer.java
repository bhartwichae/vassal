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

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalLong;

import VASSAL.touch.api.Gesture;
import VASSAL.touch.api.Gesture.Phase;
import VASSAL.touch.api.GestureHandler;
import VASSAL.touch.api.TouchEvent;
import VASSAL.touch.api.TouchPoint;

/**
 * Turns {@link TouchEvent}s into {@link Gesture}s: tap, double tap, long press, drag, two-finger pan and pinch.
 *
 * <p>Pure Java, single-threaded, and it reads no clock: time comes only from event times and {@link #onTick(long)}.
 * The caller feeds every event in order to {@link #onEvent(TouchEvent)} and calls {@link #onTick(long)} at or
 * after {@link #nextDeadline()}. The state table is in docs/touch/DESIGN.md section 4; the details it leaves
 * open are in docs/touch/DECISIONS.md, entry 2026-12-30 "Gesture recognizer details left open".</p>
 */
public final class GestureRecognizer {

  /** Spans below this many pixels count as this value, so a pinch scale stays finite and positive. */
  private static final double MIN_SPAN_PX = 1.0;

  private static final long NANOS_PER_MILLI = 1_000_000L;

  private enum State { IDLE, DOWN, DRAGGING, LONG_PRESSED, TAP_PENDING, MULTI, CANCELLED }

  private enum Kind { NONE, PAN, PINCH }

  private final GestureConfig config;
  private final GestureHandler handler;

  /** Every finger that is down, by id, with its last position. */
  private final Map<Integer, TouchPoint> active = new LinkedHashMap<>();

  private State state = State.IDLE;
  private boolean hasDeadline;
  private long deadline;

  // One finger: Down, Dragging, LongPressed
  private int primaryId;
  private double downX;
  private double downY;
  private boolean emulated;
  private boolean secondTap;

  // TapPending, and the first tap of a second-tap Down
  private double tapX;
  private double tapY;
  private boolean tapEmulated;

  // Multi
  private int idA;
  private int idB;
  private double refCentroidX;
  private double refCentroidY;
  private double refSpan;
  private double lastCentroidX;
  private double lastCentroidY;
  private double beginSpan;
  private boolean multiEmulated;
  private Kind kind = Kind.NONE;

  /**
   * Creates a recognizer in the Idle state.
   *
   * @param config thresholds
   * @param handler receives the recognized gestures
   */
  public GestureRecognizer(GestureConfig config, GestureHandler handler) {
    this.config = Objects.requireNonNull(config, "config");
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  /**
   * Processes one touch event. A deadline at or before the event time is handled first.
   *
   * @param e the next event, in order
   */
  public void onEvent(TouchEvent e) {
    Objects.requireNonNull(e, "e");
    final long t = e.timeNanos();
    try {
      fireDue(t);
      if (e.type() == TouchEvent.Type.CANCEL) {
        cancelActive(t);
        return;
      }
      final TouchPoint p = findChanged(e);
      switch (e.type()) {
      case DOWN:
        if (!active.containsKey(p.id())) {
          active.put(p.id(), p);
          handleDown(p, t);
        }
        break;
      case MOVE:
        if (active.containsKey(p.id())) {
          active.put(p.id(), p);
          handleMove(p, t);
        }
        break;
      case UP:
        if (active.containsKey(p.id())) {
          active.put(p.id(), p);
          handleUp(p, t);
        }
        break;
      default:
        break;
      }
    }
    finally {
      // Runs even if the handler throws, so a lifted or cancelled finger is never left recorded as down
      // and the state always matches the fingers that are down.
      if (e.type() == TouchEvent.Type.CANCEL) {
        // CANCEL ends every touch and goes to Idle from every state, TapPending included
        clear();
      }
      else if (e.type() == TouchEvent.Type.UP) {
        active.remove(e.changedId());
      }
      if (active.isEmpty() && state != State.IDLE && state != State.TAP_PENDING) {
        // with no finger down only Idle and TapPending make sense; this also ends Cancelled at the last UP
        clear();
      }
    }
  }

  /**
   * Handles a deadline that is due at {@code nowNanos}. Calling it early or more than once does no harm.
   *
   * @param nowNanos the current time on the {@code System.nanoTime()} base
   */
  public void onTick(long nowNanos) {
    fireDue(nowNanos);
  }

  /**
   * Returns when {@link #onTick(long)} should next be called.
   *
   * @return the next deadline, or empty when no timer is needed
   */
  public OptionalLong nextDeadline() {
    return hasDeadline ? OptionalLong.of(deadline) : OptionalLong.empty();
  }

  /**
   * Returns to Idle and forgets every finger, like a CANCEL event but without emitting anything.
   */
  public void reset() {
    clear();
  }

  private static TouchPoint findChanged(TouchEvent e) {
    for (final TouchPoint p : e.points()) {
      if (p.id() == e.changedId()) {
        return p;
      }
    }
    // TouchEvent guarantees changedId is in points for DOWN, MOVE and UP
    throw new IllegalStateException("changed point missing");
  }

  private void fireDue(long now) {
    // compared by subtraction, as System.nanoTime() requires, so a wrapped clock still works
    if (!hasDeadline || deadline - now > 0) {
      return;
    }
    final long due = deadline;
    hasDeadline = false;
    if (state == State.DOWN) {
      state = State.LONG_PRESSED;
      secondTap = false;
      final TouchPoint p = active.get(primaryId);
      emit(new Gesture.LongPress(Phase.BEGIN, p.x(), p.y(), due, emulated));
    }
    else if (state == State.TAP_PENDING) {
      state = State.IDLE;
    }
  }

  private void handleDown(TouchPoint p, long t) {
    switch (state) {
    case IDLE:
      startDown(p, t, false);
      break;
    case TAP_PENDING:
      final boolean near = distance(p.x(), p.y(), tapX, tapY) <= config.doubleTapDistancePx();
      startDown(p, t, near);
      break;
    case DOWN:
      enterMulti(p);
      break;
    case DRAGGING: {
      // change state before emitting, so a handler that throws on the CANCEL cannot leave the drag open
      final Gesture cancel = new Gesture.Drag(Phase.CANCEL, downX, downY, primary().x(), primary().y(), t, emulated);
      enterMulti(p);
      emit(cancel);
      break;
    }
    case LONG_PRESSED: {
      final Gesture cancel = new Gesture.LongPress(Phase.CANCEL, primary().x(), primary().y(), t, emulated);
      enterMulti(p);
      emit(cancel);
      break;
    }
    default:
      // MULTI: a third finger is ignored; CANCELLED: ignored until every finger is up
      break;
    }
  }

  private void handleMove(TouchPoint p, long t) {
    switch (state) {
    case DOWN:
      if (p.id() == primaryId) {
        emulated |= p.pointerEmulated();
        if (beyondSlop(p)) {
          state = State.DRAGGING;
          hasDeadline = false;
          secondTap = false;
          emit(new Gesture.Drag(Phase.BEGIN, downX, downY, p.x(), p.y(), t, emulated));
        }
      }
      break;
    case DRAGGING:
      if (p.id() == primaryId) {
        emulated |= p.pointerEmulated();
        emit(new Gesture.Drag(Phase.UPDATE, downX, downY, p.x(), p.y(), t, emulated));
      }
      break;
    case LONG_PRESSED:
      if (p.id() == primaryId) {
        emulated |= p.pointerEmulated();
        if (beyondSlop(p)) {
          state = State.CANCELLED;
          emit(new Gesture.LongPress(Phase.CANCEL, p.x(), p.y(), t, emulated));
        }
      }
      break;
    case MULTI:
      if (p.id() == idA || p.id() == idB) {
        multiEmulated |= p.pointerEmulated();
        moveMulti(t);
      }
      break;
    default:
      break;
    }
  }

  private void handleUp(TouchPoint p, long t) {
    // An UP away from the last MOVE is first handled as a MOVE to its position, so a coalesced
    // swipe becomes a Drag rather than a Tap, and a long press that slid away is cancelled.
    if ((state == State.DOWN || state == State.LONG_PRESSED) && p.id() == primaryId && beyondSlop(p)) {
      handleMove(p, t);
    }
    switch (state) {
    case DOWN:
      emulated |= p.pointerEmulated();
      hasDeadline = false;
      if (secondTap) {
        state = State.IDLE;
        emit(new Gesture.DoubleTap(downX, downY, t, emulated || tapEmulated));
      }
      else {
        state = State.TAP_PENDING;
        tapX = downX;
        tapY = downY;
        tapEmulated = emulated;
        setDeadline(t, config.doubleTapIntervalMillis());
        emit(new Gesture.Tap(downX, downY, t, emulated));
      }
      break;
    case DRAGGING:
      emulated |= p.pointerEmulated();
      state = State.IDLE;
      emit(new Gesture.Drag(Phase.END, downX, downY, p.x(), p.y(), t, emulated));
      break;
    case LONG_PRESSED:
      emulated |= p.pointerEmulated();
      state = State.IDLE;
      emit(new Gesture.LongPress(Phase.END, p.x(), p.y(), t, emulated));
      break;
    case MULTI:
      if (p.id() == idA || p.id() == idB) {
        multiEmulated |= p.pointerEmulated();
        state = State.CANCELLED;
        endMulti(Phase.END, t);
      }
      break;
    default:
      break;
    }
  }

  private void startDown(TouchPoint p, long t, boolean isSecondTap) {
    state = State.DOWN;
    primaryId = p.id();
    downX = p.x();
    downY = p.y();
    emulated = p.pointerEmulated();
    secondTap = isSecondTap;
    setDeadline(t, config.longPressMillis());
  }

  private void enterMulti(TouchPoint second) {
    state = State.MULTI;
    hasDeadline = false;
    secondTap = false;
    idA = primaryId;
    idB = second.id();
    multiEmulated = emulated || second.pointerEmulated();
    kind = Kind.NONE;
    final TouchPoint a = active.get(idA);
    refCentroidX = (a.x() + second.x()) / 2;
    refCentroidY = (a.y() + second.y()) / 2;
    refSpan = distance(a.x(), a.y(), second.x(), second.y());
  }

  private void moveMulti(long t) {
    final TouchPoint a = active.get(idA);
    final TouchPoint b = active.get(idB);
    final double cx = (a.x() + b.x()) / 2;
    final double cy = (a.y() + b.y()) / 2;
    final double span = distance(a.x(), a.y(), b.x(), b.y());
    switch (kind) {
    case NONE:
      final double panRatio = distance(cx, cy, refCentroidX, refCentroidY) / config.panMinMovePx();
      final double pinchRatio = Math.abs(span - refSpan) / config.pinchMinSpanChangePx();
      if (Math.max(panRatio, pinchRatio) >= 1.0) {
        // every field is set before the emit, so a handler that throws leaves a consistent pan or pinch
        final Gesture begin;
        if (panRatio >= pinchRatio) {
          kind = Kind.PAN;
          begin = new Gesture.Pan(Phase.BEGIN, cx - refCentroidX, cy - refCentroidY, cx, cy, t, multiEmulated);
        }
        else {
          kind = Kind.PINCH;
          beginSpan = span;
          begin = new Gesture.Pinch(Phase.BEGIN, 1.0, cx, cy, t, multiEmulated);
        }
        lastCentroidX = cx;
        lastCentroidY = cy;
        emit(begin);
      }
      break;
    case PAN: {
      final Gesture update = new Gesture.Pan(Phase.UPDATE, cx - lastCentroidX, cy - lastCentroidY, cx, cy, t,
        multiEmulated);
      lastCentroidX = cx;
      lastCentroidY = cy;
      emit(update);
      break;
    }
    case PINCH:
      emit(new Gesture.Pinch(Phase.UPDATE, scale(span), cx, cy, t, multiEmulated));
      break;
    default:
      break;
    }
  }

  /** Emits END or CANCEL for a started pan or pinch, from the current finger positions. */
  private void endMulti(Phase phase, long t) {
    final TouchPoint a = active.get(idA);
    final TouchPoint b = active.get(idB);
    final double cx = (a.x() + b.x()) / 2;
    final double cy = (a.y() + b.y()) / 2;
    final Gesture end;
    if (kind == Kind.PAN) {
      end = new Gesture.Pan(phase, cx - lastCentroidX, cy - lastCentroidY, cx, cy, t, multiEmulated);
    }
    else if (kind == Kind.PINCH) {
      end = new Gesture.Pinch(phase, scale(distance(a.x(), a.y(), b.x(), b.y())), cx, cy, t, multiEmulated);
    }
    else {
      end = null;
    }
    kind = Kind.NONE;
    if (end != null) {
      emit(end);
    }
  }

  /** Emits CANCEL for the active gesture, if there is one. */
  private void cancelActive(long t) {
    switch (state) {
    case DRAGGING:
      emit(new Gesture.Drag(Phase.CANCEL, downX, downY, primary().x(), primary().y(), t, emulated));
      break;
    case LONG_PRESSED:
      emit(new Gesture.LongPress(Phase.CANCEL, primary().x(), primary().y(), t, emulated));
      break;
    case MULTI:
      endMulti(Phase.CANCEL, t);
      break;
    default:
      break;
    }
  }

  private void clear() {
    state = State.IDLE;
    hasDeadline = false;
    secondTap = false;
    kind = Kind.NONE;
    active.clear();
  }

  private void setDeadline(long t, long millis) {
    hasDeadline = true;
    deadline = t + millis * NANOS_PER_MILLI;
  }

  private TouchPoint primary() {
    return active.get(primaryId);
  }

  private boolean beyondSlop(TouchPoint p) {
    return distance(p.x(), p.y(), downX, downY) > config.tapSlopPx();
  }

  private double scale(double span) {
    return Math.max(span, MIN_SPAN_PX) / Math.max(beginSpan, MIN_SPAN_PX);
  }

  private static double distance(double x1, double y1, double x2, double y2) {
    return Math.hypot(x1 - x2, y1 - y2);
  }

  private void emit(Gesture g) {
    handler.onGesture(g);
  }
}
