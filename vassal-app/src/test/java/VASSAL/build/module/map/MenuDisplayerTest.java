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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import VASSAL.build.GameModule;
import VASSAL.build.module.GlobalOptions;
import VASSAL.build.module.Map;
import VASSAL.counters.ActionButton;
import VASSAL.counters.BasicPiece;
import VASSAL.counters.GamePiece;
import VASSAL.counters.KeyBuffer;
import VASSAL.counters.PieceFinder;
import VASSAL.preferences.Prefs;

import java.awt.Component;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import javax.swing.JComponent;
import javax.swing.JPopupMenu;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

/**
 * Characterises {@link MenuDisplayer#maybePopup(MouseEvent, boolean)} through
 * its {@code mousePressed}/{@code mouseReleased} entry points (TEST_BASELINE
 * gap 3, area E).
 *
 * <p>The long-press design (DESIGN.md §6) posts a synthetic popup-trigger
 * release; these tests pin the trigger gate and its suppression rules. No
 * display is needed: {@code MenuDisplayer} has no protected hook before
 * {@code popup.show} ({@code createPopup} is public static), so the static
 * {@code createPopup} is stubbed to return a mock {@link JPopupMenu} and
 * recorded. {@code show} runs only when the view says it is showing
 * (MM/MenuDisplayer.java:348), and the view is a mock.</p>
 */
public class MenuDisplayerTest {

  private MockedStatic<GameModule> staticGm;
  private MockedStatic<GlobalOptions> staticGo;
  private MockedStatic<MenuDisplayer> staticMd;
  private Map map;
  private JComponent view;
  private PieceMover pieceMover;
  private KeyBufferer keyBufferer;
  private JPopupMenu popup;
  private MenuDisplayer md;
  private GamePiece found;

  @BeforeEach
  public void setUp() {
    staticGo = Mockito.mockStatic(GlobalOptions.class);
    staticGo.when(GlobalOptions::getInstance).thenReturn(mock(GlobalOptions.class));

    final GameModule gm = mock(GameModule.class);
    final Prefs prefs = mock(Prefs.class);
    when(prefs.getValue(anyString())).thenReturn(1);
    when(gm.getPrefs()).thenReturn(prefs);
    staticGm = Mockito.mockStatic(GameModule.class);
    staticGm.when(GameModule::getGameModule).thenReturn(gm);

    popup = mock(JPopupMenu.class);
    staticMd = Mockito.mockStatic(MenuDisplayer.class, Mockito.CALLS_REAL_METHODS);
    staticMd.when(() -> MenuDisplayer.createPopup(any(GamePiece.class), anyBoolean())).thenReturn(popup);

    map = mock(Map.class);
    view = mock(JComponent.class);
    when(map.getView()).thenReturn(view);
    pieceMover = mock(PieceMover.class);
    keyBufferer = mock(KeyBufferer.class);
    when(map.getPieceMover()).thenReturn(pieceMover);
    when(map.getKeyBufferer()).thenReturn(keyBufferer);
    when(map.findPiece(any(Point.class), any(PieceFinder.class))).thenAnswer(i -> found);
    when(map.positionOf(any(GamePiece.class))).thenReturn(new Point(100, 100));
    when(map.mapToComponent(any(Point.class))).thenAnswer(i -> {
      final Point p = i.getArgument(0);
      return new Point(p.x * 2, p.y * 2);
    });

    md = new MenuDisplayer();
    md.map = map;
    md.targetSelector = md.createTargetSelector();

    KeyBuffer.getBuffer().clear();
    KeyBuffer.getBuffer().setClickPoint(new Point(-1, -1));
  }

  @AfterEach
  public void tearDown() {
    KeyBuffer.getBuffer().clear();
    KeyBuffer.getBuffer().setClickPoint(new Point());
    staticMd.close();
    staticGm.close();
    staticGo.close();
  }

