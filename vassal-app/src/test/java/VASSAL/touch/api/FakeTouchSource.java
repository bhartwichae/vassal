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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.LongConsumer;

/**
 * A {@link TouchSource} for tests. It sends scripted, timed events to the sink of the
 * attached window, one window at a time.
 *
 * <pre>
 * FakeTouchSource.script().down(1, 10, 10).at(0).move(1, 40, 10).at(50).up(1).at(80).tick(700)
 * </pre>
 *
 * Times are in milliseconds and are sent as {@code ms * 1_000_000} nanoseconds. A step without {@code at}
 * has the time of the step before it. Each event carries every active finger, as a real source does.
 */
public final class FakeTouchSource implements TouchSource {

  private boolean started;
  private final Map<Object, Consumer<TouchEvent>> sinks = new LinkedHashMap<>();
  private final Map<Integer, TouchPoint> active = new LinkedHashMap<>();
  private long lastTime;

  /**
   * Returns a new, empty script.
   *
   * @return a script builder
   */
  public static Script script() {
    return new Script();
  }

  @Override
  public String id() {
    return "fake";
  }

  @Override
  public int priority() {
    return 0;
  }

  @Override
  public Availability probe() {
    return Availability.yes();
  }

  @Override
  public void start(Consumer<Availability> onFailure) {
    started = true; // it never fails
  }

  @Override
  public void attach(Object awtWindow, Consumer<TouchEvent> sink) {
    if (!started) {
      throw new IllegalStateException("not started");
    }
    sinks.put(awtWindow, sink);
  }

  @Override
  public void detach(Object awtWindow) {
    // clear first, so a sink that throws cannot make a second detach() or stop() send CANCEL again
    final Consumer<TouchEvent> sink = sinks.remove(awtWindow);
    final List<TouchPoint> down = List.copyOf(active.values());
    if (sink != null) {
      active.clear();
      if (!down.isEmpty()) {
        sink.accept(new TouchEvent(TouchEvent.Type.CANCEL, -1, down, lastTime));
      }
    }
  }

  /**
   * Returns the windows attached now.
   *
   * @return a copy of the attached windows
   */
  public List<Object> attached() {
    return List.copyOf(sinks.keySet());
  }

  @Override
  public void stop() {
    started = false;
    for (final Object window : attached()) {
      detach(window);
    }
  }

  /**
   * Sends a script to the sink of the attached window.
   *
   * @param script the events and ticks to send
   * @param ticks receives the scripted tick times, in nanoseconds
   * @throws IllegalStateException unless exactly one window is attached
   */
  public void play(Script script, LongConsumer ticks) {
    if (sinks.size() != 1) {
      throw new IllegalStateException("attached windows: " + sinks.keySet());
    }
    final Consumer<TouchEvent> sink = sinks.values().iterator().next();
    script.play(e -> send(sink, e), ticks);
  }

  private void send(Consumer<TouchEvent> sink, TouchEvent e) {
    switch (e.type()) {
    case DOWN:
    case MOVE:
      for (final TouchPoint p : e.points()) {
        if (p.id() == e.changedId()) {
          active.put(p.id(), p);
        }
      }
      break;
    case UP:
      active.remove(e.changedId());
      break;
    default:
      active.clear();
      break;
    }
    lastTime = e.timeNanos();
    sink.accept(e);
  }

  /** A builder for a timed sequence of touch events and ticks. */
  public static final class Script {

    private enum Kind { DOWN, MOVE, UP, CANCEL, TICK }

    private static final class Step {
      final Kind kind;
      final int id;
      final double x;
      final double y;
      final Boolean emulated;
      long millis;

      Step(Kind kind, int id, double x, double y, Boolean emulated, long millis) {
        this.kind = kind;
        this.id = id;
        this.x = x;
        this.y = y;
        this.emulated = emulated;
        this.millis = millis;
      }
    }

    private final List<Step> steps = new ArrayList<>();

    private Script() {
    }

    private long lastMillis() {
      return steps.isEmpty() ? 0 : steps.get(steps.size() - 1).millis;
    }

    private Script add(Kind kind, int id, double x, double y, Boolean emulated) {
      steps.add(new Step(kind, id, x, y, emulated, lastMillis()));
      return this;
    }

    /**
     * Adds a finger that the OS did not emulate as a mouse.
     *
     * @param id touch id
     * @param x screen x
     * @param y screen y
     * @return this script
     */
    public Script down(int id, double x, double y) {
      return add(Kind.DOWN, id, x, y, false);
    }

    /**
     * Adds a finger.
     *
     * @param id touch id
     * @param x screen x
     * @param y screen y
     * @param pointerEmulated the point's pointerEmulated flag
     * @return this script
     */
    public Script down(int id, double x, double y, boolean pointerEmulated) {
      return add(Kind.DOWN, id, x, y, pointerEmulated);
    }

