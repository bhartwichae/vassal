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
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * A finger that started a piece drag, as Linux Tier 1 reports it: after the drag-and-drop took the mouse over, no release
 * comes, so the source sends CANCEL (DECISIONS.md "Tier 1 listens through the toolkit, and when its finger ends", 4).
 * A later tap at the same place must open no menu.
 */
public class TouchAfterPieceDragTest {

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

  /** Presses and moves. The real release never comes: the drag loop of the window system takes it. */
  private void startPieceDrag(IntegrationHarness.TestMap t, int dx) {
    h.press(t, 50, 40);
    h.source.down(0, 50, 40, true, 0);
    h.source.move(0, 50 + dx, 40, 50);
  }

  /** The moves are inside VASSAL's drag threshold (10), inside the tap slop (20) and beyond both. */
  @ParameterizedTest
  @ValueSource(ints = {5, 15, 40})
  public void tapAfterACancelledPieceDragOpensNoMenu(int dx) {
    final IntegrationHarness.TestMap t = oneMap();

    startPieceDrag(t, dx);
    h.source.cancel(100);
    h.advance(2000);
    h.press(t, 50, 40);
    h.source.down(0, 50, 40, true, 2000);
    h.advance(2050);
    h.release(t, 50, 40, 1);
    h.source.up(0, 50, 40, 2050);
    h.advance(4000);

    assertEquals(1, t.realReleases, "the tap itself reached the map");
    assertTrue(t.synthetic.isEmpty(), "a menu or a double click was sent: " + t.synthetic);
    assertTrue(t.otherSynthetic.isEmpty());
  }

  /** The CANCEL can come after the long-press time, for example if the drag reports only its end. That opens no menu either. */
  @Test
  public void lateCancelOpensNoMenu() {
    final IntegrationHarness.TestMap t = oneMap();

    startPieceDrag(t, 5);
    h.advance(1500);
    h.source.cancel(1500);
    h.advance(2000);
    h.press(t, 50, 40);
    h.source.down(0, 50, 40, true, 2000);
    h.advance(2050);
    h.release(t, 50, 40, 1);
    h.source.up(0, 50, 40, 2050);
    h.advance(4000);

    assertTrue(t.synthetic.isEmpty(), "a menu or a double click was sent: " + t.synthetic);
  }

  /** The control: without the CANCEL, the same tap does open a menu. So the tests above can fail. */
  @Test
  public void withoutTheCancelTheTapOpensAMenu() {
    final IntegrationHarness.TestMap t = oneMap();

    startPieceDrag(t, 5);
    h.advance(2000);
    h.press(t, 50, 40);
    h.source.down(0, 50, 40, true, 2000);
    h.advance(2050);
    h.release(t, 50, 40, 1);
    h.source.up(0, 50, 40, 2050);

    assertEquals(1, t.synthetic.size());
    assertTrue(t.synthetic.get(0).isPopupTrigger());
  }

  /** After the CANCEL, touch is not stuck: a long press opens a menu. */
  @Test
  public void longPressAfterACancelledPieceDragOpensAMenu() {
    final IntegrationHarness.TestMap t = oneMap();

    startPieceDrag(t, 40);
    h.source.cancel(100);
    h.longPress(t, 50, 40, 2000);

    assertEquals(1, t.synthetic.size());
    assertTrue(t.synthetic.get(0).isPopupTrigger());
  }
}
