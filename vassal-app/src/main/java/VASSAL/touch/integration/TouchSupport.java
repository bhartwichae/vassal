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
import java.awt.Dialog;
import java.awt.Point;
import java.awt.Window;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.OptionalLong;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import javax.swing.MenuSelectionManager;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Connects a {@link TouchSource} to the maps: the entry point of touch support (DESIGN.md §6).
 *
 * <p>While the global preference {@link #TOUCH_ENABLED} is off, which is the default, it does nothing at all. While it is
 * on, the first map loads the sources and starts the best one that is available (DESIGN.md §5.1). If a source fails, when it starts or
 * later, the next best one takes its place. If there is none left, that is logged and the maps keep their mouse behaviour.</p>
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
    () -> GlobalOptions.getInstance().getDragThreshold(),
    () -> MenuSelectionManager.defaultManager().getSelectedPath().length > 0,
    window -> isBlockedByDialog(window, Window.getWindows())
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
   * @param menuOpen tells whether a Swing menu or popup menu is open
   * @param blockedByDialog tells whether a modal dialog keeps the user out of a window that {@code windowOf} found
   */
  record Environment(BooleanSupplier enabled, Supplier<List<TouchSource>> sources, Executor eventThread,
                     Scheduler scheduler, LongSupplier nanoTime, Function<Component, Object> windowOf,
                     IntSupplier dragThreshold, BooleanSupplier menuOpen, Predicate<Object> blockedByDialog) {
  }

  /** What a source said when it was probed. */
  private record Probe(TouchSource source, TouchSource.Availability availability) {
  }

  private final Environment env;

  /** The running source. Null before the first map, and for good once no source is left. */
  private TouchSource source;
  private boolean sourcesLoaded;

  /** The available sources that were not started yet, best first. A source leaves the list when it is tried, so it gets one try. */
  private final List<TouchSource> untried = new ArrayList<>();

  /** The windows of the maps that are showing, while a source runs. */
  private final java.util.Map<Object, WindowTouch> windows = new LinkedHashMap<>();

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
      final RealMouse mouse = new RealMouse();
      final TouchGestureBridge.Target target = new TouchGestureBridge.Target(map, mouse);
      map.getView().addMouseListener(mouse);
      map.getView().addHierarchyListener(e -> updateWindow(target));
      updateWindow(target);
    }
    catch (RuntimeException | LinkageError e) {
      logger.error("Touch input could not be set up for a map", e); //NON-NLS
    }
  }

  /**
   * Tells whether a modal dialog may keep the user out of a window (DESIGN.md §6, "Which map a touch belongs to"). Swing has no
   * public method for that, so this is strict: every showing modal dialog counts, except the window itself and its owners.
   *
   * @param window the window
   * @param all every window of the program
   * @return true if one of them is such a dialog
   */
  static boolean isBlockedByDialog(Object window, Window... all) {
    for (final Window w : all) {
      if (w instanceof Dialog && w.isShowing() && ((Dialog) w).isModal() && !isSameOrOwner(w, window)) {
        return true;
      }
    }
    return false;
  }

  private static boolean isSameOrOwner(Window w, Object window) {
    for (Object o = window; o instanceof Window; o = ((Window) o).getOwner()) {
      if (w.equals(o)) {
        return true;
      }
    }
    return false;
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

  /** Loads the sources and starts the best one on the first call. Later calls only tell whether one runs. */
  private boolean sourceRuns() {
    if (!sourcesLoaded) {
      sourcesLoaded = true;
      findAvailable(env.sources().get());
      startNext();
    }
    return source != null;
  }

  /** Probes every source, once. */
  private void findAvailable(List<TouchSource> sources) {
    final List<Probe> unavailable = new ArrayList<>();
    for (final TouchSource s : sources) {
      final Probe p = new Probe(s, probe(s));
      if (p.availability().available()) {
        untried.add(s);
      }
      else {
        unavailable.add(p);
      }
    }
    untried.sort(Comparator.comparingInt(TouchSource::priority).reversed().thenComparing(TouchSource::id));

    for (final Probe p : unavailable) {
      final TouchSource.Availability a = p.availability();
      // if another source can run, only one that is broken, not just unsuitable, needs attention
      if (untried.isEmpty() || a.reason() == TouchSource.Reason.FAILED) {
        logger.warn("Touch source {} is not used: {} {}", p.source().id(), a.reason(), a.detail()); //NON-NLS
      }
      else {
        logger.info("Touch source {} is not used: {} {}", p.source().id(), a.reason(), a.detail()); //NON-NLS
      }
    }
  }

  /**
   * Starts the best source that was not tried yet and attaches it to every window that shows a map. If it fails on the way, the
   * next one starts afresh, until one has every window or none is left.
   */
  private void startNext() {
    while (!untried.isEmpty()) {
      final TouchSource s = untried.remove(0);
      try {
        s.start(a -> env.eventThread().execute(() -> onFailure(s, a)));
        source = s;
        for (final WindowTouch w : List.copyOf(windows.values())) {
          attach(w.window, w.targets);
        }
        logger.info("Touch input uses {}", s.id()); //NON-NLS
        return;
      }
      catch (RuntimeException | LinkageError e) {
        logger.warn("Touch source {} failed: {}", s.id(), TouchSource.Reason.FAILED, e); //NON-NLS
        release(s);
      }
    }
    windows.clear();
    logger.warn("Touch input is not available: there is no touch source to use"); //NON-NLS
  }

  /** Handles a source's own failure report. Only the running source can fail, so a second report or a late one does nothing. */
  private void onFailure(TouchSource s, TouchSource.Availability a) {
    if (s.equals(source)) {
      logger.warn("Touch source {} failed: {}", s.id(), a); //NON-NLS
      release(s);
      startNext();
    }
  }

  /** Ends every gesture, and stops a source that failed. What it sent before, or still sends, goes to closed windows and is ignored. */
  private void release(TouchSource s) {
    source = null;
    for (final WindowTouch w : windows.values()) {
      w.close();
    }
    try {
      s.stop();
    }
    catch (RuntimeException | LinkageError e) {
      logger.debug("Touch source {} did not stop", s.id(), e); //NON-NLS
    }
  }

  private static TouchSource.Availability probe(TouchSource s) {
    try {
      return s.probe();
    }
    catch (RuntimeException | LinkageError e) {
      return TouchSource.Availability.no(TouchSource.Reason.FAILED, e.toString());
    }
  }

  /** Attaches the source to the window that a map is showing in now, and detaches it from one that shows no map any more. */
  private void updateWindow(TouchGestureBridge.Target target) {
    if (source == null) {
      return;
    }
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
    final List<TouchGestureBridge.Target> targets = new ArrayList<>();
    targets.add(target);
    final TouchSource s = source;
    try {
      attach(window, targets);
    }
    catch (RuntimeException | LinkageError e) {
      logger.warn("Touch source {} failed: it could not attach to a window", s.id(), e); //NON-NLS
      release(s);
      startNext();
    }
  }

  /** Attaches the running source to a window, with new gesture state. The window is known even if this throws. */
  private void attach(Object window, List<TouchGestureBridge.Target> targets) {
    final WindowTouch w = new WindowTouch(window, targets);
    windows.put(window, w);
    source.attach(window, e -> env.eventThread().execute(() -> w.route(e)));
  }

  private void leave(WindowTouch w, TouchGestureBridge.Target target) {
    w.targets.remove(target);
    if (!w.targets.isEmpty()) {
      return;
    }
    windows.remove(w.window);
    w.close();
    try {
      source.detach(w.window);
    }
    catch (RuntimeException | LinkageError e) {
      logger.warn("Touch source {} could not detach from a window", source.id(), e); //NON-NLS
    }
  }

  /**
   * Finds the map that a finger at a screen point of a window may act on now (DESIGN.md §6, "Which map a touch belongs to").
   *
   * @return the map, or null if there is none there, something is above it, a menu is open or a dialog blocks the window
   */
  private TouchGestureBridge.Target targetAt(WindowTouch w, Point screen) {
    if (env.menuOpen().getAsBoolean() || env.blockedByDialog().test(w.window)) {
      return null;
    }
    for (final TouchGestureBridge.Target t : w.targets) {
      if (isOnTop(t.map().getView(), screen)) {
        return t;
      }
    }
    return null;
  }

  /** Tells whether a view is the deepest component at a screen point, searched from the root pane of its window. */
  private static boolean isOnTop(Component view, Point screen) {
    Component root = view;
    while (root.getParent() != null && !(root.getParent() instanceof Window)) {
      root = root.getParent();
    }
    final Point p = new Point(screen);
    SwingUtilities.convertPointFromScreen(p, root);
    return view.equals(SwingUtilities.getDeepestComponentAt(root, p.x, p.y));
  }

  /** The gestures of one window, from one source. */
  private final class WindowTouch {
    private final Object window;
    private final List<TouchGestureBridge.Target> targets;
    private final TouchGestureBridge bridge =
      new TouchGestureBridge(p -> targetAt(this, p), env.eventThread(), env.dragThreshold());
    private final GestureRecognizer recognizer = new GestureRecognizer(GestureConfig.defaults(), bridge);

    /** The ids of the fingers that landed on a map and have not lifted yet. */
    private final Set<Integer> fingers = new HashSet<>();
    private Runnable cancelTimer = () -> { };
    private boolean closed;

    WindowTouch(Object window, List<TouchGestureBridge.Target> targets) {
      this.window = window;
      this.targets = targets;
    }

    /** Takes an event from the source. A finger that did not land on a map is ignored until it lifts. */
    void route(TouchEvent e) {
      if (closed) {
        return;
      }
      if (e.type() == TouchEvent.Type.DOWN && landsOnMap(e)) {
        fingers.add(e.changedId());
      }
      if (e.type() != TouchEvent.Type.CANCEL && !fingers.contains(e.changedId())) {
        return;
      }

      final List<TouchPoint> points = new ArrayList<>();
      for (final TouchPoint p : e.points()) {
        if (fingers.contains(p.id())) {
          points.add(p);
        }
      }
      if (e.type() == TouchEvent.Type.CANCEL) {
        fingers.clear();
      }
      else if (e.type() == TouchEvent.Type.UP) {
        fingers.remove(e.changedId());
      }

      final TouchEvent own = new TouchEvent(e.type(), e.changedId(), points, e.timeNanos());
      bridge.beforeEvent(own);
      recognizer.onEvent(own);
      setTimer();
    }

    private boolean landsOnMap(TouchEvent down) {
      for (final TouchPoint p : down.points()) {
        if (p.id() == down.changedId()) {
          return targetAt(this, new Point((int) Math.round(p.x()), (int) Math.round(p.y()))) != null;
        }
      }
      return false;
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

    /** Ends the gestures, drops what is posted, and ignores every later event. */
    void close() {
      closed = true;
      cancelTimer.run();
      recognizer.reset();
      bridge.dropPending();
    }
  }
}
