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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
import VASSAL.preferences.Prefs;
import VASSAL.tools.imageop.ImageOp;
import VASSAL.tools.imageop.Op;

import java.awt.Container;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.image.BufferedImage;
import javax.swing.JViewport;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

/**
 * Characterises {@link Zoomer#setZoomFactor}/{@link Zoomer#getZoomFactor},
 * {@link Map#getZoom()} with and without a Zoomer, and
 * {@link Map#centerAt(Point, int, int)} on a headless {@code new Map()}, whose
 * constructor runs {@code setUpView()} (TEST_BASELINE gap 5, area G).
 *
 * <p>Pinch calls {@code setZoomFactor} then {@code centerAt} (DESIGN.md §6).
 * The wheel listeners are left out (DESIGN.md §10). The Prefs mock answers
 * every key, which covers the scroll preferences {@code setUpView} and
 * {@code scrollAtEdge} read. The map has no board; its size is its edge
 * buffer, 1000 by 800 at zoom 1. The viewport and its ancestors are given a
 * 200 by 100 size by hand, as no layout runs headless.</p>
 *
 * <p>The resizes queue Swing work (component events whose viewport listener
 * runs {@code Map.updateCenter}, and layout passes) on the event thread.
 * {@link EdtGameModule} makes the mock visible there, runs that work after
 * set-up, and parks the event thread for the test body, so no queued layout
 * changes the viewport while a test measures it. Without the park,
 * {@code centerAtUsesZoomedComponentPoint} failed once in a full suite run
 * (y 725 instead of 750).</p>
 */
public class ZoomerTest {

  private MockedStatic<GameModule> staticGm;
  private MockedStatic<GlobalOptions> staticGo;
  private MockedStatic<Op> staticOp;
  private Map map;
  private JViewport viewport;
  private boolean suppressAutoCenter;

  @BeforeEach
  public void setUp() {
    // Zoomer's buttons load their icons by name; there is no module archive.
    final ImageOp icon = Op.load(new BufferedImage(2, 2, BufferedImage.TYPE_4BYTE_ABGR));
    staticOp = Mockito.mockStatic(Op.class);
    staticOp.when(() -> Op.load(any(String.class))).thenReturn(icon);

    staticGo = Mockito.mockStatic(GlobalOptions.class);
    staticGo.when(GlobalOptions::getInstance).thenReturn(mock(GlobalOptions.class));

    final GameModule gm = mock(GameModule.class);
    when(gm.getGameState()).thenReturn(mock(GameState.class));
    when(gm.getIndexManager()).thenReturn(mock(IndexManager.class));
    final Prefs prefs = mock(Prefs.class);
    when(prefs.getValue(anyString())).thenReturn(1);
    when(gm.getPrefs()).thenReturn(prefs);
    // GameModule keeps this flag; Zoomer sets it and Map.updateCenter reads it.
    doAnswer(i -> {
      suppressAutoCenter = i.getArgument(0);
      return null;
    }).when(gm).setSuppressAutoCenterUpdate(anyBoolean());
    when(gm.isSuppressAutoCenterUpdate()).thenAnswer(i -> suppressAutoCenter);
    staticGm = Mockito.mockStatic(GameModule.class);
    staticGm.when(GameModule::getGameModule).thenReturn(gm);
    EdtGameModule.install(gm);

    map = new Map();
    map.setAttribute(Map.EDGE_WIDTH, "1000");
    map.setAttribute(Map.EDGE_HEIGHT, "800");
    map.getView().setSize(map.getPreferredSize());
    viewport = (JViewport) map.getView().getParent();
    // The visible rectangle is clipped by every ancestor, so size them all.
    for (Container c = viewport; c != null; c = c.getParent()) {
      c.setSize(200, 100);
    }
    EdtGameModule.drainAndHold();
  }

  @AfterEach
  public void tearDown() {
    try {
      EdtGameModule.uninstall();
    }
    finally {
      staticOp.close();
      staticGm.close();
      staticGo.close();
    }
  }

  private Zoomer addZoomer() {
    final Zoomer z = new Zoomer();
    z.addTo(map);
    return z;
  }

  @Test
  public void mapWithoutZoomerHasZoomOne() {
    assertNull(map.getZoomer());
    assertEquals(1.0, map.getZoom());
  }

  @Test
  public void newZoomerStartsAtFactorOne() {
    assertEquals(1.0, new Zoomer().getZoomFactor());
  }

