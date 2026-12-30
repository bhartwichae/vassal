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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import VASSAL.build.GameModule;
import VASSAL.build.module.Map;
import VASSAL.counters.BasicPiece;
import VASSAL.counters.GamePiece;
import VASSAL.counters.KeyBuffer;
import VASSAL.counters.PieceFinder;
import VASSAL.counters.Stack;

import java.awt.Component;
import java.awt.Point;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

/**
 * Characterises {@link StackExpander#mouseReleased} on a real {@link Stack}
 * (TEST_BASELINE gap 5, area F). Touch maps a double-tap to a synthetic
 * clickCount=2 main-button release (DESIGN.md §6).
 */
public class StackExpanderTest {

  private MockedStatic<GameModule> staticGm;
  private Map map;
  private Component source;
  private StackExpander se;
  private GamePiece found;
  private BasicPiece bottom;
  private BasicPiece top;
  private Stack stack;

  @BeforeEach
  public void setUp() {
    staticGm = Mockito.mockStatic(GameModule.class);
    staticGm.when(GameModule::getGameModule).thenReturn(mock(GameModule.class));

    map = mock(Map.class);
    when(map.findPiece(any(Point.class), any(PieceFinder.class))).thenAnswer(i -> found);
    source = mock(Component.class);

    se = new StackExpander();
    se.map = map;

    bottom = new BasicPiece();
    top = new BasicPiece();
    stack = new Stack(bottom);
    stack.add(top);
    found = stack;

    KeyBuffer.getBuffer().clear();
  }

  @AfterEach
  public void tearDown() {
    KeyBuffer.getBuffer().clear();
    staticGm.close();
  }

  private MouseEvent release(int clickCount, int button) {
    return new MouseEvent(source, MouseEvent.MOUSE_RELEASED, 1L, 0, 10, 10, 10, 10, clickCount, false, button);
  }

  @Test
  public void doubleClickExpandsStackAndSelectsTopPiece() {
    final BasicPiece other = new BasicPiece();
    KeyBuffer.getBuffer().add(other);
    final MouseEvent e = release(2, MouseEvent.BUTTON1);

    se.mouseReleased(e);

    assertTrue(stack.isExpanded());
    assertEquals(List.of(top), KeyBuffer.getBuffer().asList());
    assertTrue(e.isConsumed());
  }

  @Test
  public void secondDoubleClickCollapsesStack() {
    se.mouseReleased(release(2, MouseEvent.BUTTON1));

    se.mouseReleased(release(2, MouseEvent.BUTTON1));

    assertFalse(stack.isExpanded());
    assertEquals(List.of(top), KeyBuffer.getBuffer().asList());
  }

  @Test
  public void singleClickDoesNothing() {
    final MouseEvent e = release(1, MouseEvent.BUTTON1);

    se.mouseReleased(e);

    assertFalse(stack.isExpanded());
    assertTrue(KeyBuffer.getBuffer().isEmpty());
    assertFalse(e.isConsumed());
  }

  /**
   * Characterises current behaviour: the test is {@code clickCount == 2}, so
   * a third click of a fast triple-click does nothing
   * (MM/StackExpander.java:59).
   */
  @Test
  public void tripleClickDoesNothing() {
    final MouseEvent e = release(3, MouseEvent.BUTTON1);

    se.mouseReleased(e);

    assertFalse(stack.isExpanded());
    assertFalse(e.isConsumed());
  }

  @Test
  public void consumedDoubleClickIsIgnored() {
    final MouseEvent e = release(2, MouseEvent.BUTTON1);
    e.consume();

    se.mouseReleased(e);

    assertFalse(stack.isExpanded());
  }

  @Test
  public void contextButtonDoubleClickIsIgnored() {
    final MouseEvent e = new MouseEvent(source, MouseEvent.MOUSE_RELEASED, 1L, 0, 10, 10, 10, 10, 2, false,
      MouseEvent.BUTTON3);

    se.mouseReleased(e);

    assertFalse(stack.isExpanded());
    assertFalse(e.isConsumed());
  }

  @Test
  public void middleButtonDoubleClickIsIgnored() {
    final MouseEvent e = new MouseEvent(source, MouseEvent.MOUSE_RELEASED, 1L, InputEvent.BUTTON2_DOWN_MASK, 10, 10,
      10, 10, 2, false, MouseEvent.BUTTON2);

    se.mouseReleased(e);

    assertFalse(stack.isExpanded());
  }

  /**
   * Characterises current behaviour: a double-click on a stack with only one
   * visible piece changes nothing but is still consumed
   * (MM/StackExpander.java:62-70).
   */
  @Test
  public void doubleClickOnSingleVisiblePieceStackIsConsumedOnly() {
    stack = new Stack(bottom);
    found = stack;
    final MouseEvent e = release(2, MouseEvent.BUTTON1);

    se.mouseReleased(e);

    assertFalse(stack.isExpanded());
    assertTrue(KeyBuffer.getBuffer().isEmpty());
    assertTrue(e.isConsumed());
  }

  /**
   * Characterises current behaviour: a double-click on empty space is
   * consumed too, so later listeners in the multicaster see it consumed
   * (MM/StackExpander.java:57-70).
   */
  @Test
  public void doubleClickOnEmptySpaceIsConsumed() {
    found = null;
    final MouseEvent e = release(2, MouseEvent.BUTTON1);

    se.mouseReleased(e);

    assertTrue(e.isConsumed());
  }
}
