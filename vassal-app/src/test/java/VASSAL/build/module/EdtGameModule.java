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

import VASSAL.build.GameModule;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import javax.swing.SwingUtilities;

/**
 * Makes a test's mock {@link GameModule} visible on the Swing event thread.
 *
 * <p>{@code Mockito.mockStatic(GameModule.class)} applies only on the thread
 * that created it. Resizing a map view or its viewport queues component
 * events; on the event thread the viewport change listener calls
 * {@code Map.updateCenter}, which reads {@code GameModule.getGameModule()}
 * (Map.java:3298, 3900) and, without this helper, gets null and throws. This
 * helper puts the mock into the private singleton field for the length of a
 * test and drains the event queue, so no queued listener runs during a test
 * body or after the mock is gone.</p>
 *
 * <p>Use: {@link #install} in {@code @BeforeEach} before building the map,
 * {@link #drain} at the end of {@code @BeforeEach}, and {@link #uninstall} in
 * {@code @AfterEach} before closing the static mocks.</p>
 */
public final class EdtGameModule {

  private static GameModule saved;

  private EdtGameModule() {
  }

  private static Field field() throws ReflectiveOperationException {
    final Field f = GameModule.class.getDeclaredField("theModule");
    f.setAccessible(true);
    return f;
  }

  /**
   * Sets the singleton field to {@code gm}, remembering its old value.
   * @param gm the test's GameModule mock
   */
  public static void install(GameModule gm) {
    try {
      final Field f = field();
      saved = (GameModule) f.get(null);
      f.set(null, gm);
    }
    catch (ReflectiveOperationException e) {
      throw new IllegalStateException(e);
    }
  }

  /** Runs every event already queued on the Swing event thread. */
  public static void drain() {
    try {
      SwingUtilities.invokeAndWait(() -> { });
    }
    catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
    catch (InvocationTargetException e) {
      throw new IllegalStateException(e);
    }
  }

  /** Drains the event queue, then restores the old singleton value. */
  public static void uninstall() {
    drain();
    try {
      field().set(null, saved);
      saved = null;
    }
    catch (ReflectiveOperationException e) {
      throw new IllegalStateException(e);
    }
  }
}
