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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import VASSAL.build.GameModule;
import VASSAL.build.module.EdtGameModule;
import VASSAL.build.module.GameState;
import VASSAL.build.module.GlobalOptions;
import VASSAL.build.module.Map;
import VASSAL.build.module.index.IndexManager;
import VASSAL.counters.DragBuffer;
import VASSAL.counters.KeyBuffer;
import VASSAL.preferences.Prefs;
import VASSAL.tools.DebugControls;
import VASSAL.tools.imageop.ImageOp;
import VASSAL.tools.imageop.Op;
import VASSAL.touch.api.TouchEvent;
import VASSAL.touch.api.TouchPoint;
import VASSAL.touch.api.TouchSource;

import java.awt.Component;
import java.awt.Container;
import java.awt.Point;
import java.awt.event.InputEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.JRootPane;
import javax.swing.JViewport;

import org.mockito.MockedStatic;
import org.mockito.Mockito;

/**
 * Headless harness of the touch integration tests: the VASSAL mocks and sized map of ZoomerTest, a queueing event
 * thread, a fake scheduler and clock, a touch source that keeps its active fingers like a real one, and real mouse
 * events sent to the view's listeners.
 *
 * <p>The map view is 1000 by 800 at zoom 1 inside a 200 by 100 viewport. Screen coordinates are those of the layered
 * pane's parent space, so a map is moved with its layered pane's location.</p>
 */
final class IntegrationHarness {

  static final int THRESHOLD = 10;

  private MockedStatic<GameModule> staticGm;
  private MockedStatic<GlobalOptions> staticGo;
  private MockedStatic<Op> staticOp;
  private boolean suppressAutoCenter;
  GameModule gm;

  /** The event thread's queue. */
  final ArrayDeque<Runnable> queue = new ArrayDeque<>();
  /** While true, source events are posted but not run. */
  boolean hold;
  long nanos;
  boolean enabled = true;
  int sourceLoads;
  int schedules;
  int posted;
  final List<Long> delays = new ArrayList<>();
  private final List<Timed> timers = new ArrayList<>();
  final java.util.Map<Component, Object> windows = new HashMap<>();
  /** Whether a menu is open. */
  boolean menuOpen;
  /** The windows that a modal dialog blocks. */
  final Set<Object> blocked = new HashSet<>();
  final Source source = new Source("fake", 1);
  final List<TouchSource> sources = new ArrayList<>(List.of(source));
  private boolean inReal;

  private static final class Timed {
    final long due;
    final Runnable task;

    Timed(long due, Runnable task) {
      this.due = due;
      this.task = task;
    }
  }

  /** A map with its recording local listener. */
  static final class TestMap {
    final Map map;
    final JViewport viewport;
    /** Releases that reached the map outside a real mouse dispatch, so synthetic ones. */
    final List<MouseEvent> synthetic = new ArrayList<>();
    /** Every other mouse event that reached the map outside a real mouse dispatch. */
    final List<MouseEvent> otherSynthetic = new ArrayList<>();
    int realReleases;
    int realPresses;

    TestMap(Map map) {
      this.map = map;
      this.viewport = (JViewport) map.getView().getParent();
    }

    Point viewPosition() {
      return viewport.getViewPosition();
    }
  }

  /**
   * A touch source that records what TouchSupport does with it. Its fingers are scripted per window, with {@link #in(Object)};
   * the methods without a window use the only attached one. Unlike a real source it sends no CANCEL by itself on detach or
   * stop, and a window's last sink still takes events after that, so that a test can send late ones.
   */
  final class Source implements TouchSource {
    final String id;
    final int priority;
    boolean available = true;
    boolean probeThrows;
    boolean startThrows;
    /** The windows that {@code attach} throws for. */
    final Set<Object> attachThrows = new HashSet<>();
    int probes;
    int starts;
    int stops;
    int attachCalls;
    final List<Object> attached = new ArrayList<>();
    final List<Object> detached = new ArrayList<>();
    private Consumer<Availability> onFailure;
    private final java.util.Map<Object, Fingers> fingers = new HashMap<>();

    Source(String id, int priority) {
      this.id = id;
      this.priority = priority;
    }

    @Override
    public String id() {
      return id;
    }

    @Override
    public int priority() {
      return priority;
    }

    @Override
    public Availability probe() {
      ++probes;
      if (probeThrows) {
        throw new IllegalStateException("probe fails on purpose");
      }
      return available ? Availability.yes() : Availability.no(Reason.NO_TOUCH_DEVICE, "none");
    }

    @Override
    public void start(Consumer<Availability> f) {
      ++starts;
      onFailure = f;
      if (startThrows) {
        throw new IllegalStateException("start fails on purpose");
      }
    }

    @Override
    public void attach(Object window, Consumer<TouchEvent> sink) {
      ++attachCalls;
      fingers.computeIfAbsent(window, w -> new Fingers()).sink = sink;
      if (attachThrows.contains(window)) {
        throw new IllegalStateException("attach fails on purpose");
      }
      attached.add(window);
    }

