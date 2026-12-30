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
package VASSAL.build.module.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import VASSAL.build.GameModule;
import VASSAL.build.module.GlobalOptions;
import VASSAL.build.module.Map;
import VASSAL.counters.BasicPiece;
import VASSAL.counters.DragBuffer;
import VASSAL.counters.GamePiece;
import VASSAL.counters.KeyBuffer;
import VASSAL.counters.PieceFinder;
import VASSAL.preferences.Prefs;
import VASSAL.tools.swing.SwingUtils;

import java.awt.Point;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;

import org.apache.commons.lang3.SystemUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

/**
 * Characterises {@link PieceMover}'s legacy mouse path: {@code canHandleEvent},
 * {@code selectMovablePieces}, {@code isClick}, the drag threshold in
 * {@code mouseDragged} and the drop on {@code mouseReleased} (TEST_BASELINE
 * gap 4, area D).
 *
 * <p>The DnD handlers are not reached: the PieceMover is not added to a map
 * (no {@code addTo}, no {@code DragSource}); its map is a Mockito mock with no
 * board, so grid snapping is off. {@code performDrop} is overridden to record
 * the drop point. Touch relies on a clickCount=2 release not dropping
 * (DESIGN.md §6, double-tap row).</p>
 */
public class PieceMoverMouseTest {

  /** The selection-toggle modifier of SwingUtils' input classifier on this OS. */
  private static final int TOGGLE = SystemUtils.IS_OS_MAC ? InputEvent.META_DOWN_MASK : InputEvent.CTRL_DOWN_MASK;
  private static final int THRESHOLD = 10;

  private boolean savedMacLegacy;
  private MockedStatic<GameModule> staticGm;
  private MockedStatic<GlobalOptions> staticGo;
  private Map map;
  private JComponent view;
  private RecordingMover pm;
  private GamePiece found;
  private double zoom = 1.0;

  /** Records drops instead of moving pieces. */
  private static class RecordingMover extends PieceMover {
    final List<Point> drops = new ArrayList<>();

    @Override
    protected void performDrop(Point p) {
      drops.add(new Point(p));
    }
  }

  @BeforeEach
  public void setUp() {
    // On a Mac the legacy default makes Meta+click the context button, which would hide the toggle.
    savedMacLegacy = SwingUtils.isMacLegacy();
    SwingUtils.setMacLegacy(false);

    final GlobalOptions go = mock(GlobalOptions.class);
    when(go.getDragThreshold()).thenReturn(THRESHOLD);
    staticGo = Mockito.mockStatic(GlobalOptions.class);
    staticGo.when(GlobalOptions::getInstance).thenReturn(go);

    final GameModule gm = mock(GameModule.class);
    final Prefs prefs = mock(Prefs.class);
    when(prefs.getValue(anyString())).thenReturn(1);
    when(prefs.getValue(Map.MOVING_STACKS_PICKUP_UNITS)).thenReturn(Boolean.FALSE);
    when(gm.getPrefs()).thenReturn(prefs);
    staticGm = Mockito.mockStatic(GameModule.class);
    staticGm.when(GameModule::getGameModule).thenReturn(gm);

    map = mock(Map.class);
    view = mock(JComponent.class);
    when(map.getView()).thenReturn(view);
    when(map.findPiece(any(Point.class), any(PieceFinder.class))).thenAnswer(i -> found);
    when(map.mapToComponent(anyInt())).thenAnswer(i -> (int) (i.<Integer>getArgument(0) * zoom));
    when(map.componentToMap(any(Point.class))).thenAnswer(i -> {
      final Point p = i.getArgument(0);
      return new Point((int) (p.x / zoom), (int) (p.y / zoom));
    });

    pm = new RecordingMover();
    pm.map = map;
    pm.dragTargetSelector = pm.createDragTargetSelector();
    pm.selectionProcessor = pm.createSelectionProcessor();

    KeyBuffer.getBuffer().clear();
    DragBuffer.getBuffer().clear();
  }

  @AfterEach
  public void tearDown() {
    KeyBuffer.getBuffer().clear();
    DragBuffer.getBuffer().clear();
    Map.activeMap = null;
    staticGm.close();
    staticGo.close();
    SwingUtils.setMacLegacy(savedMacLegacy);
  }

  private GamePiece piece() {
    final BasicPiece p = new BasicPiece();
    p.setPosition(new Point(100, 100));
    return p;
  }