  /** A plain piece on the map. */
  private GamePiece plainPiece() {
    final BasicPiece p = new BasicPiece();
    p.setPosition(new Point(100, 100));
    p.setMap(map);
    return p;
  }

  /**
   * A piece with an ActionButton trait whose launch-menu flag is set, using
   * the whole piece shape as its hot spot (version 0, no bounds). Its shape is
   * a 40 by 40 square around the piece centre.
   */
  private GamePiece launchButtonPiece() {
    final BasicPiece inner = new BasicPiece();
    inner.setPosition(new Point(100, 100));
    inner.setMap(map);
    return new ActionButton(ActionButton.ID + ";0;0;0;0;Menu;true;true;0", inner) {
      @Override
      public Shape getShape() {
        return new Rectangle(-20, -20, 40, 40);
      }
    };
  }

  private MouseEvent mouse(int id, int modifiersEx, boolean popupTrigger, int button) {
    return new MouseEvent(view, id, 1L, modifiersEx, 105, 105, 105, 105, 1, popupTrigger, button);
  }

  private MouseEvent triggerPress() {
    return mouse(MouseEvent.MOUSE_PRESSED, InputEvent.BUTTON3_DOWN_MASK, true, MouseEvent.BUTTON3);
  }

  private MouseEvent triggerRelease() {
    return mouse(MouseEvent.MOUSE_RELEASED, 0, true, MouseEvent.BUTTON3);
  }

  private MouseEvent plainRelease(int modifiersEx) {
    return mouse(MouseEvent.MOUSE_RELEASED, modifiersEx, false, MouseEvent.BUTTON1);
  }

  private void assertPopupBuilt(MouseEvent e) {
    staticMd.verify(() -> MenuDisplayer.createPopup(found, true));
    assertTrue(e.isConsumed());
  }

  private void assertNoPopup(MouseEvent e) {
    staticMd.verify(() -> MenuDisplayer.createPopup(any(GamePiece.class), anyBoolean()), never());
    assertFalse(e.isConsumed());
  }

  @Test
  public void triggerPressOnPieceBuildsPopupAndConsumes() {
    found = plainPiece();
    final MouseEvent e = triggerPress();

    md.mousePressed(e);

    assertPopupBuilt(e);
    // The view is not showing, so the menu is not shown and the click point is not set.
    verify(popup, never()).show(any(Component.class), anyInt(), anyInt());
    assertEquals(new Point(-1, -1), KeyBuffer.getBuffer().getClickPoint());
  }

  @Test
  public void triggerReleaseOnPieceBuildsPopupAndConsumes() {
    found = plainPiece();
    final MouseEvent e = triggerRelease();

    md.mouseReleased(e);

    assertPopupBuilt(e);
  }

  @Test
  public void triggerOnShowingViewShowsAtComponentPoint() {
    found = plainPiece();
    when(view.isShowing()).thenReturn(true);
    final MouseEvent e = triggerRelease();

    md.mouseReleased(e);

    verify(popup).show(view, 210, 210);
    assertEquals(new Point(105, 105), KeyBuffer.getBuffer().getClickPoint());
    assertTrue(e.isConsumed());
  }

  @Test
  public void triggerWithNoPieceDoesNothing() {
    found = null;
    final MouseEvent e = triggerRelease();

    md.mouseReleased(e);

    assertNoPopup(e);
  }

  /**
   * Characterises current behaviour: with popupTrigger true, Alt and Shift do
   * not suppress the menu; they are checked only on the non-trigger path
   * (MM/MenuDisplayer.java:259-262).
   */
  @Test
  public void triggerIgnoresAltAndShift() {
    found = plainPiece();
    final MouseEvent e = mouse(MouseEvent.MOUSE_RELEASED, InputEvent.ALT_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK, true,
      MouseEvent.BUTTON3);

    md.mouseReleased(e);

    assertPopupBuilt(e);
  }

