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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import VASSAL.preferences.Prefs;

import java.awt.Point;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JPanel;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

/** TouchSupport: the preference, source selection (DESIGN.md §5.1), windows (§3, Lifecycle), threading and timer. */
public class TouchSupportTest {

  private final IntegrationHarness h = new IntegrationHarness();

  @BeforeEach
  public void setUp() {
    h.open();
  }

  @AfterEach
  public void tearDown() {
    h.close();
  }

  private IntegrationHarness.TestMap oneMap() {
    final IntegrationHarness.TestMap t = h.newMap(0, 0);
    h.holdEventThread();
    return t;
  }

  private static Object[][] listeners(JComponent view) {
    return new Object[][] {
      view.getMouseListeners(),
      view.getMouseMotionListeners(),
      view.getHierarchyListeners(),
      view.getHierarchyBoundsListeners()
    };
  }

  /** Fires a hierarchy event at the view. */
  private static void rehost(IntegrationHarness.TestMap t, JPanel host) {
    host.add(t.map.getLayeredPane());
    host.remove(t.map.getLayeredPane());
  }

  private static void assertListenersUnchanged(Object[][] before, JComponent view) {
    final Object[][] after = listeners(view);
    for (int i = 0; i < before.length; ++i) {
      assertArrayEquals(before[i], after[i], "listener kind " + i);
    }
  }

  private void assertMouseStillWorks(IntegrationHarness.TestMap t) {
    h.press(t, 50, 40);
    h.release(t, 50, 40, 1);
    assertEquals(1, t.realPresses);
    assertEquals(1, t.realReleases);
  }

  // Touch off

  /** DESIGN.md §7 "Mouse-only users": off means no listener, no service loading, no timer. */
  @Test
  public void touchOffDoesNothingAtAll() {
    final IntegrationHarness.TestMap t = oneMap();
    h.enabled = false;
    h.windows.put(t.map.getView(), "window");
    final Object[][] before = listeners(t.map.getView());

    new TouchSupport(h.environment()).add(t.map);
    rehost(t, new JPanel());

    assertListenersUnchanged(before, t.map.getView());
    assertEquals(0, h.sourceLoads);
    assertEquals(0, h.source.probes);
    assertEquals(0, h.source.starts);
    assertEquals(0, h.source.attachCalls);
    assertEquals(0, h.schedules);
    assertEquals(0, h.posted);
    assertMouseStillWorks(t);
  }

  /** DESIGN.md §7, row touchEnabled: a missing value is the default, off. */
  @Test
  public void registerWithoutAStoredPreferenceDoesNothing() {
    final IntegrationHarness.TestMap t = oneMap();
    final Object[][] before = listeners(t.map.getView());

    try (MockedStatic<Prefs> prefs = Mockito.mockStatic(Prefs.class)) {
      final Prefs global = mock(Prefs.class);
      prefs.when(Prefs::getGlobalPrefs).thenReturn(global);

      TouchSupport.register(t.map);
    }

    assertListenersUnchanged(before, t.map.getView());
    assertMouseStillWorks(t);
  }

  /** Javadoc of TouchSupport.register (not in the spec): it never throws a RuntimeException. */
  @Test
  public void registerDoesNotThrowWhenThePreferencesFail() {
    final IntegrationHarness.TestMap t = oneMap();

    try (MockedStatic<Prefs> prefs = Mockito.mockStatic(Prefs.class)) {
      prefs.when(Prefs::getGlobalPrefs).thenThrow(new IllegalStateException("prefs fail on purpose"));

      assertDoesNotThrow(() -> TouchSupport.register(t.map));
    }
  }

  // Selection

  /** DESIGN.md §5.1: every source is probed; the available one with the highest priority is started. */
  @Test
  public void highestAvailablePriorityWins() {
    final IntegrationHarness.TestMap t = oneMap();
    final IntegrationHarness.Source low = h.new Source("a", 100);
    final IntegrationHarness.Source high = h.new Source("b", 200);
    final IntegrationHarness.Source unavailable = h.new Source("c", 300);
    unavailable.available = false;
    h.sources.clear();
    h.sources.addAll(List.of(low, unavailable, high));

    h.support(t);

    assertEquals(1, low.probes);
    assertEquals(1, high.probes);
    assertEquals(1, unavailable.probes);
    assertEquals(1, high.starts);
    assertEquals(0, low.starts + unavailable.starts);
    assertEquals(List.of("window"), high.attached);
    assertEquals(0, low.attachCalls + unavailable.attachCalls);
  }

  private void assertTieGoesToTheLowerId(boolean lowerFirst) {
    final IntegrationHarness.TestMap t = oneMap();
    final IntegrationHarness.Source a = h.new Source("a", 100);
    final IntegrationHarness.Source b = h.new Source("b", 100);
    h.sources.clear();
    h.sources.addAll(lowerFirst ? List.of(a, b) : List.of(b, a));

    h.support(t);

    assertEquals(1, a.starts);
    assertEquals(0, b.starts);
  }

