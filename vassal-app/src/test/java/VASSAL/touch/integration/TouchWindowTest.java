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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import VASSAL.build.module.map.Zoomer;

import java.awt.Dialog;
import java.awt.Point;
import java.awt.Window;
import java.awt.event.MouseEvent;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.JRootPane;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Which map a touch belongs to (DESIGN.md §3, row Which window, and §6 "Which map a touch belongs to"): the window comes
 * from the sink, and the three checks run at DOWN, when a synthetic event is due and when a pan or pinch begins.
 */
public class TouchWindowTest {

  private final IntegrationHarness h = new IntegrationHarness();

  private IntegrationHarness.TestMap a;
  private IntegrationHarness.TestMap b;
  private IntegrationHarness.TestMap t;
  private JRootPane root;

  @BeforeEach
  public void setUp() {
    h.open();
  }

  @AfterEach
  public void tearDown() {
    h.close();
  }

  /** Two maps at the same place on the screen, one in window A and one in window B. */
  private void twoOverlappingWindows() {
    a = h.newMap(0, 0);
    b = h.newMap(0, 0);
    IntegrationHarness.rootPane(a);
    IntegrationHarness.rootPane(b);
    h.holdEventThread();
    h.windows.put(a.map.getView(), "A");
    h.windows.put(b.map.getView(), "B");
    h.support(a, b);
  }

  /** One map in a root pane in window A. */
  private void oneWindow() {
    t = h.newMap(0, 0);
    root = IntegrationHarness.rootPane(t);
    h.holdEventThread();
    h.windows.put(t.map.getView(), "A");
    h.support(t);
  }

  private static void assertOnePopup(IntegrationHarness.TestMap map, int x, int y) {
    assertEquals(1, map.synthetic.size(), "synthetic releases: " + map.synthetic);
    assertTrue(map.synthetic.get(0).isPopupTrigger());
    assertEquals(new Point(x, y), map.synthetic.get(0).getPoint());
  }

  private static void assertNothing(IntegrationHarness.TestMap map) {
    assertTrue(map.synthetic.isEmpty(), "synthetic releases: " + map.synthetic);
    assertTrue(map.otherSynthetic.isEmpty(), "other synthetic events: " + map.otherSynthetic);
  }

  /** Puts a component into the root pane's layered pane, above the content pane that holds the map. */
  private JPanel coverWith(int x, int y, int width, int height) {
    final JPanel cover = new JPanel();
    root.getLayeredPane().add(cover, JLayeredPane.POPUP_LAYER);
    cover.setBounds(x, y, width, height);
    return cover;
  }

  // Which window

  private void longPressInBothWindows(String first, String second) {
    twoOverlappingWindows();

    h.source.in(first).down(1, 50, 40, false, 0);
    h.source.in(second).down(1, 50, 40, false, 100);
    h.advance(800);
    h.source.in(first).up(1, 50, 40, 900);
    h.source.in(second).up(1, 50, 40, 1000);

    assertOnePopup(a, 50, 40);
    assertOnePopup(b, 50, 40);
  }

  /** DESIGN.md §3, rows Which window and interface TouchPoint id; §6: same point and id in two windows, A first. */
  @Test
  public void sameIdAtTheSamePointInTwoWindowsGivesTwoGesturesAFirst() {
    longPressInBothWindows("A", "B");
  }

  /** As above, window B first (DESIGN.md §3, row Which window). */
  @Test
  public void sameIdAtTheSamePointInTwoWindowsGivesTwoGesturesBFirst() {
    longPressInBothWindows("B", "A");
  }

  /** DESIGN.md §3, row Which window: only window A's sink got the touch, so only A's map gets the gesture. */
  @Test
  public void touchOfWindowAGoesToTheMapOfWindowA() {
    twoOverlappingWindows();

    h.source.in("A").down(1, 50, 40, false, 0);
    h.advance(600);
    h.source.in("A").up(1, 50, 40, 700);

    assertOnePopup(a, 50, 40);
    assertNothing(b);
  }

