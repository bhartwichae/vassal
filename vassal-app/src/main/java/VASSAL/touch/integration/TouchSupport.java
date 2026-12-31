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

import VASSAL.build.module.GlobalOptions;
import VASSAL.build.module.Map;
import VASSAL.preferences.Prefs;
import VASSAL.touch.api.TouchEvent;
import VASSAL.touch.api.TouchPoint;
import VASSAL.touch.api.TouchSource;
import VASSAL.touch.gesture.GestureConfig;
import VASSAL.touch.gesture.GestureRecognizer;

import java.awt.Component;
import java.awt.Point;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.OptionalLong;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import javax.swing.JLayeredPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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

  private static final Logger logger = LoggerFactory.getLogger(TouchSupport.class);

  private static final long NANOS_PER_MILLI = 1_000_000L;

  private static final TouchSupport INSTANCE = new TouchSupport(new Environment(
    () -> Boolean.parseBoolean(Prefs.getGlobalPrefs().getStoredValue(TOUCH_ENABLED)),
    TouchSupport::loadSources,
    SwingUtilities::invokeLater,
    TouchSupport::startTimer,
    System::nanoTime,
    view -> view.isShowing() ? SwingUtilities.getWindowAncestor(view) : null,
    () -> GlobalOptions.getInstance().getDragThreshold()
  ));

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

  /** What a source said when it was probed. */
  private record Probe(TouchSource source, TouchSource.Availability availability) {
  }

  private final Environment env;

  /** The running source. Null before the first map, and for good if no source could be started. */
  private TouchSource source;
  private boolean sourceChosen;

  /** The windows of the maps that are showing. */
  private final java.util.Map<Object, WindowTouch> windows = new LinkedHashMap<>();

  /** The window that each finger landed in, by touch id, until the finger lifts. */
  private final java.util.Map<Integer, WindowTouch> fingers = new HashMap<>();

  /** When each showing map got its last real mouse press, as a count of presses. No entry if it had none. */
  private final java.util.Map<Map, Long> lastPresses = new HashMap<>();
  private long presses;

  /**
   * Creates an instance that nothing else shares.
   *
   * @param env the outside world
   */
  TouchSupport(Environment env) {
    this.env = env;
  }

  /**
   * Gives a map touch support if touch is on. {@code Map.addTo} calls this once per map. It never throws a
   * {@code RuntimeException} or {@code LinkageError}, so a faulty touch source cannot stop a map from loading.
   *
   * @param map the map
   */
  public static void register(Map map) {
    INSTANCE.add(map);
  }

  /**
   * Does what {@link #register(Map)} does, on this instance. If the map's view is showing in a window, the source is
   * attached to that window now. After that, every hierarchy event of the view compares {@code windowOf} with the
   * windows attached so far, and attaches or detaches the source.
   *
   * @param map the map
   */
  void add(Map map) {
    try {
      if (!env.enabled().getAsBoolean() || !sourceRuns()) {
        return;
      }
      final RealMouse mouse = new RealMouse(() -> lastPresses.put(map, ++presses));
      final TouchGestureBridge.Target target = new TouchGestureBridge.Target(map, mouse);
      map.getView().addMouseListener(mouse);
      map.getView().addHierarchyListener(e -> updateWindow(target));
      updateWindow(target);
    }
    catch (RuntimeException | LinkageError e) {
      logger.error("Touch input could not be set up for a map", e); //NON-NLS
    }
  }

  private static List<TouchSource> loadSources() {
    final List<TouchSource> sources = new ArrayList<>();
    final Iterator<TouchSource> it = ServiceLoader.load(TouchSource.class).iterator();
    while (true) {
      try {
        if (!it.hasNext()) {
          return sources;
        }
        sources.add(it.next());
      }
      catch (ServiceConfigurationError | LinkageError e) {
        // the iterator goes on with the next source
        logger.warn("A touch source could not be loaded", e); //NON-NLS
      }
    }
  }

  private static Runnable startTimer(long delayMillis, Runnable task) {
    final Timer timer = new Timer((int) Math.min(delayMillis, Integer.MAX_VALUE), e -> task.run());
    timer.setRepeats(false);
    timer.start();
    return timer::stop;
  }

  /** Chooses and starts a source on the first call. Later calls only tell whether one runs; a failure is final. */
  private boolean sourceRuns() {
    if (!sourceChosen) {
      sourceChosen = true;
      startBest(env.sources().get());
    }
    return source != null;
  }

  private void startBest(List<TouchSource> sources) {
    final List<Probe> probes = new ArrayList<>();
    Probe best = null;
    for (final TouchSource s : sources) {
      final Probe p = new Probe(s, probe(s));
      probes.add(p);
      if (p.availability().available() && (best == null || isBetter(s, best.source()))) {
        best = p;
      }
    }

    if (probes.isEmpty()) {
      logger.warn("Touch input is not available: no touch source is installed"); //NON-NLS
    }
    else if (best == null || !start(best.source())) {
      for (final Probe p : probes) {
        if (!p.equals(best)) {
          logNotUsed(p.source(), p.availability());
        }
      }
    }
    else {
      // another source runs, but one that is broken, not just unsuitable, must not go unnoticed
      for (final Probe p : probes) {
        if (p.availability().reason() == TouchSource.Reason.FAILED) {
          logNotUsed(p.source(), p.availability());
        }
      }
    }
  }

  private static boolean isBetter(TouchSource a, TouchSource b) {
    return a.priority() != b.priority() ? a.priority() > b.priority() : a.id().compareTo(b.id()) < 0;
  }

  private static TouchSource.Availability probe(TouchSource s) {
    try {
      return s.probe();
    }
    catch (RuntimeException | LinkageError e) {
      return TouchSource.Availability.no(TouchSource.Reason.FAILED, e.toString());
    }
  }

  private boolean start(TouchSource s) {
    try {
      s.start(e -> env.eventThread().execute(() -> route(e)));
      source = s;
      logger.info("Touch input uses {}", s.id()); //NON-NLS
      return true;
    }
    catch (RuntimeException | LinkageError e) {
      logger.warn("Touch source {} is not used: {}", s.id(), TouchSource.Reason.FAILED, e); //NON-NLS
      stopQuietly(s);
      return false;
    }
  }

  /** Lets a source that failed to start release what it already took. */
  private static void stopQuietly(TouchSource s) {
    try {
      s.stop();
    }
    catch (RuntimeException | LinkageError e) {
      logger.debug("Touch source {} did not stop", s.id(), e); //NON-NLS
    }
  }

  private static void logNotUsed(TouchSource s, TouchSource.Availability a) {
    if (a.available()) {
      logger.warn("Touch source {} is not used: a better one failed to start", s.id()); //NON-NLS
    }
    else {
      logger.warn("Touch source {} is not used: {} {}", s.id(), a.reason(), a.detail()); //NON-NLS
    }
  }

  /** Attaches the source to the window that a map is showing in now, and detaches it from one that shows no map any more. */
  private void updateWindow(TouchGestureBridge.Target target) {
    final Object now = env.windowOf().apply(target.map().getView());
    WindowTouch old = null;
    for (final WindowTouch w : windows.values()) {
      if (w.targets.contains(target)) {
        old = w;
      }
    }
    if (old != null && old.window.equals(now)) {
      return;
    }
    if (old != null) {
      leave(old, target);
    }
    if (now != null) {
      enter(now, target);
    }
  }

  private void enter(Object window, TouchGestureBridge.Target target) {
    final WindowTouch known = windows.get(window);
    if (known != null) {
      known.targets.add(target);
      return;
    }
    final WindowTouch w = new WindowTouch(window);
    w.targets.add(target);
    windows.put(window, w);
    try {
      source.attach(window);
    }
    catch (RuntimeException | LinkageError e) {
      logger.warn("Touch source {} could not attach to a window", source.id(), e); //NON-NLS
    }
  }

  private void leave(WindowTouch w, TouchGestureBridge.Target target) {
    w.targets.remove(target);
    lastPresses.remove(target.map());
    if (!w.targets.isEmpty()) {
      return;
    }
    windows.remove(w.window);
    fingers.values().removeIf(w::equals);
    w.close();
    try {
      source.detach(w.window);
    }
    catch (RuntimeException | LinkageError e) {
      logger.warn("Touch source {} could not detach from a window", source.id(), e); //NON-NLS
    }
  }

  /**
   * Gives an event to the window that its finger belongs to, with only that window's fingers in it.
   * The event itself does not name a window.
   */
  private void route(TouchEvent e) {
    if (e.type() == TouchEvent.Type.CANCEL) {
      // every window: one without a finger may still have a posted action
      final List<TouchEvent> events = new ArrayList<>();
      final List<WindowTouch> all = List.copyOf(windows.values());
      for (final WindowTouch w : all) {
        events.add(only(w, e));
      }
      fingers.clear();
      for (int i = 0; i < all.size(); ++i) {
        all.get(i).onEvent(events.get(i));
      }
      return;
    }

    if (e.type() == TouchEvent.Type.DOWN && !fingers.containsKey(e.changedId())) {
      final WindowTouch landed = windowAt(e);
      if (landed != null) {
        fingers.put(e.changedId(), landed);
      }
    }
    final WindowTouch w = fingers.get(e.changedId());
    if (w == null) {
      return;
    }
    final TouchEvent own = only(w, e);
    if (e.type() == TouchEvent.Type.UP) {
      fingers.remove(e.changedId());
    }
    w.onEvent(own);
  }

  private TouchEvent only(WindowTouch w, TouchEvent e) {
    final List<TouchPoint> points = new ArrayList<>();
    for (final TouchPoint p : e.points()) {
      if (w.equals(fingers.get(p.id()))) {
        points.add(p);
      }
    }
    return new TouchEvent(e.type(), e.changedId(), points, e.timeNanos());
  }

  private WindowTouch windowAt(TouchEvent down) {
    final List<TouchGestureBridge.Target> all = new ArrayList<>();
    for (final WindowTouch w : windows.values()) {
      all.addAll(w.targets);
    }
    for (final TouchPoint p : down.points()) {
      if (p.id() == down.changedId()) {
        final TouchGestureBridge.Target t = targetAt(all, new Point((int) Math.round(p.x()), (int) Math.round(p.y())));
        for (final WindowTouch w : windows.values()) {
          if (w.targets.contains(t)) {
            return w;
          }
        }
      }
    }
    return null;
  }

  /** Finds the map at a screen point. Of several, in windows that overlap, the one with the latest real press is on top. */
  private TouchGestureBridge.Target targetAt(Collection<TouchGestureBridge.Target> targets, Point screen) {
    TouchGestureBridge.Target found = null;
    for (final TouchGestureBridge.Target t : targets) {
      if (isAt(t.map(), screen) && (found == null || lastPress(t) > lastPress(found))) {
        found = t;
      }
    }
    return found;
  }

  private long lastPress(TouchGestureBridge.Target t) {
    return lastPresses.getOrDefault(t.map(), 0L);
  }

  /** Tells whether a map's view is what the user sees at a screen point, inside the map's own panel. */
  private static boolean isAt(Map map, Point screen) {
    final JLayeredPane pane = map.getLayeredPane();
    final Point p = new Point(screen);
    SwingUtilities.convertPointFromScreen(p, pane);
    return map.getView().equals(SwingUtilities.getDeepestComponentAt(pane, p.x, p.y));
  }

  /** The gestures of one window. */
  private final class WindowTouch {
    private final Object window;
    private final List<TouchGestureBridge.Target> targets = new ArrayList<>();
    private final TouchGestureBridge bridge =
      new TouchGestureBridge(p -> targetAt(targets, p), env.eventThread(), env.dragThreshold());
    private final GestureRecognizer recognizer = new GestureRecognizer(GestureConfig.defaults(), bridge);
    private Runnable cancelTimer = () -> { };

    WindowTouch(Object window) {
      this.window = window;
    }

    void onEvent(TouchEvent e) {
      bridge.beforeEvent(e);
      recognizer.onEvent(e);
      setTimer();
    }

    private void onTimer() {
      recognizer.onTick(env.nanoTime().getAsLong());
      setTimer();
    }

    private void setTimer() {
      cancelTimer.run();
      cancelTimer = () -> { };
      final OptionalLong deadline = recognizer.nextDeadline();
      if (deadline.isPresent()) {
        // rounded up, so the timer is not early
        final long nanos = Math.max(0, deadline.getAsLong() - env.nanoTime().getAsLong());
        cancelTimer = env.scheduler().schedule((nanos + NANOS_PER_MILLI - 1) / NANOS_PER_MILLI, this::onTimer);
      }
    }

    void close() {
      cancelTimer.run();
      recognizer.reset();
      bridge.dropPending();
    }
  }
}
