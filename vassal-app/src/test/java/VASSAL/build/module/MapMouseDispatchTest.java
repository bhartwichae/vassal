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
package VASSAL.build.module;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import VASSAL.build.GameModule;
import VASSAL.build.module.index.IndexManager;
import VASSAL.build.module.map.Zoomer;
import VASSAL.counters.DragBuffer;
import VASSAL.counters.GamePiece;
import VASSAL.counters.KeyBuffer;
import VASSAL.preferences.Prefs;
import VASSAL.tools.DebugControls;

import java.awt.Component;
import java.awt.Point;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

/**
 * Characterises {@link Map}'s own mouse dispatch: {@link Map#translateEvent},
 * the local listener chain, the pushed listener stack, the release bounds gate
 * and the active-map handoff on press (TEST_BASELINE gap 1, area A).
 *
 * <p>Touch support (DESIGN.md §6) sends synthetic double-click and popup
 * releases through this dispatch and registers its own local listener, so this
 * pins what the dispatch does today. Headless: a plain {@code new Map()}, never
 * {@code Map.addTo}.</p>
 */
public class MapMouseDispatchTest {

  private MockedStatic<GameModule> staticGm;
  private MockedStatic<GlobalOptions> staticGo;
  private Map map;
  private Component view;
  private final List<String> log = new ArrayList<>();

  /** Records every event it gets, under its name. */
  private class Recorder implements MouseListener {
    final String name;
    final List<MouseEvent> events = new ArrayList<>();

    Recorder(String name) {
      this.name = name;
    }

    private void record(String kind, MouseEvent e) {
      events.add(e);
      log.add(name + ":" + kind);
    }

    @Override
    public void mouseClicked(MouseEvent e) {
      record("clicked", e);
    }

    @Override
    public void mousePressed(MouseEvent e) {
      record("pressed", e);
    }

    @Override
    public void mouseReleased(MouseEvent e) {
      record("released", e);
    }

    @Override
    public void mouseEntered(MouseEvent e) {
      record("entered", e);
    }

    @Override
    public void mouseExited(MouseEvent e) {
      record("exited", e);
    }
  }

  @BeforeEach
  public void setUp() {
    staticGo = Mockito.mockStatic(GlobalOptions.class);
    staticGo.when(GlobalOptions::getInstance).thenReturn(mock(GlobalOptions.class));

    final GameModule gm = mock(GameModule.class);
    when(gm.getGameState()).thenReturn(mock(GameState.class));
    when(gm.getIndexManager()).thenReturn(mock(IndexManager.class));
    when(gm.getDebugControls()).thenReturn(mock(DebugControls.class));
    final Prefs prefs = mock(Prefs.class);
    when(prefs.getValue(anyString())).thenReturn(1);
    when(gm.getPrefs()).thenReturn(prefs);
    staticGm = Mockito.mockStatic(GameModule.class);
    staticGm.when(GameModule::getGameModule).thenReturn(gm);
    EdtGameModule.install(gm);

    map = new Map();
    view = map.getView();
    // The view has no size until it is laid out; the release gate needs one.
    view.setSize(500, 400);
    Map.activeMap = null;
    KeyBuffer.getBuffer().clear();
    DragBuffer.getBuffer().clear();
    EdtGameModule.drainAndHold();
  }

  @AfterEach
  public void tearDown() {
    try {
      EdtGameModule.uninstall();
    }
    finally {
      Map.activeMap = null;
      KeyBuffer.getBuffer().clear();
      DragBuffer.getBuffer().clear();
      staticGm.close();
      staticGo.close();
    }
  }

  private MouseEvent event(int id, int x, int y, int modifiersEx, int clickCount, boolean popup, int button) {
    return new MouseEvent(view, id, 1L, modifiersEx, x, y, x + 1000, y + 2000, clickCount, popup, button);
  }

  private MouseEvent press(int x, int y) {
    return event(MouseEvent.MOUSE_PRESSED, x, y, InputEvent.BUTTON1_DOWN_MASK, 1, false, MouseEvent.BUTTON1);
  }

  private MouseEvent release(int x, int y) {
    return event(MouseEvent.MOUSE_RELEASED, x, y, 0, 1, false, MouseEvent.BUTTON1);
  }

  @Test
  public void translateEventCopiesFieldsAtZoomOne() {
    final int mods = InputEvent.BUTTON3_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK | InputEvent.ALT_DOWN_MASK;
    final MouseEvent in = event(MouseEvent.MOUSE_RELEASED, 40, 30, mods, 2, true, MouseEvent.BUTTON3);

    final MouseEvent out = map.translateEvent(in);

    assertNotSame(in, out);
    assertEquals(new Point(40, 30), out.getPoint());
    assertEquals(2, out.getClickCount());
    assertEquals(MouseEvent.BUTTON3, out.getButton());
    assertTrue(out.isPopupTrigger());
    assertEquals(mods, out.getModifiersEx());
    assertEquals(MouseEvent.MOUSE_RELEASED, out.getID());
    assertSame(view, out.getComponent());
    assertEquals(1040, out.getXOnScreen());
    assertEquals(2030, out.getYOnScreen());
  }