  /** DESIGN.md §5.1: a tie goes to the lower id(); here it is listed first. */
  @Test
  public void tieGoesToTheLowerIdListedFirst() {
    assertTieGoesToTheLowerId(true);
  }

  /** DESIGN.md §5.1: a tie goes to the lower id(); here it is listed last. */
  @Test
  public void tieGoesToTheLowerIdListedLast() {
    assertTieGoesToTheLowerId(false);
  }

  /** DESIGN.md §5.1: none available installs nothing and keeps mouse behaviour. */
  @Test
  public void noneAvailableStartsNothing() {
    final IntegrationHarness.TestMap t = oneMap();
    h.source.available = false;

    h.support(t);

    assertEquals(1, h.source.probes);
    assertEquals(0, h.source.starts);
    assertEquals(0, h.source.attachCalls);
    assertEquals(0, h.schedules);
    assertMouseStillWorks(t);
  }

  /**
   * DESIGN.md §5.1, "The source fails", and DECISIONS "A touch belongs to a window, and a source can report failure":
   * start throws, so the lower source takes over.
   */
  @Test
  public void startThrowingFallsBackToTheLowerSource() {
    final IntegrationHarness.TestMap t = oneMap();
    final IntegrationHarness.Source low = h.new Source("a", 0);
    h.source.startThrows = true;
    h.sources.add(low);

    assertDoesNotThrow(() -> h.support(t));

    assertEquals(1, h.source.starts);
    assertEquals(1, low.starts);
    assertEquals(0, h.source.attachCalls);
    assertEquals(List.of("window"), low.attached);
    assertMouseStillWorks(t);
  }

  /** DECISIONS "A source that stops later": a throwing probe is a failure, not an exception for the map. */
  @Test
  public void probeThrowingIsNotThrownOn() {
    final IntegrationHarness.TestMap t = oneMap();
    h.source.probeThrows = true;

    assertDoesNotThrow(() -> h.support(t));

    assertEquals(0, h.source.starts);
    assertEquals(0, h.source.attachCalls);
    assertMouseStillWorks(t);
  }

  /** DESIGN.md §5.1: a source whose probe throws is not available; another one that is available is picked. */
  @Test
  public void probeThrowingLeavesTheOtherSources() {
    final IntegrationHarness.TestMap t = oneMap();
    final IntegrationHarness.Source low = h.new Source("a", 0);
    h.source.probeThrows = true;
    h.sources.add(low);

    h.support(t);

    assertEquals(1, low.starts);
  }

  /** Javadoc of TouchSupport.register: a source class that does not link cannot stop a map from loading. */
  @Test
  public void linkageErrorWhileLoadingSourcesIsNotThrown() {
    final IntegrationHarness.TestMap t = oneMap();
    final TouchSupport.Environment e = h.environment();
    final TouchSupport support = new TouchSupport(new TouchSupport.Environment(e.enabled(), () -> {
      throw new NoClassDefFoundError("on purpose");
    }, e.eventThread(), e.scheduler(), e.nanoTime(), e.windowOf(), e.dragThreshold(),
      e.menuOpen(), e.blockedByDialog()));

    assertDoesNotThrow(() -> support.add(t.map));
    assertMouseStillWorks(t);
  }

  // Windows

  /** DECISIONS "Bridge rules", 8: a window that goes away takes its gesture, timer and posted release with it. */
  @Test
  public void windowGoneInMidGestureSendsNothing() {
    final IntegrationHarness.TestMap t = oneMap();
    h.support(t);
    final JPanel host = new JPanel();

    // posted release
    h.source.down(1, 50, 40, false, 0);
    h.advance(600);
    h.hold = true;
    h.source.up(1, 50, 40, 700);
    h.runNext();
    assertEquals(1, h.queue.size());
    h.windows.remove(t.map.getView());
    rehost(t, host);
    h.flush();
    h.hold = false;
    assertTrue(t.synthetic.isEmpty());

    // finger still down, then the window comes back before it lifts
    h.windows.put(t.map.getView(), "window");
    rehost(t, host);
    h.source.down(1, 50, 40, false, 2000);
    h.windows.remove(t.map.getView());
    rehost(t, host);
    h.windows.put(t.map.getView(), "window");
    rehost(t, host);
    h.advance(2700);
    h.source.up(1, 50, 40, 2800);
    assertTrue(t.synthetic.isEmpty());
  }

  /** Javadoc of TouchSupport.add (not in the spec): a view already in a window is attached at once, once. */
  @Test
  public void twoMapsInOneWindowAttachOnce() {
    final IntegrationHarness.TestMap a = h.newMap(0, 0);
    final IntegrationHarness.TestMap b = h.newMap(300, 0);
    h.holdEventThread();

    h.support(a, b);

    assertEquals(1, h.sourceLoads);
    assertEquals(1, h.source.starts);
    assertEquals(1, h.source.attachCalls);
    assertEquals(List.of("window"), h.source.attached);
  }

