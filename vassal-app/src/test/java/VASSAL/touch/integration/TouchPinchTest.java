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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import VASSAL.build.module.map.Zoomer;

import java.awt.Point;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * DESIGN.md §6, row Pinch, and DECISIONS "Pinch keeps the map point under the fingers".
 *
 * <p>Every pinch starts with fingers at (20, 30) and (80, 30); the second moves to (110, 30), so Pinch(BEGIN) has its
 * centroid at (65, 30), off the view centre (100, 50), and a span of 90, the reference of later scales
 * (DECISIONS "Gesture recognizer details", 2). Zoom values are compared within the Zoomer's snap distance.</p>
 */
public class TouchPinchTest {

  private static final double SNAP = 0.0051;

  private final IntegrationHarness h = new IntegrationHarness();
  private IntegrationHarness.TestMap t;
  private CountingZoomer zoomer;

  private static final class CountingZoomer extends Zoomer {
    int calls;

    @Override
    public void setZoomFactor(double z) {
      ++calls;
      super.setZoomFactor(z);
    }
  }

  @BeforeEach
  public void setUp() {
    h.open();
    t = h.newMap(0, 0);
  }

  @AfterEach
  public void tearDown() {
    h.close();
  }

  private void start(double zoom, int viewX, int viewY) {
    zoomer = new CountingZoomer();
    zoomer.addTo(t.map);
    h.holdEventThread();
    zoomer.setZoomFactor(zoom);
    t.viewport.setViewPosition(new Point(viewX, viewY));
    zoomer.calls = 0;
    h.support(t);
  }

  private void beginPinch() {
    h.source.down(1, 20, 30, false, 0);
    h.source.down(2, 80, 30, false, 10);
    h.source.move(2, 110, 30, 20);
  }

  /** The map point (mx, my) is at viewport position (vx, vy), within the rounding bound zoom / 2 + 1. */
  private void assertUnderFingers(double mx, double my, double vx, double vy) {
    final double z = zoomer.getZoomFactor();
    final double bound = z / 2 + 1;
    final Point p = t.viewPosition();
    assertEquals(vx, mx * z - p.x, bound, "x, view position " + p);
    assertEquals(vy, my * z - p.y, bound, "y, view position " + p);
  }

  /** The map point under the centroid stays there over several steps, off the view centre. */
  @Test
  public void pinchKeepsTheMapPointUnderTheFingers() {
    start(1.0, 200, 150);
    beginPinch();

    // span 135, centroid (42.5, 30)
    h.source.move(1, -25, 30, 30);
    assertEquals(1.5, zoomer.getZoomFactor(), SNAP);
    assertUnderFingers(265, 180, 42.5, 30);

    // span 180, centroid (65, 30)
    h.source.move(2, 155, 30, 40);
    assertEquals(2.0, zoomer.getZoomFactor(), SNAP);
    assertUnderFingers(265, 180, 65, 30);

    // centroid moves to (85, 50) with the same span
    h.source.move(1, -5, 50, 50);
    h.source.move(2, 175, 50, 60);
    assertEquals(2.0, zoomer.getZoomFactor(), SNAP);
    assertUnderFingers(265, 180, 85, 50);
  }

  /** DESIGN.md §6, row Pinch: the zoom is the zoom at BEGIN times the scale. */
  @Test
  public void pinchMultipliesTheStartZoom() {
    start(2.0, 400, 300);
    beginPinch();

    h.source.move(1, -25, 30, 30);

    assertEquals(3.0, zoomer.getZoomFactor(), SNAP);
    assertUnderFingers(232.5, 165, 42.5, 30);
  }

  /** Many small steps end where one step would: the rounding does not add up. */
  @Test
  public void pinchRoundingDoesNotAddUp() {
    start(1.0, 201, 151);
    beginPinch();

    for (int i = 1; i <= 45; ++i) {
      h.source.move(1, 20 - i, 30, 20 + 2 * i);
      h.source.move(2, 110 + i, 30, 21 + 2 * i);
    }

    assertEquals(2.0, zoomer.getZoomFactor(), SNAP);
    assertUnderFingers(266, 181, 65, 30);
  }

  /** Near the origin the scroll is clamped to the map. */
  @Test
  public void pinchOutAtTheOriginIsClamped() {
    start(1.0, 0, 0);
    beginPinch();

    // span 45
    h.source.move(2, 65, 30, 30);

    assertEquals(0.5, zoomer.getZoomFactor(), SNAP);
    assertEquals(new Point(0, 0), t.viewPosition());
  }

  /** At the far edge the scroll is clamped to the map (500 by 400 at zoom 0.5). */
  @Test
  public void pinchOutAtTheFarEdgeIsClamped() {
    start(1.0, 800, 700);
    beginPinch();

    h.source.move(2, 65, 30, 30);

    assertEquals(0.5, zoomer.getZoomFactor(), SNAP);
    assertEquals(new Point(300, 300), t.viewPosition());
  }

