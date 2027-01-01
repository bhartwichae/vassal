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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import VASSAL.build.GameModule;
import VASSAL.build.module.GlobalOptions;
import VASSAL.build.module.Map;
import VASSAL.counters.BasicPiece;
import VASSAL.counters.DragBuffer;
import VASSAL.counters.GamePiece;
import VASSAL.counters.KeyBuffer;
import VASSAL.counters.PieceFinder;
import VASSAL.counters.PieceVisitorDispatcher;
import VASSAL.counters.Stack;
import VASSAL.preferences.Prefs;
import VASSAL.tools.swing.SwingUtils;

import java.awt.Point;
import java.awt.Rectangle;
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
 * Characterises {@link KeyBufferer}'s selection on press and its band-select
 * on release (TEST_BASELINE gap 2, area C).
 *
 * <p>Touch support sends synthetic button-3 popup releases and clickCount=2
 * releases through Map dispatch, where KeyBufferer is a local listener; these
 * tests pin what such releases do to the selection today (DESIGN.md §9, N6).
 * The map is a Mockito mock with identity coordinates (zoom 1.0).</p>
 */
public class KeyBuffererTest {

  /** The selection-toggle modifier of SwingUtils' input classifier on this OS. */
  private static final int TOGGLE = SystemUtils.IS_OS_MAC ? InputEvent.META_DOWN_MASK : InputEvent.CTRL_DOWN_MASK;
  private static final int THRESHOLD = 10;

  private boolean savedMacLegacy;
  private MockedStatic<GameModule> staticGm;
  private MockedStatic<GlobalOptions> staticGo;
  private Map map;
  private KeyBufferer kb;
  private final List<GamePiece> onMap = new ArrayList<>();
  private final java.util.Map<Point, GamePiece> hit = new java.util.HashMap<>();
  private JComponent view;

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
    when(map.getPieceCollection()).thenReturn(mock(PieceCollection.class));
    when(map.findPiece(any(Point.class), any(PieceFinder.class))).thenAnswer(i -> hit.get(i.<Point>getArgument(0)));
    when(map.mapToComponent(any(Point.class))).thenAnswer(i -> new Point(i.<Point>getArgument(0)));
    when(map.componentToMap(any(Rectangle.class))).thenAnswer(i -> new Rectangle(i.<Rectangle>getArgument(0)));
    doAnswer(i -> {
      final PieceVisitorDispatcher d = i.getArgument(0);
      for (final GamePiece p : onMap) {
        d.accept(p);
      }
      return null;
    }).when(map).apply(any(PieceVisitorDispatcher.class));

    kb = new KeyBufferer();
    kb.map = map;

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

  private BasicPiece piece(int x, int y) {
    final BasicPiece p = new BasicPiece();
    p.setPosition(new Point(x, y));
    hit.put(new Point(x, y), p);
    onMap.add(p);
    return p;
  }

  private MouseEvent mouse(int id, int x, int y, int modifiersEx, int clickCount, boolean popup, int button) {
    return new MouseEvent(view, id, 1L, modifiersEx, x, y, x, y, clickCount, popup, button);
  }

  private MouseEvent press(int x, int y, int extraModifiers) {
    return mouse(MouseEvent.MOUSE_PRESSED, x, y, InputEvent.BUTTON1_DOWN_MASK | extraModifiers, 1, false,
      MouseEvent.BUTTON1);
  }

  private MouseEvent release(int x, int y, int extraModifiers) {
    return mouse(MouseEvent.MOUSE_RELEASED, x, y, extraModifiers, 1, false, MouseEvent.BUTTON1);
  }

  private void click(int x, int y, int extraModifiers) {
    kb.mousePressed(press(x, y, extraModifiers));
    kb.mouseReleased(release(x, y, extraModifiers));
  }

  private List<GamePiece> selected() {
    return KeyBuffer.getBuffer().asList();
  }

  @Test
  public void clickSelectsOnlyThatPiece() {
    final BasicPiece a = piece(10, 10);
    final BasicPiece b = piece(50, 50);
    KeyBuffer.getBuffer().add(b);

    click(10, 10, 0);

    assertEquals(List.of(a), selected());
  }