    @Override
    public void detach(Object window) {
      detached.add(window);
      attached.remove(window);
    }

    @Override
    public void stop() {
      ++stops;
      attached.clear();
    }

    /** Reports a failure, as a source does that stops working while it runs. It can be called more than once. */
    void fail(String detail) {
      onFailure.accept(Availability.no(Reason.FAILED, detail));
      if (!hold) {
        flush();
      }
    }

    /** The fingers in a window that was attached at least once. */
    Fingers in(Object window) {
      final Fingers f = fingers.get(window);
      if (f == null) {
        throw new AssertionError("never attached: " + window);
      }
      return f;
    }

    private Fingers only() {
      if (attached.size() != 1) {
        throw new AssertionError("name the window with in(), attached now: " + attached);
      }
      return in(attached.get(0));
    }

    void down(int id, double x, double y, boolean emulated, long millis) {
      only().down(id, x, y, emulated, millis);
    }

    void move(int id, double x, double y, long millis) {
      only().move(id, x, y, millis);
    }

    void up(int id, double x, double y, long millis) {
      only().up(id, x, y, millis);
    }

    void cancel(long millis) {
      only().cancel(millis);
    }
  }

  /** The fingers that a {@link Source} has down in one window. Each event goes to that window's sink. */
  final class Fingers {
    private Consumer<TouchEvent> sink;
    private final LinkedHashMap<Integer, TouchPoint> active = new LinkedHashMap<>();

    private void send(TouchEvent.Type type, int id, long millis) {
      nanos = millis * 1_000_000L;
      sink.accept(new TouchEvent(type, id, List.copyOf(active.values()), nanos));
      if (!hold) {
        flush();
      }
    }

    void down(int id, double x, double y, boolean emulated, long millis) {
      active.put(id, new TouchPoint(id, x, y, emulated));
      send(TouchEvent.Type.DOWN, id, millis);
    }

    void move(int id, double x, double y, long millis) {
      active.put(id, new TouchPoint(id, x, y, active.get(id).pointerEmulated()));
      send(TouchEvent.Type.MOVE, id, millis);
    }

    void up(int id, double x, double y, long millis) {
      active.put(id, new TouchPoint(id, x, y, active.get(id).pointerEmulated()));
      send(TouchEvent.Type.UP, id, millis);
      active.remove(id);
    }

    void cancel(long millis) {
      send(TouchEvent.Type.CANCEL, -1, millis);
      active.clear();
    }
  }

  void open() {
    final ImageOp icon = Op.load(new BufferedImage(2, 2, BufferedImage.TYPE_4BYTE_ABGR));
    staticOp = Mockito.mockStatic(Op.class);
    staticOp.when(() -> Op.load(any(String.class))).thenReturn(icon);

    staticGo = Mockito.mockStatic(GlobalOptions.class);
    staticGo.when(GlobalOptions::getInstance).thenReturn(mock(GlobalOptions.class));

    gm = mock(GameModule.class);
    when(gm.getGameState()).thenReturn(mock(GameState.class));
    when(gm.getIndexManager()).thenReturn(mock(IndexManager.class));
    when(gm.getDebugControls()).thenReturn(mock(DebugControls.class));
    final Prefs prefs = mock(Prefs.class);
    when(prefs.getValue(anyString())).thenReturn(1);
    when(gm.getPrefs()).thenReturn(prefs);
    doAnswer(i -> {
      suppressAutoCenter = i.getArgument(0);
      return null;
    }).when(gm).setSuppressAutoCenterUpdate(anyBoolean());
    when(gm.isSuppressAutoCenterUpdate()).thenAnswer(i -> suppressAutoCenter);
    staticGm = Mockito.mockStatic(GameModule.class);
    staticGm.when(GameModule::getGameModule).thenReturn(gm);
    EdtGameModule.install(gm);

    Map.activeMap = null;
    KeyBuffer.getBuffer().clear();
    DragBuffer.getBuffer().clear();
  }

  void close() {
    try {
      EdtGameModule.uninstall();
    }
    finally {
      Map.activeMap = null;
      KeyBuffer.getBuffer().clear();
      DragBuffer.getBuffer().clear();
      staticOp.close();
      staticGm.close();
      staticGo.close();
    }
  }

  /** Call once, after every map of the test is built. */
  void holdEventThread() {
    EdtGameModule.drainAndHold();
  }

  /** Sizes a map and gives it a recording local listener; {@code (x, y)} is its place on the screen. */
  TestMap setUp(Map map, int x, int y) {
    map.setAttribute(Map.EDGE_WIDTH, "1000");
    map.setAttribute(Map.EDGE_HEIGHT, "800");
    map.getView().setSize(map.getPreferredSize());
    final TestMap t = new TestMap(map);
    for (Container c = t.viewport; c != null; c = c.getParent()) {
      c.setSize(200, 100);
    }
    map.getLayeredPane().setLocation(x, y);
    map.addLocalMouseListener(new MouseAdapter() {
      @Override
      public void mousePressed(MouseEvent e) {
        if (inReal) {
          ++t.realPresses;
        }
        else {
          t.otherSynthetic.add(e);
        }
      }

      @Override
      public void mouseReleased(MouseEvent e) {
        if (inReal) {
          ++t.realReleases;
        }
        else {
          t.synthetic.add(e);
        }
      }

      @Override
      public void mouseClicked(MouseEvent e) {
        if (!inReal) {
          t.otherSynthetic.add(e);
        }
      }
    });
    return t;
  }