  /** DESIGN.md §6, row Pinch: coalesced to one change per turn of the event thread. */
  @Test
  public void severalUpdatesInOneTurnZoomOnce() {
    start(1.0, 200, 150);
    beginPinch();
    zoomer.calls = 0;
    h.hold = true;
    h.source.move(1, 5, 30, 30);
    h.source.move(1, -25, 30, 40);
    h.source.move(2, 155, 30, 50);

    h.runNext();
    h.runNext();
    h.runNext();

    assertEquals(1, h.queue.size(), "one queued zoom step");
    assertEquals(0, zoomer.calls);
    h.flush();
    assertEquals(1, zoomer.calls);
    assertEquals(2.0, zoomer.getZoomFactor(), SNAP);
    assertUnderFingers(265, 180, 65, 30);
  }

  /** DECISIONS "Bridge rules", 12: a CANCEL drops a zoom step that is still pending. */
  @Test
  public void cancelDropsAPendingZoomStep() {
    start(1.0, 200, 150);
    beginPinch();
    h.source.move(1, -25, 30, 30);
    final Point applied = t.viewPosition();
    zoomer.calls = 0;
    h.hold = true;
    h.source.move(2, 155, 30, 40);
    h.source.cancel(50);
    h.flush();

    assertEquals(0, zoomer.calls);
    assertEquals(1.5, zoomer.getZoomFactor(), SNAP);
    assertEquals(applied, t.viewPosition());
  }

  /** DESIGN.md §6, row Pinch: does nothing if the map has no Zoomer. */
  @Test
  public void pinchWithoutAZoomerDoesNothing() {
    h.holdEventThread();
    t.viewport.setViewPosition(new Point(200, 150));
    h.support(t);
    assertNull(t.map.getZoomer());

    beginPinch();
    h.source.move(2, 200, 30, 30);

    assertEquals(new Point(200, 150), t.viewPosition());
    assertEquals(1.0, t.map.getZoom());
    assertTrue(t.synthetic.isEmpty());
  }

  /** DECISIONS "Bridge rules", 11: the zoom stops at 8.0. */
  @Test
  public void pinchStopsAtTheUpperLimit() {
    start(1.0, 200, 150);
    beginPinch();

    // span 900, scale 10
    h.source.move(2, 920, 30, 30);

    assertEquals(8.0, zoomer.getZoomFactor(), SNAP);
  }

  /** DECISIONS "Bridge rules", 11: the zoom stops at 0.05. */
  @Test
  public void pinchStopsAtTheLowerLimit() {
    start(1.0, 200, 150);
    beginPinch();

    // span 1, scale 1/90
    h.source.move(2, 21, 30, 30);

    assertEquals(0.05, zoomer.getZoomFactor(), SNAP);
  }

  /** DECISIONS "Bridge rules", 11: a zoom at BEGIN above 8.0 is the upper limit. */
  @Test
  public void zoomAboveTheLimitAtBeginIsKeptAsTheLimit() {
    start(10.0, 200, 150);
    beginPinch();

    h.source.move(2, 155, 30, 30);
    assertEquals(10.0, zoomer.getZoomFactor(), SNAP);

    // span 81, scale 0.9
    h.source.move(2, 101, 30, 40);
    assertEquals(9.0, zoomer.getZoomFactor(), SNAP);
  }

  /** DECISIONS "Bridge rules", 14: Pinch(END) applies its last scale. */
  @Test
  public void pinchEndAppliesTheLastScale() {
    start(1.0, 200, 150);
    beginPinch();

    // the lift is at span 135, with no MOVE before it
    h.source.up(1, -25, 30, 30);

    assertEquals(1.5, zoomer.getZoomFactor(), SNAP);
  }

  /**
   * DECISIONS "Bridge rules", 14: a step pending at END is carried out, also if the next pinch begins before the event
   * thread gets to it. The next pinch goes on from its result.
   */
  @Test
  public void nextPinchStartsFromAPendingStep() {
    start(1.0, 200, 150);
    beginPinch();
    h.hold = true;
    h.source.move(1, -25, 30, 30);
    h.source.up(1, -25, 30, 40);
    h.source.up(2, 110, 30, 50);
    // span 90 at BEGIN, then 180
    h.source.down(1, 20, 30, false, 1000);
    h.source.down(2, 80, 30, false, 1010);
    h.source.move(2, 110, 30, 1020);
    h.source.move(2, 200, 30, 1030);
    h.flush();

    assertEquals(3.0, zoomer.getZoomFactor(), SNAP);
  }
}
