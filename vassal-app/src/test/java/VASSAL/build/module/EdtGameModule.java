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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.swing.SwingUtilities;

/**
 * Makes a test's mock {@link GameModule} visible on the Swing event thread,
 * and keeps queued Swing work out of the test body.
 *
 * <p>{@code Mockito.mockStatic(GameModule.class)} applies only on the thread
 * that created it. Resizing a map view or its viewport queues component
 * events; on the event thread the viewport change listener calls
 * {@code Map.updateCenter}, which reads {@code GameModule.getGameModule()}
 * (Map.java:3298, 3900) and, without this helper, gets null and throws. Queued
 * layout passes can also change the viewport geometry while a test runs, which
 * made a ZoomerTest assertion flaky.</p>
 *
 * <p>So {@link #install} puts the mock into the private singleton field,
 * {@link #drainAndHold} runs the events already queued and then parks the
 * event thread until {@link #uninstall}, which releases it, runs what queued
 * up meanwhile, and restores the field. The park ends by itself after
 * {@link #HOLD_SECONDS}, so a test that needs the event thread is slowed down,
 * not hung.</p>
 *
 * <p>Use: {@link #install} in {@code @BeforeEach} before building the map,
 * {@link #drainAndHold} at the end of {@code @BeforeEach}, and
 * {@link #uninstall} first in {@code @AfterEach}, with the static mocks closed
 * in a {@code finally}.</p>
 */
public final class EdtGameModule {

  /** Longest time the event thread stays parked. */
  public static final int HOLD_SECONDS = 10;

  private static GameModule saved;
  private static boolean installed;
  private static CountDownLatch release;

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
      installed = true;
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

  /**
   * Runs the events already queued, then parks the event thread until
   * {@link #uninstall} or {@link #HOLD_SECONDS}, whichever comes first.
   * @throws IllegalStateException if the event thread is already held, or if
   *     the hold does not start in time, so no test runs unprotected
   */
  public static void drainAndHold() {
    if (release != null) {
      throw new IllegalStateException("already held: call uninstall() first");
    }
    drain();
    final CountDownLatch parked = new CountDownLatch(1);
    final CountDownLatch latch = new CountDownLatch(1);
    release = latch;
    SwingUtilities.invokeLater(() -> {
      parked.countDown();
      try {
        latch.await(HOLD_SECONDS, TimeUnit.SECONDS);
      }
      catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    });
    try {
      if (!parked.await(HOLD_SECONDS, TimeUnit.SECONDS)) {
        throw new IllegalStateException("the event thread did not park within " + HOLD_SECONDS + " s");
      }
    }
    catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }

  /**
   * Releases the event thread, runs what queued up during the test, then
   * restores the old singleton value. Does nothing to the field if
   * {@link #install} did not run.
   */
  public static void uninstall() {
    if (release != null) {
      release.countDown();
      release = null;
    }
    try {
      drain();
    }
    finally {
      if (installed) {
        try {
          field().set(null, saved);
        }
        catch (ReflectiveOperationException e) {
          throw new IllegalStateException(e);
        }
        finally {
          saved = null;
          installed = false;
        }
      }
    }
  }
}