  private MouseEvent mouse(int id, int x, int y, int modifiersEx, int clickCount, int button) {
    return new MouseEvent(view, id, 1L, modifiersEx, x, y, x, y, clickCount, false, button);
  }

  private MouseEvent press(int x, int y) {
    return mouse(MouseEvent.MOUSE_PRESSED, x, y, InputEvent.BUTTON1_DOWN_MASK, 1, MouseEvent.BUTTON1);
  }

  private MouseEvent drag(int x, int y) {
    return mouse(MouseEvent.MOUSE_DRAGGED, x, y, InputEvent.BUTTON1_DOWN_MASK, 0, MouseEvent.NOBUTTON);
  }

  private MouseEvent release(int x, int y) {
    return mouse(MouseEvent.MOUSE_RELEASED, x, y, 0, 1, MouseEvent.BUTTON1);
  }

  @Test
  public void canHandlePlainMainButtonPress() {
    assertTrue(pm.canHandleEvent(press(100, 100)));
  }

  @Test
  public void canHandleNoButtonEvent() {
    assertTrue(pm.canHandleEvent(mouse(MouseEvent.MOUSE_PRESSED, 100, 100, 0, 1, MouseEvent.NOBUTTON)));
  }

  @Test
  public void cannotHandleConsumedEvent() {
    final MouseEvent e = press(100, 100);
    e.consume();

    assertFalse(pm.canHandleEvent(e));
  }

  @Test
  public void cannotHandleShift() {
    assertFalse(pm.canHandleEvent(mouse(MouseEvent.MOUSE_PRESSED, 100, 100,
      InputEvent.BUTTON1_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK, 1, MouseEvent.BUTTON1)));
  }

  @Test
  public void cannotHandleSelectionToggle() {
    assertFalse(pm.canHandleEvent(mouse(MouseEvent.MOUSE_PRESSED, 100, 100,
      InputEvent.BUTTON1_DOWN_MASK | TOGGLE, 1, MouseEvent.BUTTON1)));
  }

  @Test
  public void cannotHandleClickCountZero() {
    assertFalse(pm.canHandleEvent(mouse(MouseEvent.MOUSE_PRESSED, 100, 100, InputEvent.BUTTON1_DOWN_MASK, 0,
      MouseEvent.BUTTON1)));
  }

  @Test
  public void cannotHandleClickCountTwo() {
    assertFalse(pm.canHandleEvent(mouse(MouseEvent.MOUSE_PRESSED, 100, 100, InputEvent.BUTTON1_DOWN_MASK, 2,
      MouseEvent.BUTTON1)));
  }

  @Test
  public void cannotHandleContextButton() {
    assertFalse(pm.canHandleEvent(mouse(MouseEvent.MOUSE_PRESSED, 100, 100, InputEvent.BUTTON3_DOWN_MASK, 1,
      MouseEvent.BUTTON3)));
  }

  @Test
  public void pressOnPieceFillsDragBufferAndSetsAnchor() {
    found = piece();

    pm.mousePressed(press(100, 100));

    assertEquals(List.of(found), DragBuffer.getBuffer().asList());
    assertEquals(new Point(100, 100), pm.dragBegin);
    assertFalse(pm.getBreachedThreshold());
  }

  @Test
  public void pressOnEmptySpaceClearsDragBufferButSetsAnchor() {
    DragBuffer.getBuffer().add(piece());
    found = null;

    pm.mousePressed(press(100, 100));

    assertTrue(DragBuffer.getBuffer().isEmpty());
    assertEquals(new Point(100, 100), pm.dragBegin);
  }

  @Test
  public void pressThatCannotBeHandledLeavesStateAlone() {
    final GamePiece old = piece();
    DragBuffer.getBuffer().add(old);
    found = piece();

    pm.mousePressed(mouse(MouseEvent.MOUSE_PRESSED, 100, 100, InputEvent.BUTTON1_DOWN_MASK, 2, MouseEvent.BUTTON1));

    assertEquals(List.of(old), DragBuffer.getBuffer().asList());
    assertNull(pm.dragBegin);
  }

  @Test
  public void isClickFalseWithoutPress() {
    assertFalse(pm.isClick(new Point(100, 100)));
  }