  @Test
  public void translateEventScalesPointByInverseZoom() {
    final Zoomer zoomer = mock(Zoomer.class);
    when(zoomer.getZoomFactor()).thenReturn(2.0);
    map.setZoomer(zoomer);
    assertEquals(2.0, map.getZoom());

    final MouseEvent out = map.translateEvent(event(MouseEvent.MOUSE_PRESSED, 40, 30, 0, 1, false, MouseEvent.BUTTON1));

    assertEquals(new Point(20, 15), out.getPoint());
    // Screen coordinates are not scaled.
    assertEquals(1040, out.getXOnScreen());
  }

  /**
   * Characterises current behaviour: the translated event is a new object,
   * so a consumed input event arrives unconsumed (Map.java:1901-1910).
   */
  @Test
  public void translateEventDropsConsumedFlag() {
    final MouseEvent in = press(10, 10);
    in.consume();

    assertFalse(map.translateEvent(in).isConsumed());
  }

  @Test
  public void pressReleaseClickReachLocalListenerInMapCoordinates() {
    final Zoomer zoomer = mock(Zoomer.class);
    when(zoomer.getZoomFactor()).thenReturn(0.5);
    map.setZoomer(zoomer);
    final Recorder r = new Recorder("r");
    map.addLocalMouseListener(r);

    map.mousePressed(press(10, 20));
    map.mouseReleased(release(10, 20));
    map.mouseClicked(event(MouseEvent.MOUSE_CLICKED, 10, 20, 0, 2, false, MouseEvent.BUTTON1));

    assertEquals(List.of("r:pressed", "r:released", "r:clicked"), log);
    for (final MouseEvent e : r.events) {
      assertEquals(new Point(20, 40), e.getPoint());
    }
    assertEquals(2, r.events.get(2).getClickCount());
  }

  @Test
  public void addLocalMouseListenerFirstRunsBeforeEarlierListeners() {
    map.addLocalMouseListener(new Recorder("a"));
    map.addLocalMouseListener(new Recorder("b"));
    map.addLocalMouseListenerFirst(new Recorder("first"));

    map.mousePressed(press(5, 5));

    assertEquals(List.of("first:pressed", "a:pressed", "b:pressed"), log);
  }

  @Test
  public void removedLocalListenerGetsNothing() {
    final Recorder a = new Recorder("a");
    map.addLocalMouseListener(a);
    map.addLocalMouseListener(new Recorder("b"));
    map.removeLocalMouseListener(a);

    map.mousePressed(press(5, 5));

    assertEquals(List.of("b:pressed"), log);
  }

  @Test
  public void pushedListenerTakesEventsInsteadOfMulticaster() {
    map.addLocalMouseListener(new Recorder("local"));
    final Recorder pushed = new Recorder("pushed");
    map.pushMouseListener(pushed);

    map.mousePressed(press(5, 5));
    map.mouseReleased(release(5, 5));
    map.mouseClicked(event(MouseEvent.MOUSE_CLICKED, 5, 5, 0, 1, false, MouseEvent.BUTTON1));

    assertEquals(List.of("pushed:pressed", "pushed:released", "pushed:clicked"), log);
  }

  @Test
  public void onlyTopOfStackGetsEvents() {
    map.pushMouseListener(new Recorder("bottom"));
    map.pushMouseListener(new Recorder("top"));

    map.mousePressed(press(5, 5));

    assertEquals(List.of("top:pressed"), log);
  }

  @Test
  public void popMouseListenerWithArgumentPopsOnlyWhenOnTop() {
    map.addLocalMouseListener(new Recorder("local"));
    final Recorder bottom = new Recorder("bottom");
    final Recorder top = new Recorder("top");
    map.pushMouseListener(bottom);
    map.pushMouseListener(top);

    map.popMouseListener(bottom); // not on top: nothing happens
    map.mousePressed(press(5, 5));
    map.popMouseListener(top);
    map.mousePressed(press(5, 5));
    map.popMouseListener(bottom);
    map.mousePressed(press(5, 5));

    assertEquals(List.of("top:pressed", "bottom:pressed", "local:pressed"), log);
  }

  @Test
  public void popMouseListenerWithArgumentOnEmptyStackDoesNothing() {
    map.addLocalMouseListener(new Recorder("local"));

    map.popMouseListener(new Recorder("never pushed"));
    map.mousePressed(press(5, 5));

    assertEquals(List.of("local:pressed"), log);
  }

  @Test
  public void releaseInsideViewBoundsIsForwarded() {
    map.addLocalMouseListener(new Recorder("r"));

    map.mouseReleased(release(499, 399));

    assertEquals(List.of("r:released"), log);
  }