  @Test
  public void selectionHappensOnPressNotRelease() {
    final BasicPiece a = piece(10, 10);

    kb.mousePressed(press(10, 10, 0));

    assertEquals(List.of(a), selected());
  }

  @Test
  public void shiftClickAddsToSelection() {
    final BasicPiece a = piece(10, 10);
    final BasicPiece b = piece(50, 50);
    KeyBuffer.getBuffer().add(b);

    click(10, 10, InputEvent.SHIFT_DOWN_MASK);

    assertEquals(List.of(b, a), selected());
  }

  @Test
  public void toggleClickAddsUnselectedPiece() {
    final BasicPiece a = piece(10, 10);
    final BasicPiece b = piece(50, 50);
    KeyBuffer.getBuffer().add(b);

    click(10, 10, TOGGLE);

    assertEquals(List.of(b, a), selected());
  }

  @Test
  public void toggleClickRemovesSelectedPiece() {
    final BasicPiece a = piece(10, 10);
    final BasicPiece b = piece(50, 50);
    KeyBuffer.getBuffer().add(a);
    KeyBuffer.getBuffer().add(b);

    click(10, 10, TOGGLE);

    assertEquals(List.of(b), selected());
  }

  @Test
  public void plainClickOnSelectedPieceKeepsWholeSelection() {
    final BasicPiece a = piece(10, 10);
    final BasicPiece b = piece(50, 50);
    KeyBuffer.getBuffer().add(a);
    KeyBuffer.getBuffer().add(b);

    click(10, 10, 0);

    assertEquals(List.of(a, b), selected());
  }

  @Test
  public void clickOnUnexpandedStackSelectsWholeStack() {
    final BasicPiece bottom = new BasicPiece();
    final BasicPiece top = new BasicPiece();
    final Stack s = new Stack(bottom);
    s.add(top);
    s.setPosition(new Point(10, 10));
    hit.put(new Point(10, 10), top);

    click(10, 10, 0);

    assertEquals(List.of(bottom, top), selected());
  }

  @Test
  public void emptySpaceClickClearsSelection() {
    final BasicPiece b = piece(50, 50);
    KeyBuffer.getBuffer().add(b);

    click(200, 200, 0);

    assertTrue(selected().isEmpty());
    assertFalse(kb.isLasso());
  }

  @Test
  public void shiftEmptySpaceClickKeepsSelection() {
    final BasicPiece b = piece(50, 50);
    KeyBuffer.getBuffer().add(b);

    click(200, 200, InputEvent.SHIFT_DOWN_MASK);

    assertEquals(List.of(b), selected());
  }

  @Test
  public void consumedPressIsIgnored() {
    final BasicPiece b = piece(50, 50);
    piece(10, 10);
    KeyBuffer.getBuffer().add(b);
    final MouseEvent e = press(10, 10, 0);
    e.consume();

    kb.mousePressed(e);

    assertEquals(List.of(b), selected());
  }

  @Test
  public void bandSelectOverThresholdSelectsPiecesInside() {
    final BasicPiece inside = piece(60, 60);
    final BasicPiece outside = piece(300, 300);
    final BasicPiece old = piece(400, 400);
    KeyBuffer.getBuffer().add(old);

    kb.mousePressed(press(20, 20, 0));
    kb.mouseDragged(mouse(MouseEvent.MOUSE_DRAGGED, 120, 120, InputEvent.BUTTON1_DOWN_MASK, 0, false,
      MouseEvent.NOBUTTON));
    assertTrue(kb.isLasso());
    kb.mouseReleased(release(120, 120, 0));

    assertEquals(List.of(inside), selected());
    assertFalse(selected().contains(outside));
    assertTrue(kb.isLasso());
  }

