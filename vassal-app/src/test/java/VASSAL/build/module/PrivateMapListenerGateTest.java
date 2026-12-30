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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import VASSAL.build.GameModule;
import VASSAL.build.module.index.IndexManager;
import VASSAL.preferences.Prefs;

import java.awt.event.MouseAdapter;
import java.awt.event.MouseListener;
import java.awt.event.MouseMotionListener;
import java.util.Arrays;
import javax.swing.JComponent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

/**
 * Characterises the listener gating of {@link PrivateMap.View} on a private
 * map that is not set up (DESIGN.md §9, N9; TEST_BASELINE "Unverified items",
 * {@code PrivateMap.View}). Touch registers on a map only through
 * {@code Map.addLocalMouseListener} and the view's {@code add*Listener}
 * methods (DESIGN.md §6), so it inherits this gate.
 */
public class PrivateMapListenerGateTest {

  private MockedStatic<GameModule> staticGm;
  private MockedStatic<GlobalOptions> staticGo;

  @BeforeEach
  public void setUp() {
    staticGo = Mockito.mockStatic(GlobalOptions.class);
    staticGo.when(GlobalOptions::getInstance).thenReturn(mock(GlobalOptions.class));

    final GameModule gm = mock(GameModule.class);
    when(gm.getGameState()).thenReturn(mock(GameState.class));
    when(gm.getIndexManager()).thenReturn(mock(IndexManager.class));
    final Prefs prefs = mock(Prefs.class);
    when(prefs.getValue(anyString())).thenReturn(1);
    when(gm.getPrefs()).thenReturn(prefs);
    staticGm = Mockito.mockStatic(GameModule.class);
    staticGm.when(GameModule::getGameModule).thenReturn(gm);
  }

  @AfterEach
  public void tearDown() {
    staticGm.close();
    staticGo.close();
  }

  private static boolean hasMouseListener(JComponent c, Object l) {
    return Arrays.asList(c.getMouseListeners()).contains(l);
  }

  private static boolean hasMotionListener(JComponent c, Object l) {
    return Arrays.asList(c.getMouseMotionListeners()).contains(l);
  }

  @Test
  public void plainMapViewHasMapAsListener() {
    final Map map = new Map();

    assertTrue(hasMouseListener(map.getView(), map));
    assertTrue(hasMotionListener(map.getView(), map));
  }

  @Test
  public void privateMapNotSetUpPassesNoListenerToItsView() {
    final PrivateMap map = new PrivateMap();
    final JComponent view = map.getView();
    final MouseListener later = new MouseAdapter() { };
    view.addMouseListener(later);
    view.addMouseMotionListener((MouseMotionListener) later);

    assertTrue(view instanceof PrivateMap.View);
    assertFalse(hasMouseListener(view, map));
    assertFalse(hasMotionListener(view, map));
    assertFalse(hasMouseListener(view, later));
    assertFalse(hasMotionListener(view, later));
  }

  @Test
  public void enableListenersPassesRecordedListenersToView() {
    final PrivateMap map = new PrivateMap();
    final PrivateMap.View view = (PrivateMap.View) map.getView();
    final MouseListener later = new MouseAdapter() { };
    view.addMouseListener(later);

    view.enableListeners();

    assertTrue(hasMouseListener(view, map));
    assertTrue(hasMotionListener(view, map));
    assertTrue(hasMouseListener(view, later));
  }
}