  @Test
  public void isClickTrueUpToThresholdInclusive() {
    pm.mousePressed(press(100, 100));

    assertTrue(pm.isClick(new Point(100, 100)));
    assertTrue(pm.isClick(new Point(100 + THRESHOLD, 100 - THRESHOLD)));
    assertFalse(pm.isClick(new Point(100 + THRESHOLD + 1, 100)));
    assertFalse(pm.isClick(new Point(100, 100 - THRESHOLD - 1)));
  }

  @Test
  public void isClickMeasuresThresholdInComponentPixels() {
    zoom = 2.0;
    pm.mousePressed(press(100, 100));

    // 5 map units are 10 component pixels at zoom 2: still a click; 6 are 12: not.
    assertTrue(pm.isClick(new Point(105, 100)));
    assertFalse(pm.isClick(new Point(106, 100)));
  }

  @Test
  public void isClickFalseOnceThresholdBreached() {
    pm.mousePressed(press(100, 100));
    pm.setBreachedThreshold(true);

    assertFalse(pm.isClick(new Point(100, 100)));
  }

  @Test
  public void dragBeyondThresholdSetsBreached() {
    pm.mousePressed(press(100, 100));

    pm.mouseDragged(drag(100 + THRESHOLD + 1, 100));

    assertTrue(pm.getBreachedThreshold());
  }

  @Test
  public void dragExactlyAtThresholdDoesNotBreach() {
    pm.mousePressed(press(100, 100));

    pm.mouseDragged(drag(100, 100 + THRESHOLD));

    assertFalse(pm.getBreachedThreshold());
  }

  @Test
  public void dragWithoutPressDoesNotBreach() {
    pm.mouseDragged(drag(500, 500));

    assertFalse(pm.getBreachedThreshold());
  }

  @Test
  public void pressDragReleaseDropsAtReleasePoint() {
    found = piece();
    pm.mousePressed(press(100, 100));
    pm.mouseDragged(drag(200, 150));

    pm.mouseReleased(release(200, 150));

    assertEquals(List.of(new Point(200, 150)), pm.drops);
    assertNull(pm.dragBegin);
    assertFalse(pm.getBreachedThreshold());
    verify(view).setCursor(null);
  }

  @Test
  public void releaseWithinThresholdDoesNotDrop() {
    found = piece();
    pm.mousePressed(press(100, 100));

    pm.mouseReleased(release(100 + THRESHOLD, 100));

    assertTrue(pm.drops.isEmpty());
    assertNull(pm.dragBegin);
  }

  /**
   * Characterises current behaviour: once the threshold is breached, a release
   * back at the press point still drops there, because {@code isClick} is
   * false after a breach (MM/PieceMover.java:1352-1356).
   */
  @Test
  public void dragOutAndBackStillDrops() {
    found = piece();
    pm.mousePressed(press(100, 100));
    pm.mouseDragged(drag(200, 100));

    pm.mouseReleased(release(100, 100));

    assertEquals(List.of(new Point(100, 100)), pm.drops);
  }

  @Test
  public void clickCountTwoReleaseDoesNotDropButEndsDrag() {
    found = piece();
    pm.mousePressed(press(100, 100));
    pm.mouseDragged(drag(200, 150));

    pm.mouseReleased(mouse(MouseEvent.MOUSE_RELEASED, 200, 150, 0, 2, MouseEvent.BUTTON1));

    assertTrue(pm.drops.isEmpty());
    assertNull(pm.dragBegin);
    assertFalse(pm.getBreachedThreshold());
  }

  @Test
  public void contextButtonReleaseDoesNotDrop() {
    found = piece();
    pm.mousePressed(press(100, 100));
    pm.mouseDragged(drag(200, 150));

    pm.mouseReleased(mouse(MouseEvent.MOUSE_RELEASED, 200, 150, 0, 1, MouseEvent.BUTTON3));

    assertTrue(pm.drops.isEmpty());
  }

  /**
   * Characterises current behaviour: a main-button release with no press
   * before it calls {@code performDrop}, because {@code isClick} returns false
   * when {@code dragBegin} is null, and "not a click" means drop
   * (MM/PieceMover.java:1332, 1368-1371). A synthetic clickCount=1
   * release without its press would therefore reach {@code performDrop};
   * with an empty DragBuffer {@code movePieces} has nothing to move (not
   * tested here).
   */
  @Test
  public void releaseWithoutPressDrops() {
    pm.mouseReleased(release(300, 300));

    assertEquals(List.of(new Point(300, 300)), pm.drops);
  }
}