  /** DESIGN.md §3, row Lifecycle and DECISIONS "Bridge rules", 8: attach when shown, detach with the last view. */
  @Test
  public void windowIsDetachedWhenItsLastMapLeaves() {
    final IntegrationHarness.TestMap a = h.newMap(0, 0);
    final IntegrationHarness.TestMap b = h.newMap(300, 0);
    h.holdEventThread();
    final JPanel host = new JPanel();
    final TouchSupport support = new TouchSupport(h.environment());
    support.add(a.map);
    support.add(b.map);
    assertEquals(0, h.source.attachCalls);

    h.windows.put(a.map.getView(), "window");
    rehost(a, host);
    h.windows.put(b.map.getView(), "window");
    rehost(b, host);
    h.flush();
    assertEquals(1, h.source.attachCalls);

    h.windows.remove(a.map.getView());
    rehost(a, host);
    h.flush();
    assertTrue(h.source.detached.isEmpty());

    h.windows.remove(b.map.getView());
    rehost(b, host);
    h.flush();
    assertEquals(List.of("window"), h.source.detached);
    assertTrue(h.source.attached.isEmpty());
  }

  /** DECISIONS "Bridge rules", 8: a view that moves to another window moves the attachment. */
  @Test
  public void mapThatChangesWindowIsReattached() {
    final IntegrationHarness.TestMap t = oneMap();
    h.support(t);

    h.windows.put(t.map.getView(), "other");
    rehost(t, new JPanel());
    h.flush();

    assertEquals(List.of("window"), h.source.detached);
    assertEquals(List.of("other"), h.source.attached);
  }

  /** DESIGN.md §9, N7 and DECISIONS "Bridge rules", 7: each window gets only its own fingers. */
  @Test
  public void fingersInTwoWindowsDoNotMakeOneGesture() {
    final IntegrationHarness.TestMap a = h.newMap(0, 0);
    final IntegrationHarness.TestMap b = h.newMap(300, 0);
    h.holdEventThread();
    h.windows.put(a.map.getView(), "A");
    h.windows.put(b.map.getView(), "B");
    h.support(a, b);
    assertEquals(List.of("A", "B"), h.source.attached);

    h.source.in("A").down(1, 50, 40, false, 0);
    h.source.in("B").down(2, 360, 60, false, 100);
    h.advance(700);
    h.source.in("A").up(1, 50, 40, 800);
    h.source.in("B").up(2, 360, 60, 900);

    assertEquals(1, a.synthetic.size());
    assertEquals(new Point(50, 40), a.synthetic.get(0).getPoint());
    assertEquals(1, b.synthetic.size());
    assertEquals(new Point(60, 60), b.synthetic.get(0).getPoint());
  }

  /** DESIGN.md §6: the bridge finds the map view under the gesture's point, also within one window. */
  @Test
  public void gestureGoesToTheMapUnderTheFinger() {
    final IntegrationHarness.TestMap a = h.newMap(0, 0);
    final IntegrationHarness.TestMap b = h.newMap(300, 0);
    h.holdEventThread();
    h.support(a, b);

    h.longPress(b, 360, 60, 0);

    assertTrue(a.synthetic.isEmpty());
    assertEquals(1, b.synthetic.size());
    assertEquals(new Point(60, 60), b.synthetic.get(0).getPoint());
  }

  // Threading and timer

  /** DESIGN.md §3, row Threading: a sink call from another thread is only re-posted. */
  @Test
  public void sinkCallFromAnotherThreadIsReposted() throws InterruptedException {
    final IntegrationHarness.TestMap t = oneMap();
    h.support(t);
    h.posted = 0;
    h.hold = true;

    final Thread thread = new Thread(() -> h.source.down(1, 50, 40, false, 0));
    thread.start();
    thread.join();

    assertEquals(1, h.posted);
    assertEquals(0, h.schedules);
    h.flush();
    assertTrue(h.schedules > 0, "the timer starts once the event runs on the event thread");
  }

  /**
   * DESIGN.md §6: onTick is driven from nextDeadline() by the timer. The UP is stamped just before the deadline but
   * runs after the timer, so only a tick can have made this a long press.
   */
  @Test
  public void timerDrivesTheLongPress() {
    final IntegrationHarness.TestMap t = oneMap();
    h.support(t);

    h.source.down(1, 50, 40, false, 0);
    assertEquals(1, h.delays.size());
    final long delay = h.delays.get(0);
    assertTrue(delay >= 600 && delay <= 601, "delay " + delay);
    h.advance(601);
    h.source.up(1, 50, 40, 599);

    assertEquals(1, t.synthetic.size());
    assertTrue(t.synthetic.get(0).isPopupTrigger());
  }

  /** DECISIONS "A source that stops later": a CANCEL ends the gesture, later fingers and the mouse still work. */
  @Test
  public void cancelEndsTheGestureAndLaterEventsStillWork() {
    final IntegrationHarness.TestMap t = oneMap();
    h.support(t);

    h.source.down(1, 50, 40, false, 0);
    h.advance(600);
    h.source.cancel(650);
    h.advance(1500);
    assertTrue(t.synthetic.isEmpty());
    assertMouseStillWorks(t);

    h.source.down(1, 50, 40, false, 2000);
    h.advance(2600);
    h.source.up(1, 50, 40, 2700);

    assertEquals(1, t.synthetic.size());
  }
}
