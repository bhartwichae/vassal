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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Point;
import java.util.Comparator;
import java.util.List;
import javax.swing.JPanel;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * A source that fails (DESIGN.md §3, row Failure after start, and §5.1, "The source fails"; DECISIONS.md "A touch belongs
 * to a window, and a source can report failure"). "Plan a" and "plan c" are the approved 5a-0 plan, which will be DECISIONS
 * "Fallback and hit-test details".
 */
public class TouchFailureTest {

  private final IntegrationHarness h = new IntegrationHarness();

  private IntegrationHarness.Source first;
  private IntegrationHarness.Source second;
  private IntegrationHarness.Source third;
  private IntegrationHarness.TestMap a;
  private IntegrationHarness.TestMap b;

  @BeforeEach
  public void setUp() {
    h.open();
    first = h.new Source("first", 300);
    second = h.new Source("second", 200);
    third = h.new Source("third", 100);
    h.sources.clear();
    h.sources.addAll(List.of(third, first, second));
    a = h.newMap(0, 0);
    b = h.newMap(300, 0);
    h.holdEventThread();
    h.windows.put(a.map.getView(), "A");
    h.windows.put(b.map.getView(), "B");
  }

  @AfterEach
  public void tearDown() {
    h.close();
  }

  private static void rehost(IntegrationHarness.TestMap t) {
    final JPanel host = new JPanel();
    host.add(t.map.getLayeredPane());
    host.remove(t.map.getLayeredPane());
  }

  private static List<String> sorted(List<Object> windows) {
    return windows.stream().map(Object::toString).sorted(Comparator.naturalOrder()).toList();
  }

  /** The source was started once and has every current window, none of them given to it twice. */
  private static void assertRunsOnBothWindows(IntegrationHarness.Source s) {
    assertEquals(1, s.starts, s.id + " starts");
    assertEquals(List.of("A", "B"), sorted(s.attached), s.id + " windows");
    assertEquals(2, s.attachCalls, s.id + " attach calls");
    assertEquals(0, s.stops, s.id + " stops");
  }

  private static void assertUnused(IntegrationHarness.Source s) {
    assertEquals(0, s.starts, s.id + " starts");
    assertEquals(0, s.attachCalls, s.id + " attach calls");
  }

  /** A long press at the map's view point (50, 40) through one window of a source. Takes 800 ms from {@code at}. */
  private void longPress(IntegrationHarness.Source s, String window, long at) {
    final int x = "A".equals(window) ? 50 : 350;
    s.in(window).down(1, x, 40, false, at);
    h.advance(at + 600);
    s.in(window).up(1, x, 40, at + 700);
  }

  private static void assertOnePopup(IntegrationHarness.TestMap t) {
    assertEquals(1, t.synthetic.size(), "synthetic releases: " + t.synthetic);
    assertTrue(t.synthetic.get(0).isPopupTrigger());
    assertEquals(new Point(50, 40), t.synthetic.get(0).getPoint());
  }

  private void assertBothWindowsWork(IntegrationHarness.Source s, long at) {
    a.synthetic.clear();
    b.synthetic.clear();
    longPress(s, "A", at);
    longPress(s, "B", at + 1000);
    assertOnePopup(a);
    assertOnePopup(b);
  }

  private void assertNoSynthetic() {
    assertTrue(a.synthetic.isEmpty() && b.synthetic.isEmpty(), "synthetic: " + a.synthetic + b.synthetic);
  }

  /** A double tap, which needs no timer, through window A. Takes 300 ms from {@code at}. */
  private void doubleTap(IntegrationHarness.Source s, long at) {
    s.in("A").down(1, 50, 40, false, at);
    s.in("A").up(1, 50, 40, at + 50);
    s.in("A").down(1, 50, 40, false, at + 200);
    s.in("A").up(1, 50, 40, at + 250);
  }

  private void assertMouseStillWorks(IntegrationHarness.TestMap t, int x) {
    final int presses = t.realPresses;
    final int releases = t.realReleases;
    h.press(t, x, 40);
    h.release(t, x, 40, 1);
    assertEquals(presses + 1, t.realPresses);
    assertEquals(releases + 1, t.realReleases);
  }

  // The four ways to fail

  /** DESIGN.md §5.1 "The source fails", by onFailure: the next lower source takes every current window. */
  @Test
  public void onFailureStartsTheNextSourceOnEveryWindow() {
    h.support(a, b);

    first.fail("on purpose");

    assertTrue(first.stops >= 1, "the failed source is stopped");
    assertRunsOnBothWindows(second);
    assertUnused(third);
    assertBothWindowsWork(second, 1000);
  }

  /** DESIGN.md §3, row Failure after start: an exception from start is the same failure. */
  @Test
  public void startThrowingStartsTheNextSourceOnEveryWindow() {
    first.startThrows = true;

    assertDoesNotThrow(() -> h.support(a, b));

    assertEquals(1, first.starts);
    assertEquals(0, first.attachCalls);
    assertTrue(first.stops >= 1, "the failed source is stopped");
    assertRunsOnBothWindows(second);
    assertUnused(third);
    assertBothWindowsWork(second, 1000);
  }

  /** DESIGN.md §3, row Failure after start: attach of the first window throws, so the whole source fails. */
  @Test
  public void attachThrowingForTheFirstWindowStartsTheNextSource() {
    first.attachThrows.add("A");

    assertDoesNotThrow(() -> h.support(a, b));

    assertEquals(1, first.attachCalls);
    assertTrue(first.stops >= 1, "the failed source is stopped");
    assertRunsOnBothWindows(second);
    assertUnused(third);
    assertBothWindowsWork(second, 1000);
  }

  /** DESIGN.md §3: one window that appears later and cannot be attached fails the whole source. */
  @Test
  public void attachThrowingForALaterWindowStartsTheNextSource() {
    first.attachThrows.add("B");
    h.windows.remove(b.map.getView());
    final TouchSupport support = h.support(a);
    support.add(b.map);
    h.flush();
    assertUnused(second);

    h.windows.put(b.map.getView(), "B");
    assertDoesNotThrow(() -> rehost(b));
    h.flush();

    assertEquals(2, first.attachCalls);
    assertTrue(first.stops >= 1, "the failed source is stopped");
    assertRunsOnBothWindows(second);
    assertUnused(third);
    assertBothWindowsWork(second, 1000);
  }

  // Which windows and which source

  /** DESIGN.md §5.1: two maps in one window make one window for the next source. */
  @Test
  public void twoMapsInOneWindowAttachTheNextSourceOnce() {
    h.windows.put(b.map.getView(), "A");
    h.support(a, b);

    first.fail("on purpose");

    assertEquals(1, second.attachCalls);
    assertEquals(List.of("A"), second.attached);
  }

  /** DESIGN.md §5.1, "the available source with the next lower priority": an unavailable one is skipped. */
  @Test
  public void unavailableSourceInBetweenIsSkipped() {
    second.available = false;
    h.support(a, b);

    first.fail("on purpose");

    assertUnused(second);
    assertRunsOnBothWindows(third);
    assertBothWindowsWork(third, 1000);
  }

  /** DESIGN.md §5.1, "the windows that show maps now": a window that stopped showing its map is left out. */
  @Test
  public void windowGoneBeforeTheFailureIsNotAttached() {
    h.support(a, b);
    h.windows.remove(b.map.getView());
    rehost(b);
    h.flush();

    first.fail("on purpose");

    assertEquals(List.of("A"), second.attached);
    assertEquals(1, second.attachCalls);
  }

  /** DESIGN.md §3, row Lifecycle, and §5.1: a window that appears after the failure goes to the new source only. */
  @Test
  public void windowAfterTheFailureGoesToTheNewSourceOnly() {
    h.windows.remove(b.map.getView());
    final TouchSupport support = h.support(a);
    support.add(b.map);
    h.flush();
    first.fail("on purpose");
    assertEquals(List.of("A"), second.attached);

    h.windows.put(b.map.getView(), "B");
    rehost(b);
    h.flush();

    assertEquals(1, first.attachCalls);
    assertRunsOnBothWindows(second);
    assertBothWindowsWork(second, 1000);
  }

  /** Plan c: every source is probed once, also after failures. */
  @Test
  public void everySourceIsProbedExactlyOnce() {
    h.support(a, b);

    first.fail("on purpose");
    second.fail("on purpose");
    rehost(a);
    h.flush();

    assertEquals(1, third.starts);
    assertEquals(1, first.probes);
    assertEquals(1, second.probes);
    assertEquals(1, third.probes);
  }

  // Chain: plan a

  /** Every current window once on the third source; the two failed ones were tried once and stopped. */
  private void assertThirdTookOver() {
    assertTrue(first.stops >= 1, "first is stopped");
    assertTrue(second.stops >= 1, "second is stopped");
    assertEquals(1, first.starts);
    assertEquals(1, second.starts);
    assertRunsOnBothWindows(third);
    assertBothWindowsWork(third, 1000);
  }

  /** Plan a: after onFailure, the next source fails in start, and the one below takes over. */
  @Test
  public void secondSourceFailingInStartGoesOnToTheThird() {
    second.startThrows = true;
    h.support(a, b);

    assertDoesNotThrow(() -> first.fail("on purpose"));

    assertEquals(0, second.attachCalls);
    assertThirdTookOver();
  }

  /** Plan a: both upper sources fail in start, when touch is first used. */
  @Test
  public void twoSourcesFailingInStartGoOnToTheThird() {
    first.startThrows = true;
    second.startThrows = true;

    assertDoesNotThrow(() -> h.support(a, b));

    assertThirdTookOver();
  }

  /** Plan a: the next source fails while it is attached to its second window. */
  @Test
  public void secondSourceFailingInAttachGoesOnToTheThird() {
    second.attachThrows.add("B");
    h.support(a, b);

    assertDoesNotThrow(() -> first.fail("on purpose"));

    assertTrue(second.attachCalls <= 2, "no window twice: " + second.attachCalls);
    assertThirdTookOver();
  }

  /** Plan a: the next source reports a failure later. */
  @Test
  public void secondSourceFailingLaterGoesOnToTheThird() {
    h.support(a, b);
    first.fail("on purpose");
    assertRunsOnBothWindows(second);

    second.fail("on purpose");

    assertEquals(2, second.attachCalls);
    assertEquals(2, first.attachCalls);
    assertThirdTookOver();
  }

  // None left

  /** DESIGN.md §5.1, "With none left, VASSAL keeps today's mouse behaviour". */
  @Test
  public void withNoSourceLeftTheMouseStillWorks() {
    h.windows.remove(b.map.getView());
    h.sources.clear();
    h.sources.add(first);
    final TouchSupport support = h.support(a);

    assertDoesNotThrow(() -> first.fail("on purpose"));
    assertTrue(first.stops >= 1);

    h.windows.put(b.map.getView(), "B");
    assertDoesNotThrow(() -> {
      support.add(b.map);
      rehost(a);
      h.flush();
    });
    longPress(first, "A", 1000);

    assertEquals(1, first.attachCalls);
    assertEquals(1, first.starts);
    assertNoSynthetic();
    assertMouseStillWorks(a, 50);
    assertMouseStillWorks(b, 350);
  }

  /** Plan a: "until ... none is left", with every source failing in a different way. */
  @Test
  public void allSourcesFailingLeavesTheMouse() {
    first.startThrows = true;
    second.attachThrows.add("A");
    third.startThrows = true;

    assertDoesNotThrow(() -> h.support(a, b));

    assertEquals(1, first.starts);
    assertEquals(1, second.starts);
    assertEquals(1, third.starts);
    assertTrue(first.stops >= 1 && second.stops >= 1 && third.stops >= 1, "every failed source is stopped");
    assertNoSynthetic();
    assertMouseStillWorks(a, 50);
    assertMouseStillWorks(b, 350);
  }

  // Late and repeated

  /** DESIGN.md §5.1, "ignores whatever that source still sends": events after the failure is handled. */
  @Test
  public void eventsSentAfterTheFailureAreIgnored() {
    h.support(a, b);
    first.fail("on purpose");
    assertEquals(1, second.starts);

    doubleTap(first, 1000);
    longPress(first, "A", 2000);

    assertNoSynthetic();
  }

  /** DESIGN.md §3 and §5.1: events queued behind the failure report run after it and are ignored. */
  @Test
  public void eventsQueuedBehindTheFailureAreIgnored() {
    h.support(a, b);
    h.hold = true;

    first.fail("on purpose");
    doubleTap(first, 1000);
    h.flush();

    assertEquals(1, second.starts);
    assertNoSynthetic();
  }

  /** DECISIONS "A touch belongs to a window": events posted before a failure, not run when it is handled, are ignored. */
  @Test
  public void eventsPostedBeforeTheFailureButNotRunAreIgnored() {
    first.attachThrows.add("B");
    h.windows.remove(b.map.getView());
    final TouchSupport support = h.support(a);
    h.hold = true;
    doubleTap(first, 1000);

    h.windows.put(b.map.getView(), "B");
    support.add(b.map);
    h.flush();

    assertEquals(1, second.starts);
    assertNoSynthetic();
  }

  /** DESIGN.md §3 (CANCEL) and §5.1: a late CANCEL of the failed source does not touch the new source's gesture. */
  @Test
  public void lateCancelOfTheFailedSourceChangesNothing() {
    h.support(a, b);
    first.in("A").down(1, 50, 40, false, 0);
    first.fail("on purpose");
    second.in("A").down(1, 50, 40, false, 1000);

    first.in("A").cancel(1100);
    h.advance(1700);
    second.in("A").up(1, 50, 40, 1800);

    assertOnePopup(a);
    assertUnused(third);
    assertEquals(0, second.stops);
  }

  /** DESIGN.md §5.1: a late finger of the failed source does not join the new source's gesture. */
  @Test
  public void lateFingerOfTheFailedSourceChangesNothing() {
    h.support(a, b);
    first.fail("on purpose");
    second.in("A").down(1, 50, 40, false, 1000);

    first.in("A").down(2, 130, 40, false, 1100);
    first.in("A").move(2, 180, 40, 1150);
    h.advance(1700);
    second.in("A").up(1, 50, 40, 1800);

    assertOnePopup(a);
  }

  private void assertSecondUndisturbed(long at) {
    assertUnused(third);
    assertRunsOnBothWindows(second);
    assertBothWindowsWork(second, at);
  }

  /** DECISIONS "A touch belongs to a window" and §3: only the first failure of a source counts. */
  @Test
  public void secondFailureReportChangesNothing() {
    h.support(a, b);
    first.fail("on purpose");
    second.in("A").down(1, 50, 40, false, 1000);

    first.fail("again");
    h.advance(1600);
    second.in("A").up(1, 50, 40, 1700);

    assertOnePopup(a);
    assertSecondUndisturbed(2000);
  }

  /** DESIGN.md §5.1: after start threw, a report of the same source is not a new failure. */
  @Test
  public void reportAfterStartThrewChangesNothing() {
    first.startThrows = true;
    h.support(a, b);

    first.fail("late");

    assertSecondUndisturbed(1000);
  }

  /** DESIGN.md §5.1: after attach threw, a report of the same source is not a new failure. */
  @Test
  public void reportAfterAttachThrewChangesNothing() {
    first.attachThrows.add("A");
    h.support(a, b);

    first.fail("late");

    assertSecondUndisturbed(1000);
  }

  /** DESIGN.md §3, row Threading: a failure report from another thread is only posted to the event thread. */
  @Test
  public void failureFromAnotherThreadIsReposted() throws InterruptedException {
    h.support(a, b);
    h.posted = 0;
    h.hold = true;

    final Thread thread = new Thread(() -> first.fail("on purpose"));
    thread.start();
    thread.join();

    assertEquals(1, h.posted);
    assertEquals(0, first.stops);
    assertUnused(second);
    h.flush();
    assertRunsOnBothWindows(second);
  }

  /** DESIGN.md §5.1, "A CANCEL alone is routine and never counts as a failure". */
  @Test
  public void cancelAloneIsNoFailure() {
    h.support(a, b);

    first.in("A").down(1, 50, 40, false, 0);
    first.in("A").cancel(100);
    first.in("B").down(1, 350, 40, false, 200);
    first.in("B").cancel(300);

    assertEquals(0, first.stops);
    assertUnused(second);
    assertUnused(third);
    assertBothWindowsWork(first, 1000);
  }

  // Gestures in progress

  /** DECISIONS "A touch belongs to a window": a long press that is not yet due gives nothing after the failure. */
  @Test
  public void failureCancelsALongPressBeforeItsTime() {
    h.support(a, b);
    first.in("A").down(1, 50, 40, false, 0);
    h.advance(300);

    first.fail("on purpose");
    h.advance(900);
    first.in("A").up(1, 50, 40, 1000);

    assertEquals(1, second.starts);
    assertNoSynthetic();
  }

  /** DECISIONS "A touch belongs to a window": a long press that began is cancelled, a late UP gives nothing. */
  @Test
  public void failureCancelsALongPressThatBegan() {
    h.support(a, b);
    first.in("A").down(1, 50, 40, false, 0);
    h.advance(700);

    first.fail("on purpose");
    first.in("A").up(1, 50, 40, 800);

    assertEquals(1, second.starts);
    assertNoSynthetic();
  }

  /** DESIGN.md §5.1: a release posted but not run when the failure is handled is dropped. */
  @Test
  public void failureDropsAPostedRelease() {
    h.support(a, b);
    first.in("A").down(1, 50, 40, false, 0);
    h.advance(600);
    h.hold = true;
    first.in("A").up(1, 50, 40, 700);
    first.fail("on purpose");
    // the UP runs and posts the release behind the failure report
    h.runNext();
    assertEquals(2, h.queue.size(), "the failure report and the release");
    assertNoSynthetic();

    h.flush();

    assertEquals(1, second.starts);
    assertNoSynthetic();
  }

  /** DESIGN.md §5.1: a finger that was down on the failed source is no part of a gesture of the new one. */
  @Test
  public void fingerOfTheFailedSourceDoesNotReachTheNewOne() {
    h.support(a, b);
    first.in("A").down(1, 50, 40, false, 0);
    h.advance(100);
    first.fail("on purpose");

    second.in("A").down(2, 130, 40, false, 200);
    h.advance(800);
    second.in("A").up(2, 130, 40, 900);

    assertEquals(1, a.synthetic.size(), "synthetic releases: " + a.synthetic);
    assertTrue(a.synthetic.get(0).isPopupTrigger());
    assertEquals(new Point(130, 40), a.synthetic.get(0).getPoint());
    assertFalse(first.stops == 0, "the failed source is stopped");
  }
}