  @Test
  public void releaseOutsideViewBoundsIsNotForwarded() {
    map.addLocalMouseListener(new Recorder("r"));
    final Recorder pushed = new Recorder("pushed");

    map.mouseReleased(release(500, 10));
    map.mouseReleased(release(10, 400));
    map.mouseReleased(release(-1, 10));
    map.pushMouseListener(pushed);
    map.mouseReleased(release(600, 10));

    assertTrue(log.isEmpty(), log.toString());
  }

  /**
   * Characterises current behaviour: the gate tests the component point
   * against the view bounds after adding the view origin, and the release
   * still marks this map active (Map.java:2009-2011, 2024).
   */
  @Test
  public void releaseOutsideViewBoundsStillSetsActiveMap() {
    map.mouseReleased(release(900, 900));

    assertSame(map, Map.activeMap);
  }

  /**
   * Characterises current behaviour: the release gate uses the zoom-free
   * component point, so a zoomed map forwards by component size, not map size
   * (Map.java:2009-2011).
   */
  @Test
  public void releaseGateUsesComponentPointWhenZoomed() {
    final Zoomer zoomer = mock(Zoomer.class);
    when(zoomer.getZoomFactor()).thenReturn(0.5);
    map.setZoomer(zoomer);
    final Recorder r = new Recorder("r");
    map.addLocalMouseListener(r);

    map.mouseReleased(release(450, 350));

    assertEquals(List.of("r:released"), log);
    assertEquals(new Point(900, 700), r.events.get(0).getPoint());
  }

  @Test
  public void motionEventsAreNotForwarded() {
    map.addLocalMouseListener(new Recorder("local"));
    map.pushMouseListener(new Recorder("pushed"));

    map.mouseMoved(event(MouseEvent.MOUSE_MOVED, 10, 10, 0, 0, false, MouseEvent.NOBUTTON));
    map.mouseDragged(event(MouseEvent.MOUSE_DRAGGED, 100, 100, InputEvent.BUTTON3_DOWN_MASK, 0, false,
      MouseEvent.NOBUTTON));

    assertTrue(log.isEmpty(), log.toString());
  }

  @Test
  public void pressSetsActiveMap() {
    map.mousePressed(press(5, 5));

    assertSame(map, Map.activeMap);
  }

  @Test
  public void pressRemovesPreviousActiveMapPiecesFromKeyBuffer() {
    final Map other = new Map();
    final GamePiece onOther = mock(GamePiece.class);
    when(onOther.getMap()).thenReturn(other);
    final GamePiece onThis = mock(GamePiece.class);
    when(onThis.getMap()).thenReturn(map);
    final GamePiece onNone = mock(GamePiece.class);
    KeyBuffer.getBuffer().add(onOther);
    KeyBuffer.getBuffer().add(onThis);
    KeyBuffer.getBuffer().add(onNone);
    Map.activeMap = other;

    map.mousePressed(press(5, 5));

    assertFalse(KeyBuffer.getBuffer().contains(onOther));
    assertTrue(KeyBuffer.getBuffer().contains(onThis));
    assertTrue(KeyBuffer.getBuffer().contains(onNone));
    assertSame(map, Map.activeMap);
  }

  @Test
  public void pressOnAlreadyActiveMapKeepsKeyBuffer() {
    final GamePiece onThis = mock(GamePiece.class);
    when(onThis.getMap()).thenReturn(map);
    KeyBuffer.getBuffer().add(onThis);
    Map.activeMap = map;

    map.mousePressed(press(5, 5));

    assertTrue(KeyBuffer.getBuffer().contains(onThis));
  }

  /**
   * Characterises current behaviour: with no active map, the clearing loop
   * compares {@code p.getMap() == null} and so removes selected pieces that
   * are on no map (Map.java:1966-1977, comparison at 1973).
   */
  @Test
  public void pressWithNoActiveMapRemovesPiecesOnNoMap() {
    final GamePiece onNone = mock(GamePiece.class);
    final GamePiece onThis = mock(GamePiece.class);
    when(onThis.getMap()).thenReturn(map);
    KeyBuffer.getBuffer().add(onNone);
    KeyBuffer.getBuffer().add(onThis);

    map.mousePressed(press(5, 5));

    assertFalse(KeyBuffer.getBuffer().contains(onNone));
    assertTrue(KeyBuffer.getBuffer().contains(onThis));
  }

  @Test
  public void pressRunsActiveMapHandoffBeforeListeners() {
    final List<Map> seen = new ArrayList<>();
    map.addLocalMouseListener(new Recorder("r") {
      @Override
      public void mousePressed(MouseEvent e) {
        seen.add(Map.activeMap);
      }
    });

    map.mousePressed(press(5, 5));

    assertEquals(List.of(map), seen);
  }
}