  @Test
  public void bandSelectBelowThresholdIsNotLasso() {
    piece(300, 300);

    kb.mousePressed(press(20, 20, 0));
    kb.mouseDragged(mouse(MouseEvent.MOUSE_DRAGGED, 20 + THRESHOLD - 1, 20, InputEvent.BUTTON1_DOWN_MASK, 0, false,
      MouseEvent.NOBUTTON));
    kb.mouseReleased(release(20 + THRESHOLD - 1, 20, 0));

    assertFalse(kb.isLasso());
    assertTrue(selected().isEmpty());
  }

  @Test
  public void bandSelectExactlyAtThresholdIsLasso() {
    kb.mousePressed(press(20, 20, 0));
    kb.mouseDragged(mouse(MouseEvent.MOUSE_DRAGGED, 20, 20 + THRESHOLD, InputEvent.BUTTON1_DOWN_MASK, 0, false,
      MouseEvent.NOBUTTON));

    assertTrue(kb.isLasso());
  }

  /**
   * Characterises current behaviour: a button-3 popup-trigger release after a
   * finished click does nothing to the selection, because KeyBufferer selects
   * on press and its release only resolves a band-select or a mat-cargo click
   * (MM/KeyBufferer.java:386-395). This is what a synthetic long-press popup
   * release meets (DESIGN.md §9, N6).
   */
  @Test
  public void buttonThreeReleaseAfterClickKeepsSelection() {
    final BasicPiece a = piece(10, 10);
    final BasicPiece b = piece(50, 50);
    click(10, 10, 0);
    kb.mousePressed(press(50, 50, InputEvent.SHIFT_DOWN_MASK));
    kb.mouseReleased(release(50, 50, InputEvent.SHIFT_DOWN_MASK));
    assertEquals(List.of(a, b), selected());

    kb.mouseReleased(mouse(MouseEvent.MOUSE_RELEASED, 10, 10, 0, 1, true, MouseEvent.BUTTON3));

    assertEquals(List.of(a, b), selected());
    assertFalse(kb.isLasso());
  }

  /**
   * Characterises current behaviour: a clickCount=2 button-1 release after a
   * finished click does nothing to the selection (MM/KeyBufferer.java:386-395).
   * This is what a synthetic double-tap release meets (DESIGN.md §9, N6).
   */
  @Test
  public void doubleClickReleaseAfterClickKeepsSelection() {
    final BasicPiece a = piece(10, 10);
    click(10, 10, 0);

    kb.mouseReleased(mouse(MouseEvent.MOUSE_RELEASED, 10, 10, 0, 2, false, MouseEvent.BUTTON1));

    assertEquals(List.of(a), selected());
  }

  /**
   * Characterises current behaviour: a button-3 release that arrives while a
   * band-select from an empty-space press is open resolves that band-select,
   * clearing the old selection (MM/KeyBufferer.java:398-444). A synthetic popup
   * release must therefore not land between an empty-space press and its own
   * release.
   */
  @Test
  public void buttonThreeReleaseDuringBandSelectResolvesIt() {
    final BasicPiece old = piece(400, 400);
    KeyBuffer.getBuffer().add(old);
    kb.mousePressed(press(20, 20, InputEvent.SHIFT_DOWN_MASK));
    assertEquals(List.of(old), selected());

    kb.mouseReleased(mouse(MouseEvent.MOUSE_RELEASED, 20, 20, 0, 1, true, MouseEvent.BUTTON3));

    assertTrue(selected().isEmpty());
  }

  /**
   * Characterises current behaviour: a button-3 press on an unselected piece
   * clears the selection and selects that piece alone (MM/KeyBufferer.java:252-274).
   */
  @Test
  public void buttonThreePressSelectsOnlyThatPiece() {
    final BasicPiece a = piece(10, 10);
    final BasicPiece b = piece(50, 50);
    KeyBuffer.getBuffer().add(b);

    kb.mousePressed(mouse(MouseEvent.MOUSE_PRESSED, 10, 10, InputEvent.BUTTON3_DOWN_MASK, 1, true,
      MouseEvent.BUTTON3));

    assertEquals(List.of(a), selected());
  }

  private MouseEvent drag(int x, int y) {
    return mouse(MouseEvent.MOUSE_DRAGGED, x, y, InputEvent.BUTTON1_DOWN_MASK, 0, false, MouseEvent.NOBUTTON);
  }

