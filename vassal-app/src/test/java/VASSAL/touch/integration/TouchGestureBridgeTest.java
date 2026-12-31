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

import VASSAL.build.module.PrivateMap;
import VASSAL.build.module.map.KeyBufferer;
import VASSAL.build.module.map.MapCenterer;
import VASSAL.build.module.map.PieceMover;
import VASSAL.counters.BasicPiece;
import VASSAL.counters.GamePiece;
import VASSAL.counters.KeyBuffer;
import VASSAL.touch.api.Gesture;

import java.awt.Point;
import java.awt.event.InputEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The §6 table of DESIGN.md (mode A) and the rules of DECISIONS.md "Bridge rules that DESIGN.md §6 leaves open",
 * checked by what reaches a local listener of a headless map and where its viewport is. Pinch is in TouchPinchTest.
 */
public class TouchGestureBridgeTest {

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
    h.support(t);
    return t;
  }

  private static void assertPopup(MouseEvent e, int x, int y) {
    assertEquals(MouseEvent.MOUSE_RELEASED, e.getID());
    assertTrue(e.isPopupTrigger());
    assertEquals(MouseEvent.BUTTON3, e.getButton());
    assertEquals(1, e.getClickCount());
    assertEquals(new Point(x, y), e.getPoint());
  }

  private static void assertDoubleClick(MouseEvent e, int x, int y) {
    assertEquals(MouseEvent.MOUSE_RELEASED, e.getID());
    assertFalse(e.isPopupTrigger());
    assertEquals(MouseEvent.BUTTON1, e.getButton());
    assertEquals(2, e.getClickCount());
    assertEquals(new Point(x, y), e.getPoint());
  }

  private static void assertNothingSynthetic(IntegrationHarness.TestMap t) {
    assertTrue(t.synthetic.isEmpty(), "synthetic releases: " + t.synthetic);
    assertTrue(t.otherSynthetic.isEmpty(), "other synthetic events: " + t.otherSynthetic);
  }

  private void doubleTap(IntegrationHarness.TestMap t, int x, int y, int secondRealClickCount, long at) {
    h.tap(t, x, y, at);
    h.press(t, x + 30, y);
    h.source.down(1, x + 30, y, true, at + 200);
    h.release(t, x + 30, y, secondRealClickCount);
    h.source.up(1, x + 30, y, at + 250);
  }

  /** DESIGN.md §6, row Tap: nothing, with either pointerEmulated value (DECISIONS "Bridge rules", 5). */
  @Test
  public void tapDoesNothing() {
    final IntegrationHarness.TestMap t = oneMap();

    h.tap(t, 50, 40, 0);
    h.source.down(1, 150, 60, false, 1000);
    h.source.up(1, 150, 60, 1050);
    h.advance(2000);

    assertEquals(1, t.realReleases);
    assertNothingSynthetic(t);
    assertEquals(new Point(0, 0), t.viewPosition());
  }

  /** DESIGN.md §6, row One-finger drag: nothing; rule 5: nor with pointerEmulated false (mode B is not built). */
  @Test
  public void oneFingerDragDoesNothing() {
    final IntegrationHarness.TestMap t = oneMap();

    h.press(t, 50, 40);
    h.source.down(1, 50, 40, true, 0);
    h.source.move(1, 120, 40, 100);
    h.release(t, 120, 40, 1);
    h.source.up(1, 120, 40, 200);
    h.source.down(1, 120, 40, false, 1000);
    h.source.move(1, 50, 70, 1100);
    h.source.up(1, 50, 70, 1200);
    h.advance(2000);

    assertNothingSynthetic(t);
    assertEquals(new Point(0, 0), t.viewPosition());
  }

  /** DESIGN.md §6, row Double-tap: one button-1 release with clickCount 2 at the second DOWN point (§3, §4). */
  @Test
  public void doubleTapSendsADoubleClickRelease() {
    final IntegrationHarness.TestMap t = oneMap();

    doubleTap(t, 50, 40, 1, 0);

    assertEquals(1, t.synthetic.size());
    assertDoubleClick(t.synthetic.get(0), 80, 40);
    assertTrue(t.otherSynthetic.isEmpty());
  }

  /** DESIGN.md §6, row Double-tap: skipped if the last real release already had clickCount 2. */
  @Test
  public void doubleTapAfterARealDoubleClickIsSkipped() {
    final IntegrationHarness.TestMap t = oneMap();

    doubleTap(t, 50, 40, 2, 0);

    assertEquals(2, t.realReleases);
    assertNothingSynthetic(t);
  }

  /** DESIGN.md §6, row Long press: one popup-trigger release, button 3, sent on the lift only. */
  @Test
  public void longPressSendsAPopupReleaseOnLift() {
    final IntegrationHarness.TestMap t = oneMap();

    h.holdFinger(t, 50, 40, 0);
    h.advance(1500);
    assertNothingSynthetic(t);
    h.release(t, 50, 40, 1);
    h.source.up(1, 50, 40, 1600);

    assertEquals(1, t.synthetic.size());
    assertPopup(t.synthetic.get(0), 50, 40);
    assertTrue(t.otherSynthetic.isEmpty());
  }

  /** DECISIONS "Bridge rules", 16: on empty space a long press centres the map, as a right-click does. */
  @Test
  public void longPressOnEmptySpaceCentresTheMap() {
    final IntegrationHarness.TestMap t = h.newMap(0, 0);
    new MapCenterer().addTo(t.map);
    h.holdEventThread();
    h.support(t);
    t.viewport.setViewPosition(new Point(200, 150));

    h.tap(t, 150, 80, 0);
    assertEquals(new Point(200, 150), t.viewPosition());
    h.longPress(t, 150, 80, 2000);

    // map point (350, 230) in the middle of the 200 by 100 view
    assertEquals(new Point(250, 180), t.viewPosition());
  }

  /** DECISIONS "Bridge rules", 5: the same with a finger the OS did not emulate. */
  @Test
  public void longPressOfANotEmulatedFingerAlsoSendsThePopup() {
    final IntegrationHarness.TestMap t = oneMap();

    h.source.down(1, 50, 40, false, 0);
    h.advance(600);
    h.source.up(1, 50, 40, 700);

    assertEquals(1, t.synthetic.size());
    assertPopup(t.synthetic.get(0), 50, 40);
  }

  /** DESIGN.md §3 row Screen to map: the point goes through the scroll position and the zoom. */
  @Test
  public void popupPointIsInMapCoordinates() {
    final IntegrationHarness.TestMap t = h.newMap(0, 0);
    final VASSAL.build.module.map.Zoomer zoomer = new VASSAL.build.module.map.Zoomer();
    zoomer.addTo(t.map);
    h.holdEventThread();
    zoomer.setZoomFactor(2.0);
    t.viewport.setViewPosition(new Point(100, 60));
    h.support(t);

    h.longPress(t, 50, 40, 0);

    assertEquals(1, t.synthetic.size());
    assertPopup(t.synthetic.get(0), 75, 50);
  }

  /**
   * DECISIONS "Bridge rules", 3 and 4: within VASSAL's drag threshold on each axis the popup is sent, at the DOWN
   * point. The drift (8, 8) is more than the threshold in a straight line but not on either axis.
   */
  @Test
  public void longPressWithSmallDriftUsesTheDownPoint() {
    final IntegrationHarness.TestMap t = oneMap();

    h.holdFinger(t, 50, 40, 0);
    h.source.move(1, 58, 48, 650);
    h.release(t, 58, 48, 1);
    h.source.up(1, 58, 48, 700);

    assertEquals(1, t.synthetic.size());
    assertPopup(t.synthetic.get(0), 50, 40);
  }

  /** DECISIONS "Bridge rules", 3: past the drag threshold on x (inside the slop), nothing is sent. */
  @Test
  public void longPressPastTheDragThresholdOnXSendsNothing() {
    final IntegrationHarness.TestMap t = oneMap();

    h.holdFinger(t, 50, 40, 0);
    h.source.move(1, 65, 40, 650);
    h.release(t, 65, 40, 1);
    h.source.up(1, 65, 40, 700);

    assertNothingSynthetic(t);
  }

  /** DECISIONS "Bridge rules", 3: the same on y, also for movement before the long press fell due. */
  @Test
  public void longPressPastTheDragThresholdOnYSendsNothing() {
    final IntegrationHarness.TestMap t = oneMap();

    h.press(t, 50, 40);
    h.source.down(1, 50, 40, true, 0);
    h.source.move(1, 50, 25, 100);
    h.advance(600);
    h.release(t, 50, 25, 1);
    h.source.up(1, 50, 25, 700);

    assertNothingSynthetic(t);
  }

  /** DECISIONS "Bridge rules", 3: "ever", so a finger that came back still sends nothing; the next one does. */
  @Test
  public void longPressAfterOutAndBackSendsNothingAndTheNextOneWorks() {
    final IntegrationHarness.TestMap t = oneMap();

    h.holdFinger(t, 50, 40, 0);
    h.source.move(1, 65, 40, 620);
    h.source.move(1, 50, 40, 640);
    h.release(t, 50, 40, 1);
    h.source.up(1, 50, 40, 700);
    assertNothingSynthetic(t);

    h.longPress(t, 50, 40, 2000);

    assertEquals(1, t.synthetic.size());
    assertPopup(t.synthetic.get(0), 50, 40);
  }

  /** DECISIONS "Bridge rules", 2: dropped if a real button is down when the posted release is due (new press). */
  @Test
  public void popupIsDroppedIfARealPressArrivesBeforeItRuns() {
    final IntegrationHarness.TestMap t = oneMap();

    h.holdFinger(t, 50, 40, 0);
    h.release(t, 50, 40, 1);
    h.hold = true;
    h.source.up(1, 50, 40, 700);
    h.runNext();
    h.press(t, 120, 60);
    h.flush();

    assertNothingSynthetic(t);
  }

  /** DECISIONS "Bridge rules", 2: dropped if the real release has not arrived (Tier 2 order). */
  @Test
  public void popupIsDroppedWhileTheRealButtonIsStillDown() {
    final IntegrationHarness.TestMap t = oneMap();

    h.holdFinger(t, 50, 40, 0);
    h.source.up(1, 50, 40, 700);

    assertNothingSynthetic(t);
  }

  /** DECISIONS "Bridge rules", 2: the same guard for the double-click release. */
  @Test
  public void doubleClickIsDroppedWhileTheRealButtonIsStillDown() {
    final IntegrationHarness.TestMap t = oneMap();

    h.tap(t, 50, 40, 0);
    h.press(t, 50, 40);
    h.source.down(1, 50, 40, true, 200);
    h.source.up(1, 50, 40, 250);

    assertNothingSynthetic(t);
  }

  /** DECISIONS "Bridge rules", 2 and Javadoc of RealMouse: a release that leaves a button down does not count. */
  @Test
  public void popupIsDroppedWhileASecondRealButtonIsStillDown() {
    final IntegrationHarness.TestMap t = oneMap();

    h.holdFinger(t, 50, 40, 0);
    h.press(t, 50, 40, MouseEvent.BUTTON3, InputEvent.BUTTON1_DOWN_MASK | InputEvent.BUTTON3_DOWN_MASK);
    h.release(t, 50, 40, MouseEvent.BUTTON1, InputEvent.BUTTON3_DOWN_MASK);
    h.source.up(1, 50, 40, 700);

    assertNothingSynthetic(t);
  }

  /** DESIGN.md §6, row any CANCEL: a touch CANCEL drops a release that is posted but has not run. */
  @Test
  public void touchCancelDropsAPostedRelease() {
    final IntegrationHarness.TestMap t = oneMap();

    h.holdFinger(t, 50, 40, 0);
    h.release(t, 50, 40, 1);
    h.hold = true;
    // All three arrive before the event thread runs, so the CANCEL is handled ahead of the posted release.
    h.source.up(1, 50, 40, 700);
    h.source.down(2, 150, 60, false, 701);
    h.source.cancel(702);
    h.flush();

    assertNothingSynthetic(t);
  }

  /** DECISIONS "Bridge rules", 12: a gesture CANCEL also drops what is pending. */
  @Test
  public void gestureCancelDropsAPostedRelease() {
    final IntegrationHarness.TestMap t = h.newMap(0, 0);
    h.holdEventThread();
    final RealMouse mouse = new RealMouse();
    final TouchGestureBridge bridge = new TouchGestureBridge(
      p -> new TouchGestureBridge.Target(t.map, mouse), h.queue::add, () -> IntegrationHarness.THRESHOLD);

    bridge.onGesture(new Gesture.DoubleTap(50, 40, 0, true));
    bridge.onGesture(new Gesture.LongPress(Gesture.Phase.CANCEL, 50, 40, 1, true));
    h.flush();

    assertNothingSynthetic(t);
  }

  /** Javadoc of TouchGestureBridge (not in the spec): a synthetic release is posted, not sent at once. */
  @Test
  public void releaseIsPostedNotSentAtOnce() {
    final IntegrationHarness.TestMap t = h.newMap(0, 0);
    h.holdEventThread();
    final RealMouse mouse = new RealMouse();
    final TouchGestureBridge bridge = new TouchGestureBridge(
      p -> new TouchGestureBridge.Target(t.map, mouse), h.queue::add, () -> IntegrationHarness.THRESHOLD);

    bridge.onGesture(new Gesture.DoubleTap(50, 40, 0, true));
    assertNothingSynthetic(t);
    h.flush();

    assertEquals(1, t.synthetic.size());
    assertDoubleClick(t.synthetic.get(0), 50, 40);
  }

  /** Records drops instead of moving pieces, as PieceMoverMouseTest does. */
  private static final class RecordingMover extends PieceMover {
    final List<Point> drops = new ArrayList<>();

    RecordingMover(VASSAL.build.module.Map m) {
      map = m;
      dragTargetSelector = createDragTargetSelector();
      selectionProcessor = createSelectionProcessor();
    }

    @Override
    protected void performDrop(Point p) {
      drops.add(new Point(p));
    }
  }

  /** DECISIONS "Bridge rules", 1: no synthetic event reaches PieceMover.performDrop. */
  @Test
  public void syntheticReleasesNeverDropAPiece() {
    final IntegrationHarness.TestMap t = oneMap();
    h.holdFinger(t, 50, 40, 0);
    h.release(t, 50, 40, 1);
    final RecordingMover mover = new RecordingMover(t.map);
    t.map.addLocalMouseListener(mover);
    h.source.up(1, 50, 40, 700);
    h.press(t, 120, 60);
    h.source.down(1, 120, 60, true, 2000);
    h.release(t, 120, 60, 1);
    h.source.up(1, 120, 60, 2050);
    h.source.down(1, 120, 60, false, 2200);
    h.source.up(1, 120, 60, 2250);

    assertEquals(2, t.synthetic.size());
    assertTrue(mover.drops.isEmpty(), "drops: " + mover.drops);
  }

  /** DESIGN.md §9, N4 and N6: the popup and double-click releases leave the selection as it was. */
  @Test
  public void syntheticReleasesKeepTheSelection() {
    final IntegrationHarness.TestMap t = oneMap();
    final GamePiece a = new BasicPiece();
    final GamePiece b = new BasicPiece();
    final KeyBufferer bufferer = new KeyBufferer() {
      {
        map = t.map;
      }
    };
    h.holdFinger(t, 50, 40, 0);
    h.release(t, 50, 40, 1);
    KeyBuffer.getBuffer().add(a);
    KeyBuffer.getBuffer().add(b);
    t.map.addLocalMouseListener(bufferer);

    h.source.up(1, 50, 40, 700);
    h.source.down(1, 120, 60, false, 2000);
    h.source.up(1, 120, 60, 2050);
    h.source.down(1, 120, 60, false, 2200);
    h.source.up(1, 120, 60, 2250);

    assertEquals(2, t.synthetic.size());
    assertEquals(List.of(a, b), KeyBuffer.getBuffer().asList());
  }

  /** DECISIONS "What the recognizer guarantees when a handler throws": the bridge does not throw. */
  @Test
  public void exceptionFromAMapListenerIsNotThrown() {
    final IntegrationHarness.TestMap t = h.newMap(0, 0);
    h.holdEventThread();
    final int[] calls = {0};
    t.map.addLocalMouseListener(new MouseAdapter() {
      @Override
      public void mouseReleased(MouseEvent e) {
        ++calls[0];
        throw new IllegalStateException("map listener fails on purpose");
      }
    });
    final RealMouse mouse = new RealMouse();
    final TouchGestureBridge bridge = new TouchGestureBridge(
      p -> new TouchGestureBridge.Target(t.map, mouse), h.queue::add, () -> IntegrationHarness.THRESHOLD);

    assertDoesNotThrow(() -> {
      bridge.onGesture(new Gesture.DoubleTap(50, 40, 0, true));
      h.flush();
    });

    assertEquals(1, calls[0]);
  }

  // Finding the map

  /** DECISIONS "Bridge rules", 6 and 7: a finger on a component over the map, or past the viewport, is ignored. */
  @Test
  public void fingerNotOnTheMapViewIsIgnored() {
    final IntegrationHarness.TestMap t = h.newMap(0, 0);
    final JPanel inset = new JPanel();
    t.map.getLayeredPane().add(inset, JLayeredPane.PALETTE_LAYER);
    inset.setBounds(40, 30, 30, 30);
    h.holdEventThread();
    h.support(t);

    h.source.down(1, 50, 40, false, 0);
    h.advance(600);
    h.source.up(1, 50, 40, 700);
    h.source.down(1, 250, 50, false, 1000);
    h.advance(1600);
    h.source.up(1, 250, 50, 1700);
    assertNothingSynthetic(t);

    h.source.down(1, 120, 60, false, 2000);
    h.advance(2600);
    h.source.up(1, 120, 60, 2700);

    assertEquals(1, t.synthetic.size());
  }

  /** DECISIONS "Bridge rules", 7: where map windows overlap, the map with the latest real press wins. */
  @Test
  public void overlappingMapsUseTheLatestRealPress() {
    final IntegrationHarness.TestMap a = h.newMap(0, 0);
    final IntegrationHarness.TestMap b = h.newMap(0, 0);
    h.holdEventThread();
    h.windows.put(a.map.getView(), "A");
    h.windows.put(b.map.getView(), "B");
    h.support(a, b);

    h.longPress(b, 50, 40, 0);
    assertNothingSynthetic(a);
    assertEquals(1, b.synthetic.size());

    h.longPress(a, 50, 40, 2000);
    assertEquals(1, a.synthetic.size());
    assertEquals(1, b.synthetic.size());

    h.longPress(b, 50, 40, 4000);
    assertEquals(1, a.synthetic.size());
    assertEquals(2, b.synthetic.size());
  }

  /** DECISIONS "Bridge rules", 7: a later press on a third map does not change which of two overlapping maps wins. */
  @Test
  public void pressOnAThirdMapDoesNotHideTheLatestOfTheOverlappingMaps() {
    final IntegrationHarness.TestMap a = h.newMap(0, 0);
    final IntegrationHarness.TestMap b = h.newMap(0, 0);
    final IntegrationHarness.TestMap c = h.newMap(300, 0);
    h.holdEventThread();
    h.windows.put(a.map.getView(), "A");
    h.windows.put(b.map.getView(), "B");
    h.windows.put(c.map.getView(), "C");
    h.support(a, b, c);
    for (final IntegrationHarness.TestMap t : List.of(b, c)) {
      final int x = t.map.getLayeredPane().getX() + 50;
      h.press(t, x, 40);
      h.release(t, x, 40, 1);
    }

    h.source.down(1, 50, 40, false, 0);
    h.advance(600);
    h.source.up(1, 50, 40, 700);

    assertNothingSynthetic(a);
    assertEquals(1, b.synthetic.size());
  }

  /** DECISIONS "Bridge rules", 15: overlapping maps with no real press yet: the window attached first. */
  @Test
  public void overlappingMapsWithoutAPressUseTheFirstWindow() {
    final IntegrationHarness.TestMap a = h.newMap(0, 0);
    final IntegrationHarness.TestMap b = h.newMap(0, 0);
    h.holdEventThread();
    h.windows.put(a.map.getView(), "A");
    h.windows.put(b.map.getView(), "B");
    h.support(a, b);

    h.source.down(1, 50, 40, false, 0);
    h.advance(600);
    h.source.up(1, 50, 40, 700);

    assertEquals(1, a.synthetic.size());
    assertNothingSynthetic(b);
  }

  // Pan

  /** Two fingers 80 px apart, then both up by 30: Pan(BEGIN) with that movement (DECISIONS "recognizer details", 2). */
  private void startPan(long at) {
    h.source.down(1, 50, 50, false, at);
    h.source.down(2, 130, 50, false, at + 10);
    h.source.move(1, 50, 20, at + 20);
    h.source.move(2, 130, 20, at + 30);
  }

  /** DESIGN.md §6, row Two-finger pan: the viewport moves by -dx, -dy in component pixels. */
  @Test
  public void panMovesTheViewportAgainstTheFingers() {
    final IntegrationHarness.TestMap t = oneMap();
    t.viewport.setViewPosition(new Point(200, 150));

    startPan(0);
    h.source.move(1, 10, 20, 40);
    h.source.move(2, 90, 20, 50);

    assertEquals(new Point(240, 180), t.viewPosition());
    assertNothingSynthetic(t);
  }

  /** DECISIONS "Bridge rules", 14: Pan(END) applies its last movement. */
  @Test
  public void panEndAppliesTheLastMovement() {
    final IntegrationHarness.TestMap t = oneMap();
    t.viewport.setViewPosition(new Point(200, 150));

    startPan(0);
    h.source.up(1, 10, 20, 40);

    // the centroid moved by half of the 40 px
    assertEquals(new Point(220, 180), t.viewPosition());
  }

  /** DESIGN.md §6, row Two-finger pan: component pixels, whatever the zoom. */
  @Test
  public void panIsInComponentPixelsWhenZoomed() {
    final IntegrationHarness.TestMap t = h.newMap(0, 0);
    final VASSAL.build.module.map.Zoomer zoomer = new VASSAL.build.module.map.Zoomer();
    zoomer.addTo(t.map);
    h.holdEventThread();
    zoomer.setZoomFactor(2.0);
    t.viewport.setViewPosition(new Point(200, 150));
    h.support(t);

    startPan(0);

    assertEquals(new Point(200, 180), t.viewPosition());
  }

  /** DECISIONS "Bridge rules", 10: whole pixels, the fraction carried over (ten steps of half a pixel). */
  @Test
  public void panCarriesTheFractionOver() {
    final IntegrationHarness.TestMap t = oneMap();
    t.viewport.setViewPosition(new Point(200, 150));
    startPan(0);
    final Point start = t.viewPosition();

    for (int i = 1; i <= 5; ++i) {
      h.source.move(1, 50 - i, 20, 30 + 10 * i);
      h.source.move(2, 130 - i, 20, 35 + 10 * i);
    }

    assertEquals(new Point(start.x + 5, start.y), t.viewPosition());
  }

  /** DECISIONS "Bridge rules", 10: a pan stays within the map at the origin. */
  @Test
  public void panStopsAtTheMapOrigin() {
    final IntegrationHarness.TestMap t = oneMap();
    t.viewport.setViewPosition(new Point(10, 10));

    h.source.down(1, 50, 50, false, 0);
    h.source.down(2, 130, 50, false, 10);
    h.source.move(1, 90, 90, 20);
    h.source.move(2, 170, 90, 30);

    assertEquals(new Point(0, 0), t.viewPosition());
  }

  /** DECISIONS "Bridge rules", 10: a pan stays within the map at the far edge (view position at most 800, 700). */
  @Test
  public void panStopsAtTheFarMapEdge() {
    final IntegrationHarness.TestMap t = oneMap();
    t.viewport.setViewPosition(new Point(790, 690));

    // up first, then left: one finger moving diagonally would change the span more than the centroid, a pinch
    startPan(0);
    h.source.move(1, 10, 20, 40);
    h.source.move(2, 90, 20, 50);

    assertEquals(new Point(800, 700), t.viewPosition());
  }

  /** DECISIONS "Bridge rules", 10: a pan first clears the auto-centre suppression. */
  @Test
  public void panClearsTheAutoCentreSuppression() {
    final IntegrationHarness.TestMap t = oneMap();
    t.viewport.setViewPosition(new Point(200, 150));
    h.gm.setSuppressAutoCenterUpdate(true);

    startPan(0);

    assertFalse(h.gm.isSuppressAutoCenterUpdate());
  }

  /** DECISIONS "Bridge rules", 6: a pan keeps the map it began on while the fingers move over another one. */
  @Test
  public void panKeepsTheMapItBeganOn() {
    final IntegrationHarness.TestMap a = h.newMap(0, 0);
    final IntegrationHarness.TestMap b = h.newMap(300, 0);
    h.holdEventThread();
    h.support(a, b);
    a.viewport.setViewPosition(new Point(500, 150));
    b.viewport.setViewPosition(new Point(500, 150));

    h.source.down(1, 50, 50, false, 0);
    h.source.down(2, 130, 50, false, 10);
    h.source.move(1, 50, 20, 20);
    h.source.move(2, 130, 20, 30);
    h.source.move(1, 350, 20, 40);
    h.source.move(2, 430, 20, 50);

    assertEquals(new Point(200, 180), a.viewPosition());
    assertEquals(new Point(500, 150), b.viewPosition());
  }

  // PrivateMap

  private static void enable(PrivateMap map, String method) throws ReflectiveOperationException {
    final Method m = PrivateMap.View.class.getDeclaredMethod(method);
    m.setAccessible(true);
    m.invoke(map.getView());
  }

  private void longPressAndPan(IntegrationHarness.TestMap t) {
    t.viewport.setViewPosition(new Point(200, 150));
    h.longPress(t, 50, 40, 0);
    startPan(2000);
  }

  /** DESIGN.md §9, N9 and DECISIONS "Bridge rules", 9: a private map that is not set up gets no action. */
  @Test
  public void privateMapNotSetUpGetsNoAction() {
    final IntegrationHarness.TestMap t = h.setUp(new PrivateMap(), 0, 0);
    h.holdEventThread();
    h.support(t);

    longPressAndPan(t);

    assertNothingSynthetic(t);
    assertEquals(new Point(200, 150), t.viewPosition());
  }

  /** DECISIONS "Bridge rules", 9: a private map that may be seen but not accessed gets no touch pan either. */
  @Test
  public void privateMapWithMotionListenersOnlyGetsNoAction() throws ReflectiveOperationException {
    final PrivateMap map = new PrivateMap();
    final IntegrationHarness.TestMap t = h.setUp(map, 0, 0);
    h.holdEventThread();
    h.support(t);
    enable(map, "enableMotionListeners");

    longPressAndPan(t);

    assertNothingSynthetic(t);
    assertEquals(new Point(200, 150), t.viewPosition());
  }

  /** DECISIONS "Bridge rules", 9: a private map whose view listeners are enabled gets the actions. */
  @Test
  public void privateMapWithListenersEnabledGetsActions() throws ReflectiveOperationException {
    final PrivateMap map = new PrivateMap();
    final IntegrationHarness.TestMap t = h.setUp(map, 0, 0);
    h.holdEventThread();
    h.support(t);
    enable(map, "enableListeners");

    longPressAndPan(t);

    assertEquals(1, t.synthetic.size());
    assertPopup(t.synthetic.get(0), 250, 190);
    assertEquals(new Point(200, 180), t.viewPosition());
  }

  // RealMouse

  private static MouseEvent mouse(int id, int modifiers, int clickCount, int button) {
    return new MouseEvent(new JPanel(), id, 0, modifiers, 1, 1, 1, 1, clickCount, false, button);
  }

  /** Javadoc of RealMouse (not in the spec): button state and click count of the last release. */
  @Test
  public void realMouseFollowsPressAndRelease() {
    final RealMouse m = new RealMouse();
    assertFalse(m.isButtonDown());
    assertEquals(0, m.lastReleaseClickCount());

    m.mousePressed(mouse(MouseEvent.MOUSE_PRESSED, InputEvent.BUTTON1_DOWN_MASK, 2, MouseEvent.BUTTON1));
    assertTrue(m.isButtonDown());
    assertEquals(0, m.lastReleaseClickCount());

    m.mouseReleased(mouse(MouseEvent.MOUSE_RELEASED, 0, 2, MouseEvent.BUTTON1));
    assertFalse(m.isButtonDown());
    assertEquals(2, m.lastReleaseClickCount());
  }
}