  /** DESIGN.md §3, row Which window: only window B's sink got the touch, so only B's map gets the gesture. */
  @Test
  public void touchOfWindowBGoesToTheMapOfWindowB() {
    twoOverlappingWindows();

    h.source.in("B").down(1, 50, 40, false, 0);
    h.advance(600);
    h.source.in("B").up(1, 50, 40, 700);

    assertOnePopup(b, 50, 40);
    assertNothing(a);
  }

  /** DECISIONS "A touch belongs to a window": replaces "Bridge rules" 7, the latest real press no longer decides. */
  @Test
  public void latestRealPressDoesNotDecideTheWindow() {
    twoOverlappingWindows();

    h.press(a, 50, 40);
    h.release(a, 50, 40, 1);
    h.source.in("B").down(1, 50, 40, false, 1000);
    h.advance(1600);
    h.source.in("B").up(1, 50, 40, 1700);

    assertOnePopup(b, 50, 40);
    assertNothing(a);
  }

  /** DESIGN.md §6, "one GestureRecognizer per window": a tap in A and a tap in B are no double tap. */
  @Test
  public void tapsInTwoWindowsAreNoDoubleTap() {
    twoOverlappingWindows();

    h.source.in("A").down(1, 50, 40, false, 0);
    h.source.in("A").up(1, 50, 40, 50);
    h.source.in("B").down(1, 50, 40, false, 200);
    h.source.in("B").up(1, 50, 40, 250);

    assertNothing(a);
    assertNothing(b);
  }

  /** DESIGN.md §3, TouchEvent CANCEL: it cancels the touches of that window only. */
  @Test
  public void cancelInOneWindowLeavesTheOtherGestureRunning() {
    twoOverlappingWindows();

    h.source.in("A").down(1, 50, 40, false, 0);
    h.source.in("B").down(1, 50, 40, false, 100);
    h.source.in("A").cancel(200);
    h.advance(800);
    h.source.in("B").up(1, 50, 40, 900);

    assertNothing(a);
    assertOnePopup(b, 50, 40);
  }

  // Checks at DOWN

  /** The finger that just went down at (50, 40) must stay ignored; the obstacle is removed first. */
  private void assertIgnoredUntilLiftThenNextWorks(Runnable removeObstacle) {
    removeObstacle.run();
    h.advance(600);
    h.source.up(1, 50, 40, 700);
    assertNothing(t);

    h.source.down(1, 50, 40, false, 2000);
    h.advance(2600);
    h.source.up(1, 50, 40, 2700);
    assertOnePopup(t, 50, 40);
  }

  /** DESIGN.md §6, check 1: a component above the map in the root pane hides it. */
  @Test
  public void componentAboveTheMapAtDownIgnoresTheFinger() {
    oneWindow();
    final JPanel cover = coverWith(0, 0, 600, 400);

    h.source.down(1, 50, 40, false, 0);

    assertIgnoredUntilLiftThenNextWorks(() -> root.getLayeredPane().remove(cover));
  }

  /** DESIGN.md §6, check 1, control: a component above the map but away from the finger does not hide it. */
  @Test
  public void componentAwayFromTheFingerDoesNotBlock() {
    oneWindow();
    coverWith(300, 200, 50, 50);

    h.source.down(1, 50, 40, false, 0);
    h.advance(600);
    h.source.up(1, 50, 40, 700);

    assertOnePopup(t, 50, 40);
  }

  /** DESIGN.md §6, check 1: a visible glass pane hides the map. */
  @Test
  public void visibleGlassPaneAtDownIgnoresTheFinger() {
    oneWindow();
    root.getGlassPane().setVisible(true);

    h.source.down(1, 50, 40, false, 0);

    assertIgnoredUntilLiftThenNextWorks(() -> root.getGlassPane().setVisible(false));
  }

  /** DESIGN.md §6, check 1: an invisible glass pane draws nothing above the map. */
  @Test
  public void invisibleGlassPaneDoesNotBlock() {
    oneWindow();
    assertFalse(root.getGlassPane().isVisible());

    h.source.down(1, 50, 40, false, 0);
    h.advance(600);
    h.source.up(1, 50, 40, 700);

    assertOnePopup(t, 50, 40);
  }