  @Test
  public void addToMakesMapReportZoomerFactor() {
    final Zoomer z = addZoomer();

    assertSame(z, map.getZoomer());
    assertEquals(1.0, map.getZoom());
    z.setZoomFactor(0.5);
    assertEquals(0.5, map.getZoom());
  }

  @Test
  public void setZoomFactorStoresCustomFactor() {
    final Zoomer z = addZoomer();

    z.setZoomFactor(1.37);

    assertEquals(1.37, z.getZoomFactor());
    assertEquals(1.37, map.getZoom());
  }

  /**
   * Characterises current behaviour: a factor within 0.005 of a predefined
   * level snaps to that level (MM/Zoomer.java:166-177). A slow pinch that
   * starts at 1.0 does not leave 1.0 until the factor differs by 0.005.
   */
  @Test
  public void setZoomFactorSnapsToNearbyLevel() {
    final Zoomer z = addZoomer();

    z.setZoomFactor(1.004);
    assertEquals(1.0, z.getZoomFactor());

    z.setZoomFactor(1.006);
    assertEquals(1.006, z.getZoomFactor());
  }

  @Test
  public void setZoomFactorResizesView() {
    final Zoomer z = addZoomer();

    z.setZoomFactor(2.0);

    assertEquals(new Dimension(2000, 1600), map.getView().getSize());
  }

  @Test
  public void centerAtScrollsViewportToCentreThePoint() {
    map.centerAt(new Point(500, 400));

    assertEquals(new Point(400, 350), viewport.getViewPosition());
    assertEquals(new Point(500, 400), map.getPreferredCenter());
  }

  /**
   * Characterises current behaviour: when centerAt is clamped at the map
   * edge, the viewport change listener replaces the requested preferred
   * centre with the actual view centre (Map.java:3297-3300, 3900).
   */
  @Test
  public void centerAtClampedAtFarEdgeMovesPreferredCenterToActualCentre() {
    map.centerAt(new Point(990, 790));

    assertEquals(new Point(800, 700), viewport.getViewPosition());
    assertEquals(new Point(900, 750), map.getPreferredCenter());
  }

  /**
   * Characterises current behaviour: setZoomFactor turns the auto-centre
   * update off and nothing in Zoomer turns it on again (MM/Zoomer.java:630),
   * so after a zoom a clamped centerAt keeps the requested preferred centre.
   * Only the scroll-pane wheel handlers clear the flag (TEST_BASELINE area G).
   */
  @Test
  public void afterSetZoomFactorClampedCenterAtKeepsRequestedCentre() {
    final Zoomer z = addZoomer();
    z.setZoomFactor(1.0);

    map.centerAt(new Point(990, 790));

    assertTrue(suppressAutoCenter);
    assertEquals(new Point(800, 700), viewport.getViewPosition());
    assertEquals(new Point(990, 790), map.getPreferredCenter());
  }

  @Test
  public void centerAtNearOriginScrollsToOrigin() {
    viewport.setViewPosition(new Point(300, 300));

    map.centerAt(new Point(10, 10));

    assertEquals(new Point(0, 0), viewport.getViewPosition());
  }

  /**
   * Characterises current behaviour: with a tolerance, centerAt shrinks the
   * target rectangle and only scrolls if that smaller rectangle is not
   * already visible (Map.java:3325-3342).
   */
  @Test
  public void centerAtWithinToleranceDoesNotScroll() {
    map.centerAt(new Point(500, 400));

    map.centerAt(new Point(520, 410), 100, 50);
    assertEquals(new Point(400, 350), viewport.getViewPosition());

    map.centerAt(new Point(520, 410), 0, 0);
    assertEquals(new Point(420, 360), viewport.getViewPosition());
  }

  @Test
  public void centerAtUsesZoomedComponentPoint() {
    final Zoomer z = addZoomer();
    z.setZoomFactor(2.0);

    map.centerAt(new Point(500, 400));

    assertEquals(new Point(900, 750), viewport.getViewPosition());
  }

  @Test
  public void setZoomFactorKeepsPreferredCenter() {
    final Zoomer z = addZoomer();
    map.centerAt(new Point(300, 200));

    z.setZoomFactor(2.0);

    assertEquals(new Point(300, 200), map.getPreferredCenter());
    assertEquals(new Point(500, 350), viewport.getViewPosition());
  }
}