  /**
   * Lost release, rule 1: a button-1 press ends a band-select left open by an
   * earlier press whose release never arrived (on Linux, a press that closes a
   * popup menu).
   */
  @Test
  public void buttonOnePressDropsBandSelectWithLostRelease() {
    piece(100, 100);
    kb.mousePressed(press(20, 20, 0));
    assertNotNull(kb.selection);

    kb.mousePressed(press(100, 100, 0));

    assertNull(kb.selection);
  }

  /** Lost release, rule 2: a small drag on a piece afterwards selects exactly that piece. */
  @Test
  public void smallDragOnPieceAfterLostReleaseSelectsOnlyThatPiece() {
    final BasicPiece a = piece(100, 100);
    kb.mousePressed(press(20, 200, 0));

    kb.mousePressed(press(100, 100, 0));
    kb.mouseDragged(drag(100 - (THRESHOLD - 1), 100));
    kb.mouseReleased(release(100 - (THRESHOLD - 1), 100, 0));

    assertEquals(List.of(a), selected());
  }

  /** Lost release, rule 3: a box from the old press would hold another piece and the pressed one. */
  @Test
  public void lostReleaseBoxHoldingBothPiecesSelectsOnlyPressedPiece() {
    final BasicPiece a = piece(100, 100);
    piece(60, 60);
    kb.mousePressed(press(20, 20, 0));

    kb.mousePressed(press(100, 100, 0));
    kb.mouseDragged(drag(105, 105));
    kb.mouseReleased(release(105, 105, 0));

    assertEquals(List.of(a), selected());
  }

  /** Lost release, rule 3: a box from the old press would hold another piece but not the pressed one. */
  @Test
  public void lostReleaseBoxHoldingOnlyOtherPieceSelectsOnlyPressedPiece() {
    final BasicPiece a = piece(100, 100);
    piece(60, 60);
    kb.mousePressed(press(20, 20, 0));

    kb.mousePressed(press(100, 100, 0));
    kb.mouseDragged(drag(95, 95));
    kb.mouseReleased(release(95, 95, 0));

    assertEquals(List.of(a), selected());
  }

  /** Lost release, rule 4: a box already dragged past the threshold is dropped, not resolved. */
  @Test
  public void clickOnPieceAfterLostLassoReleaseSelectsOnlyThatPiece() {
    final BasicPiece a = piece(100, 100);
    piece(230, 230);
    kb.mousePressed(press(200, 200, 0));
    kb.mouseDragged(drag(260, 260));
    assertTrue(kb.isLasso());

    click(100, 100, 0);

    assertEquals(List.of(a), selected());
    assertFalse(kb.isLasso());
  }

  /** Lost release, rule 5: after a new empty-space press, the new box alone decides. */
  @Test
  public void newBandSelectAfterLostReleaseIgnoresOldAnchor() {
    final BasicPiece inside = piece(60, 60);
    piece(200, 200);
    kb.mousePressed(press(300, 300, 0));

    kb.mousePressed(press(20, 20, 0));
    kb.mouseDragged(drag(120, 120));
    kb.mouseReleased(release(120, 120, 0));

    assertEquals(List.of(inside), selected());
  }

  /**
   * Lost release, rule 6: a button-3 press (button 1 still down) does not drop
   * the open band-select.
   */
  @Test
  public void buttonThreePressDuringBandSelectKeepsItOpen() {
    final BasicPiece inside = piece(60, 60);
    piece(300, 300);
    kb.mousePressed(press(20, 20, 0));
    kb.mouseDragged(drag(120, 120));

    kb.mousePressed(mouse(MouseEvent.MOUSE_PRESSED, 300, 300,
      InputEvent.BUTTON1_DOWN_MASK | InputEvent.BUTTON3_DOWN_MASK, 1, true, MouseEvent.BUTTON3));
    assertNotNull(kb.selection);
    kb.mouseReleased(release(120, 120, 0));

    assertTrue(selected().contains(inside));
  }
}