  TestMap newMap(int x, int y) {
    return setUp(new Map(), x, y);
  }

  /**
   * Puts a map into a root pane at the screen's origin, as VASSAL's frames do. Call it before {@link #holdEventThread()}.
   *
   * @return the root pane, 600 by 400; its content pane and layered pane are as large and have no layout manager
   */
  static JRootPane rootPane(TestMap t) {
    final JRootPane root = new JRootPane();
    root.setLayout(null);
    root.getContentPane().setLayout(null);
    root.getContentPane().add(t.map.getLayeredPane());
    for (final Component c : List.of(root, root.getLayeredPane(), root.getContentPane(), root.getGlassPane())) {
      c.setBounds(0, 0, 600, 400);
    }
    return root;
  }

  TouchSupport.Environment environment() {
    return new TouchSupport.Environment(
      () -> enabled,
      () -> {
        ++sourceLoads;
        return List.copyOf(sources);
      },
      task -> {
        ++posted;
        queue.add(task);
      },
      (delay, task) -> {
        ++schedules;
        delays.add(delay);
        final Timed timed = new Timed(nanos + delay * 1_000_000L, task);
        timers.add(timed);
        return () -> timers.remove(timed);
      },
      () -> nanos,
      windows::get,
      () -> THRESHOLD,
      () -> menuOpen,
      blocked::contains);
  }

  /** A TouchSupport with every given map added, each already showing in the window {@code "window"}. */
  TouchSupport support(TestMap... maps) {
    final TouchSupport support = new TouchSupport(environment());
    for (final TestMap t : maps) {
      windows.putIfAbsent(t.map.getView(), "window");
      support.add(t.map);
    }
    flush();
    return support;
  }

  void runNext() {
    queue.remove().run();
  }

  void flush() {
    for (int i = 0; !queue.isEmpty(); ++i) {
      if (i > 1000) {
        throw new AssertionError("the event queue does not empty");
      }
      runNext();
    }
  }

  /** Moves the clock on and runs the timers that fall due. */
  void advance(long millis) {
    nanos = millis * 1_000_000L;
    for (int i = 0; i < 100; ++i) {
      Timed next = null;
      for (final Timed t : timers) {
        if (t.due <= nanos && (next == null || t.due < next.due)) {
          next = t;
        }
      }
      if (next == null) {
        return;
      }
      timers.remove(next);
      next.task.run();
      flush();
    }
    throw new AssertionError("the timer reschedules itself without end");
  }

  // Real mouse events

  private void real(TestMap t, int id, int screenX, int screenY, int modifiers, int clickCount, int button) {
    final Component view = t.map.getView();
    final Point p = t.viewPosition();
    final Component pane = t.map.getLayeredPane();
    final MouseEvent e = new MouseEvent(view, id, nanos / 1_000_000L, modifiers,
      screenX - pane.getX() + p.x, screenY - pane.getY() + p.y, screenX, screenY, clickCount, false, button);
    inReal = true;
    try {
      for (final MouseListener l : view.getMouseListeners()) {
        if (id == MouseEvent.MOUSE_PRESSED) {
          l.mousePressed(e);
        }
        else {
          l.mouseReleased(e);
        }
      }
    }
    finally {
      inReal = false;
    }
  }

  void press(TestMap t, int x, int y) {
    real(t, MouseEvent.MOUSE_PRESSED, x, y, InputEvent.BUTTON1_DOWN_MASK, 1, MouseEvent.BUTTON1);
  }

  void release(TestMap t, int x, int y, int clickCount) {
    real(t, MouseEvent.MOUSE_RELEASED, x, y, 0, clickCount, MouseEvent.BUTTON1);
  }

  void press(TestMap t, int x, int y, int button, int modifiers) {
    real(t, MouseEvent.MOUSE_PRESSED, x, y, modifiers, 1, button);
  }

  void release(TestMap t, int x, int y, int button, int modifiers) {
    real(t, MouseEvent.MOUSE_RELEASED, x, y, modifiers, 1, button);
  }

  // Whole gestures, as Tier 1 sends them: the real event first, then the touch event

  void tap(TestMap t, int x, int y, long at) {
    press(t, x, y);
    source.down(1, x, y, true, at);
    release(t, x, y, 1);
    source.up(1, x, y, at + 50);
  }

  /** Everything of a long press except the lift, which ends at {@code at + 700}. */
  void holdFinger(TestMap t, int x, int y, long at) {
    press(t, x, y);
    source.down(1, x, y, true, at);
    advance(at + 600);
  }

  void longPress(TestMap t, int x, int y, long at) {
    holdFinger(t, x, y, at);
    release(t, x, y, 1);
    source.up(1, x, y, at + 700);
  }
}