  /** DESIGN.md §6, check 2: an open menu makes the finger ignored until it lifts. */
  @Test
  public void menuOpenAtDownIgnoresTheFinger() {
    oneWindow();
    h.menuOpen = true;

    h.source.down(1, 50, 40, false, 0);

    assertIgnoredUntilLiftThenNextWorks(() -> h.menuOpen = false);
  }

  /** DESIGN.md §6, check 3: a modal dialog on the window makes the finger ignored until it lifts. */
  @Test
  public void modalDialogAtDownIgnoresTheFinger() {
    oneWindow();
    h.blocked.add("A");

    h.source.down(1, 50, 40, false, 0);

    assertIgnoredUntilLiftThenNextWorks(() -> h.blocked.remove("A"));
  }

  /** DESIGN.md §6, "the finger is ignored": a second finger is then a gesture of one finger. */
  @Test
  public void ignoredFingerDoesNotJoinTheNextFinger() {
    oneWindow();
    h.menuOpen = true;
    h.source.down(1, 50, 40, false, 0);
    h.menuOpen = false;

    h.source.down(2, 130, 40, false, 100);
    h.advance(700);
    h.source.up(2, 130, 40, 800);
    h.source.up(1, 50, 40, 900);

    assertOnePopup(t, 130, 40);
  }

  /** DESIGN.md §6, check 3: a dialog that blocks only another window does not matter. */
  @Test
  public void dialogOnTheOtherWindowDoesNotStopThisOne() {
    twoOverlappingWindows();
    h.blocked.add("B");

    h.source.in("A").down(1, 50, 40, false, 0);
    h.advance(600);
    h.source.in("A").up(1, 50, 40, 700);

    assertOnePopup(a, 50, 40);
  }

  // Checks when the synthetic event is due

  /** Lifts a long press and stops when its release is posted but not due. */
  private void liftLongPressAndHold() {
    oneWindow();
    h.source.down(1, 50, 40, false, 0);
    h.advance(600);
    h.hold = true;
    h.source.up(1, 50, 40, 700);
    h.runNext();
    assertFalse(h.queue.isEmpty(), "the release is posted");
    assertNothing(t);
  }

  private void liftDoubleTapAndHold() {
    oneWindow();
    h.source.down(1, 50, 40, false, 0);
    h.source.up(1, 50, 40, 50);
    h.source.down(1, 50, 40, false, 200);
    h.hold = true;
    h.source.up(1, 50, 40, 250);
    h.runNext();
    assertFalse(h.queue.isEmpty(), "the release is posted");
    assertNothing(t);
  }

  private static void assertOneDoubleClick(IntegrationHarness.TestMap map) {
    assertEquals(1, map.synthetic.size(), "synthetic releases: " + map.synthetic);
    assertEquals(2, map.synthetic.get(0).getClickCount());
    assertEquals(MouseEvent.BUTTON1, map.synthetic.get(0).getButton());
  }

  /** Control for the long press cases: with no obstacle the posted release arrives (DESIGN.md §6, row Long press). */
  @Test
  public void postedPopupArrivesWithoutAnObstacle() {
    liftLongPressAndHold();

    h.flush();

    assertOnePopup(t, 50, 40);
  }

  /** Control for the double tap case (DESIGN.md §6, row Double-tap). */
  @Test
  public void postedDoubleClickArrivesWithoutAnObstacle() {
    liftDoubleTapAndHold();

    h.flush();

    assertOneDoubleClick(t);
  }

  /** DESIGN.md §6, checks run again when due: a modal dialog drops the popup release. */
  @Test
  public void dialogBeforeTheReleaseIsDueDropsThePopup() {
    liftLongPressAndHold();

    h.blocked.add("A");
    h.flush();

    assertNothing(t);
  }

  /** DESIGN.md §6, checks run again when due: an open menu drops the popup release. */
  @Test
  public void menuBeforeTheReleaseIsDueDropsThePopup() {
    liftLongPressAndHold();

    h.menuOpen = true;
    h.flush();

    assertNothing(t);
  }