    /**
     * Moves a finger. It keeps its pointerEmulated flag.
     *
     * @param id touch id
     * @param x new screen x
     * @param y new screen y
     * @return this script
     */
    public Script move(int id, double x, double y) {
      return add(Kind.MOVE, id, x, y, null);
    }

    /**
     * Moves a finger and sets its pointerEmulated flag from here on.
     *
     * @param id touch id
     * @param x new screen x
     * @param y new screen y
     * @param pointerEmulated the point's new pointerEmulated flag
     * @return this script
     */
    public Script move(int id, double x, double y, boolean pointerEmulated) {
      return add(Kind.MOVE, id, x, y, pointerEmulated);
    }

    /**
     * Lifts a finger at its last position.
     *
     * @param id touch id
     * @return this script
     */
    public Script up(int id) {
      return add(Kind.UP, id, Double.NaN, Double.NaN, null);
    }

    /**
     * Lifts a finger at a position other than its last one, as a source that coalesces moves would.
     * It keeps its pointerEmulated flag.
     *
     * @param id touch id
     * @param x screen x of the UP
     * @param y screen y of the UP
     * @return this script
     */
    public Script up(int id, double x, double y) {
      return add(Kind.UP, id, x, y, null);
    }

    /**
     * Lifts a finger at a given position and with a given pointerEmulated flag.
     *
     * @param id touch id
     * @param x screen x of the UP
     * @param y screen y of the UP
     * @param pointerEmulated the point's pointerEmulated flag on the UP
     * @return this script
     */
    public Script up(int id, double x, double y, boolean pointerEmulated) {
      return add(Kind.UP, id, x, y, pointerEmulated);
    }

    /**
     * Cancels every active touch.
     *
     * @return this script
     */
    public Script cancel() {
      return add(Kind.CANCEL, -1, 0, 0, null);
    }

    /**
     * Sets the time of the last step.
     *
     * @param millis time in milliseconds
     * @return this script
     */
    public Script at(long millis) {
      steps.get(steps.size() - 1).millis = millis;
      return this;
    }

    /**
     * Adds a timer tick.
     *
     * @param millis tick time in milliseconds
     * @return this script
     */
    public Script tick(long millis) {
      steps.add(new Step(Kind.TICK, -1, 0, 0, null, millis));
      return this;
    }

    /**
     * Sends the script. A MOVE or UP for a finger that is not down is still sent, with that finger in the points.
     *
     * @param events receives the touch events in order
     * @param ticks receives the tick times in nanoseconds
     */
    public void play(Consumer<TouchEvent> events, LongConsumer ticks) {
      final Map<Integer, TouchPoint> down = new LinkedHashMap<>();
      for (final Step s : steps) {
        final long t = s.millis * 1_000_000L;
        switch (s.kind) {
        case TICK:
          ticks.accept(t);
          break;
        case CANCEL:
          events.accept(new TouchEvent(TouchEvent.Type.CANCEL, -1, List.copyOf(down.values()), t));
          down.clear();
          break;
        case DOWN:
          down.put(s.id, new TouchPoint(s.id, s.x, s.y, s.emulated));
          events.accept(new TouchEvent(TouchEvent.Type.DOWN, s.id, List.copyOf(down.values()), t));
          break;
        case MOVE:
          final TouchPoint old = down.get(s.id);
          final boolean movedEmulated = s.emulated != null ? s.emulated : old != null && old.pointerEmulated();
          final TouchPoint moved = new TouchPoint(s.id, s.x, s.y, movedEmulated);
          events.accept(new TouchEvent(TouchEvent.Type.MOVE, s.id, with(down, moved), t));
          if (old != null) {
            down.put(s.id, moved);
          }
          break;
        default:
          final TouchPoint known = down.containsKey(s.id) ? down.get(s.id) : new TouchPoint(s.id, 0, 0, false);
          final boolean atLast = Double.isNaN(s.x);
          final TouchPoint last = new TouchPoint(s.id, atLast ? known.x() : s.x, atLast ? known.y() : s.y,
            s.emulated != null ? s.emulated : known.pointerEmulated());
          events.accept(new TouchEvent(TouchEvent.Type.UP, s.id, with(down, last), t));
          down.remove(s.id);
          break;
        }
      }
    }

    private static List<TouchPoint> with(Map<Integer, TouchPoint> down, TouchPoint p) {
      final Map<Integer, TouchPoint> copy = new LinkedHashMap<>(down);
      copy.put(p.id(), p);
      return List.copyOf(copy.values());
    }
  }
}