  /**
   * Characterises current behaviour: with popupTrigger true, a breached drag
   * threshold and a lasso do not suppress the menu; those checks sit inside
   * the non-trigger block (MM/MenuDisplayer.java:263-268). A synthetic
   * long-press release after a finger drag would still open the menu.
   */
  @Test
  public void triggerIgnoresBreachedThresholdAndLasso() {
    found = plainPiece();
    when(pieceMover.getBreachedThreshold()).thenReturn(true);
    when(keyBufferer.isLasso()).thenReturn(true);
    final MouseEvent e = triggerRelease();

    md.mouseReleased(e);

    assertPopupBuilt(e);
  }

  @Test
  public void nonTriggerReleaseOnLaunchMenuActionButtonBuildsPopup() {
    found = launchButtonPiece();
    final MouseEvent e = plainRelease(0);

    md.mouseReleased(e);

    assertPopupBuilt(e);
  }

  @Test
  public void nonTriggerPressOnLaunchMenuActionButtonDoesNothing() {
    found = launchButtonPiece();
    final MouseEvent e = mouse(MouseEvent.MOUSE_PRESSED, InputEvent.BUTTON1_DOWN_MASK, false, MouseEvent.BUTTON1);

    md.mousePressed(e);

    assertNoPopup(e);
  }

  @Test
  public void nonTriggerReleaseWithAltDoesNothing() {
    found = launchButtonPiece();
    final MouseEvent e = plainRelease(InputEvent.ALT_DOWN_MASK);

    md.mouseReleased(e);

    assertNoPopup(e);
  }

  @Test
  public void nonTriggerReleaseWithShiftDoesNothing() {
    found = launchButtonPiece();
    final MouseEvent e = plainRelease(InputEvent.SHIFT_DOWN_MASK);

    md.mouseReleased(e);

    assertNoPopup(e);
  }

  @Test
  public void nonTriggerReleaseAfterBreachedThresholdDoesNothing() {
    found = launchButtonPiece();
    when(pieceMover.getBreachedThreshold()).thenReturn(true);
    final MouseEvent e = plainRelease(0);

    md.mouseReleased(e);

    assertNoPopup(e);
  }

  @Test
  public void nonTriggerReleaseAfterLassoDoesNothing() {
    found = launchButtonPiece();
    when(keyBufferer.isLasso()).thenReturn(true);
    final MouseEvent e = plainRelease(0);

    md.mouseReleased(e);

    assertNoPopup(e);
  }

  @Test
  public void nonTriggerReleaseOnPlainPieceDoesNothing() {
    found = plainPiece();
    final MouseEvent e = plainRelease(0);

    md.mouseReleased(e);

    assertNoPopup(e);
  }

  /**
   * Characterises current behaviour: a button-3 release with popupTrigger
   * false is treated like any other non-trigger release, so on a plain piece
   * it opens no menu. Only {@code isPopupTrigger()} opens it
   * (MM/MenuDisplayer.java:259). A synthetic long-press release must set
   * popupTrigger, not only the button.
   */
  @Test
  public void buttonThreeReleaseWithoutPopupTriggerDoesNothing() {
    found = plainPiece();
    final MouseEvent e = mouse(MouseEvent.MOUSE_RELEASED, 0, false, MouseEvent.BUTTON3);

    md.mouseReleased(e);

    assertNoPopup(e);
  }

  /**
   * Characterises current behaviour: the event is consumed once the gates are
   * passed, even if no popup could be built (MM/MenuDisplayer.java:324-357).
   */
  @Test
  public void triggerConsumesEvenWhenNoPopupIsBuilt() {
    found = plainPiece();
    staticMd.when(() -> MenuDisplayer.createPopup(any(GamePiece.class), eq(true))).thenReturn(null);
    final MouseEvent e = triggerRelease();

    md.mouseReleased(e);

    assertTrue(e.isConsumed());
    verify(view, never()).isShowing();
  }
}