  /** DESIGN.md §6, checks run again when due: a component above the map drops the popup release. */
  @Test
  public void componentAboveBeforeTheReleaseIsDueDropsThePopup() {
    liftLongPressAndHold();

    coverWith(0, 0, 600, 400);
    h.flush();

    assertNothing(t);
  }

  /** DESIGN.md §6, checks run again when due: a modal dialog drops the double click release. */
  @Test
  public void dialogBeforeTheReleaseIsDueDropsTheDoubleClick() {
    liftDoubleTapAndHold();

    h.blocked.add("A");
    h.flush();

    assertNothing(t);
  }

  // Pan and pinch at begin: approved 5a-0 plan, will be DECISIONS "Fallback and hit-test details", b

  private Zoomer zoomer;

  /** One window with a Zoomer, the viewport away from the edges, and two accepted fingers that did not move yet. */
  private void twoFingersDown() {
    t = h.newMap(0, 0);
    root = IntegrationHarness.rootPane(t);
    zoomer = new Zoomer();
    zoomer.addTo(t.map);
    h.holdEventThread();
    zoomer.setZoomFactor(1.0);
    t.viewport.setViewPosition(new Point(200, 150));
    h.windows.put(t.map.getView(), "A");
    h.support(t);
    h.source.down(1, 50, 50, false, 0);
    h.source.down(2, 130, 50, false, 10);
  }

  private void panUp() {
    h.source.move(1, 50, 20, 20);
    h.source.move(2, 130, 20, 30);
  }

  private void pinchOut() {
    // the span grows by 30, the centroid moves by 15, so only the pinch threshold is passed (DESIGN.md §4)
    h.source.move(2, 160, 50, 20);
  }

  /** Runs on a pan after its begin: the obstacle is gone, and the same pan still does nothing. */
  private void assertPanDoesNothing(Runnable removeObstacle) {
    panUp();
    assertEquals(new Point(200, 150), t.viewPosition());
    removeObstacle.run();
    h.source.move(1, 50, 5, 40);
    h.source.move(2, 130, 5, 50);
    h.source.up(2, 130, 5, 60);
    h.source.up(1, 50, 5, 70);
    assertEquals(new Point(200, 150), t.viewPosition());
  }

  private void assertPinchDoesNothing(Runnable removeObstacle) {
    pinchOut();
    assertEquals(1.0, zoomer.getZoomFactor());
    removeObstacle.run();
    h.source.move(2, 230, 50, 30);
    h.source.up(2, 230, 50, 40);
    h.source.up(1, 50, 50, 50);
    assertEquals(1.0, zoomer.getZoomFactor());
    assertEquals(new Point(200, 150), t.viewPosition());
  }

  /** Control: the scripted pan moves the viewport when nothing is in the way (DESIGN.md §6, row Two-finger pan). */
  @Test
  public void panWorksWithoutAnObstacle() {
    twoFingersDown();

    panUp();

    assertEquals(new Point(200, 180), t.viewPosition());
  }

  /** Control: the scripted pinch zooms when nothing is in the way (DESIGN.md §6, row Pinch). */
  @Test
  public void pinchWorksWithoutAnObstacle() {
    twoFingersDown();

    pinchOut();
    // at its begin a pinch has scale 1 (DESIGN.md §3, Pinch), so it takes one more move to zoom
    h.source.move(2, 230, 50, 30);

    assertTrue(zoomer.getZoomFactor() > 1.2, "zoom " + zoomer.getZoomFactor());
  }

  /** Plan b, check 2: no pan if a menu is open when it begins. */
  @Test
  public void menuOpenWhenAPanBeginsStopsIt() {
    twoFingersDown();
    h.menuOpen = true;

    assertPanDoesNothing(() -> h.menuOpen = false);
  }

  /** Plan b, check 3: no pan if a modal dialog blocks the window when it begins. */
  @Test
  public void dialogWhenAPanBeginsStopsIt() {
    twoFingersDown();
    h.blocked.add("A");

    assertPanDoesNothing(() -> h.blocked.remove("A"));
  }

