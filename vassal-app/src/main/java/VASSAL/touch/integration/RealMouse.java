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

import java.awt.event.InputEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/**
 * Follows the real mouse events of one map view.
 *
 * <p>It is added with {@code view.addMouseListener}, so a {@code PrivateMap} keeps its listener gate. The
 * synthetic events of {@link TouchGestureBridge} go to the map, not to the view, so this listener never sees them.</p>
 */
final class RealMouse extends MouseAdapter {

  private static final int ANY_BUTTON =
    InputEvent.BUTTON1_DOWN_MASK | InputEvent.BUTTON2_DOWN_MASK | InputEvent.BUTTON3_DOWN_MASK;

  private final Runnable onPress;
  private boolean buttonDown;
  private int lastReleaseClickCount;

  /** Creates a listener that only keeps the state. */
  RealMouse() {
    this(() -> { });
  }

  /**
   * Creates a listener.
   *
   * @param onPress runs on each real press
   */
  RealMouse(Runnable onPress) {
    this.onPress = onPress;
  }

  @Override
  public void mousePressed(MouseEvent e) {
    buttonDown = true;
    onPress.run();
  }

  @Override
  public void mouseReleased(MouseEvent e) {
    buttonDown = (e.getModifiersEx() & ANY_BUTTON) != 0;
    lastReleaseClickCount = e.getClickCount();
  }

  /**
   * Tells whether a real mouse button is down on the view: a press was seen, and since then no release that
   * left every button up (by {@link MouseEvent#getModifiersEx()}).
   *
   * @return true if a button is down
   */
  boolean isButtonDown() {
    return buttonDown;
  }

  /**
   * Returns the click count of the last real release.
   *
   * @return the click count, 0 if there was no release yet
   */
  int lastReleaseClickCount() {
    return lastReleaseClickCount;
  }
}