  /** Plan b, check 1: no pan if a component lies above the map when it begins. */
  @Test
  public void componentAboveWhenAPanBeginsStopsIt() {
    twoFingersDown();
    final JPanel cover = coverWith(0, 0, 600, 400);

    assertPanDoesNothing(() -> root.getLayeredPane().remove(cover));
  }

  /** Plan b, check 2: no pinch if a menu is open when it begins. */
  @Test
  public void menuOpenWhenAPinchBeginsStopsIt() {
    twoFingersDown();
    h.menuOpen = true;

    assertPinchDoesNothing(() -> h.menuOpen = false);
  }

  /** Plan b, check 3: no pinch if a modal dialog blocks the window when it begins. */
  @Test
  public void dialogWhenAPinchBeginsStopsIt() {
    twoFingersDown();
    h.blocked.add("A");

    assertPinchDoesNothing(() -> h.blocked.remove("A"));
  }

  /** Plan b, check 1: no pinch if a component lies above the map when it begins. */
  @Test
  public void componentAboveWhenAPinchBeginsStopsIt() {
    twoFingersDown();
    final JPanel cover = coverWith(0, 0, 600, 400);

    assertPinchDoesNothing(() -> root.getLayeredPane().remove(cover));
  }

  // isBlockedByDialog: DESIGN.md §6, check 3

  private static Dialog dialog(boolean modal, boolean showing) {
    final Dialog d = mock(Dialog.class);
    when(d.isModal()).thenReturn(modal);
    when(d.isShowing()).thenReturn(showing);
    return d;
  }

  /** §6 check 3: a showing modal dialog blocks another window. */
  @Test
  public void showingModalDialogBlocks() {
    final Window window = mock(Window.class);
    final Dialog d = dialog(true, true);

    assertTrue(TouchSupport.isBlockedByDialog(window, window, d));
  }

  /** §6 check 3: only modal dialogs count. */
  @Test
  public void modelessDialogDoesNotBlock() {
    final Window window = mock(Window.class);

    assertFalse(TouchSupport.isBlockedByDialog(window, window, dialog(false, true)));
  }

  /** §6 check 3: only showing dialogs count. */
  @Test
  public void hiddenModalDialogDoesNotBlock() {
    final Window window = mock(Window.class);

    assertFalse(TouchSupport.isBlockedByDialog(window, window, dialog(true, false)));
  }

  /** §6 check 3: no windows, no dialog. */
  @Test
  public void noWindowsDoNotBlock() {
    assertFalse(TouchSupport.isBlockedByDialog(mock(Window.class)));
  }

  /** §6 check 3: "except the window itself". */
  @Test
  public void dialogDoesNotBlockItself() {
    final Dialog d = dialog(true, true);

    assertFalse(TouchSupport.isBlockedByDialog(d, d));
  }

  /** §6 check 3: "except ... its owners". */
  @Test
  public void ownerDialogDoesNotBlock() {
    final Dialog owner = dialog(true, true);
    final Window window = mock(Window.class);
    when(window.getOwner()).thenReturn(owner);

    assertFalse(TouchSupport.isBlockedByDialog(window, owner, window));
  }

  /** §6 check 3: "except ... its owners", also the owner of the owner. */
  @Test
  public void ownersOwnerDialogDoesNotBlock() {
    final Dialog top = dialog(true, true);
    final Window middle = mock(Window.class);
    when(middle.getOwner()).thenReturn(top);
    final Window window = mock(Window.class);
    when(window.getOwner()).thenReturn(middle);

    assertFalse(TouchSupport.isBlockedByDialog(window, top, middle, window));
  }

  /** §6 check 3: a dialog that the window owns is not one of its owners, so it blocks. */
  @Test
  public void ownedDialogBlocks() {
    final Window window = mock(Window.class);
    final Dialog d = dialog(true, true);
    when(d.getOwner()).thenReturn(window);

    assertTrue(TouchSupport.isBlockedByDialog(window, window, d));
  }
}
