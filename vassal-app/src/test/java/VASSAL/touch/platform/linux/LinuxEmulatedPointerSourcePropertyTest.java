/*
 *
 * Copyright (c) 2027 by The VASSAL Development Team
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

package VASSAL.touch.platform.linux;

import static VASSAL.touch.platform.linux.FakeAwt.dragContext;
import static VASSAL.touch.platform.linux.FakeAwt.paneIn;
import static VASSAL.touch.platform.linux.FakeAwt.window;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Window;
import java.awt.dnd.DragSourceContext;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;

import VASSAL.touch.api.TouchEvent;
import VASSAL.touch.api.TouchPoint;

import org.junit.jupiter.api.Test;

/**
 * Seeded random sessions against Linux Tier 1. Whatever arrives, each sink's events stay valid (DESIGN.md §3, TouchEvent;
 * §5.2: one finger, id 0, pointerEmulated; DECISIONS.md "Tier 1 listens through the toolkit", items 2 to 4 and 7).
 *
 * <p>Preconditions: no sink throws, and all calls are on one thread, which stands for the event thread. The sessions stop and
 * start the source again; the spec does not say that a stopped source may be started again.</p>
 */
public class LinuxEmulatedPointerSourcePropertyTest {

  private static final int SEEDS = 300;
  private static final int STEPS = 200;

  /** What one attach receives. */
  private final class Sink implements Consumer<TouchEvent> {
    private final int window;
    private boolean fingerDown;

    Sink(int window) {
      this.window = window;
    }

    @Override
    public void accept(TouchEvent e) {
      final String at = context + " window " + window + " got " + e;

      // attached, or in the call that detaches it, which may send only a CANCEL
      if (this == leaving) {
        assertEquals(TouchEvent.Type.CANCEL, e.type(), at);
      }
      else {
        assertTrue(attached[window] == this, () -> "event for a window that is not attached: " + at);
      }

      assertEquals(1, e.points().size(), at);
      final TouchPoint p = e.points().get(0);
      assertEquals(0, p.id(), at);
      assertTrue(p.pointerEmulated(), at);

      if (e.type() == TouchEvent.Type.DOWN) {
        assertFalse(fingerDown, () -> "second DOWN: " + at);
        assertEquals(0, fingersDown, () -> "a finger is down elsewhere: " + at);
        assertEquals(mouseWindow, window, () -> "DOWN in another window than the event's: " + at);
        fingerDown = true;
        ++fingersDown;
      }
      else {
        assertTrue(fingerDown, () -> "no finger down: " + at);
        if (e.type() != TouchEvent.Type.CANCEL) {
          assertEquals(mouseWindow, window, () -> "not the event's window: " + at);
        }
        if (e.type() != TouchEvent.Type.MOVE) {
          fingerDown = false;
          --fingersDown;
        }
      }
      seen.add(e.type());
    }
  }

  /** Windows 0 and 1 are attached at times; window 2 never is. */
  private static final int WINDOWS = 3;

  private final Set<TouchEvent.Type> seen = EnumSet.noneOf(TouchEvent.Type.class);
  private final Sink[] attached = new Sink[WINDOWS];
  private Sink leaving;
  private int fingersDown;
  /** The window of the mouse event being dispatched, or -1. */
  private int mouseWindow = -1;
  private String context;

  /** DESIGN.md §3 and §5.2, DECISIONS Tier 1 entry: valid events for any order of input. */
  @Test
  public void randomSessionsGiveValidEvents() {
    final Window[] windows = { window(), window(), window() };
    final Component[][] targets = new Component[WINDOWS][];
    for (int w = 0; w < WINDOWS; ++w) {
      targets[w] = new Component[] { windows[w], paneIn(windows[w]) };
    }

    for (int seed = 0; seed < SEEDS; ++seed) {
      session(seed, windows, targets);
    }

    // not vacuous
    assertEquals(EnumSet.allOf(TouchEvent.Type.class), seen);
  }

  private void session(int seed, Window[] windows, Component[][] targets) {
    final Random random = new Random(seed);
    final FakeAwt awt = new FakeAwt();
    final LinuxEmulatedPointerSource source = new LinuxEmulatedPointerSource(awt);
    final List<String> failures = new ArrayList<>();
    final List<DragSourceContext> drags = new ArrayList<>(List.of(dragContext()));
    fingersDown = 0;
    leaving = null;
    for (int w = 0; w < WINDOWS; ++w) {
      attached[w] = null;
    }
    context = "seed " + seed;
    source.start(a -> failures.add(a.toString()));
    boolean started = true;

    for (int step = 0; step < STEPS; ++step) {
      context = "seed " + seed + " step " + step;
      awt.now += 1 + random.nextInt(1_000_000);
      final int choice = random.nextInt(100);
      final int w = random.nextInt(2);

      if (choice < 70) {
        mouseWindow = random.nextInt(8) == 0 ? 2 : w;
        mouse(awt, random, targets[mouseWindow][random.nextInt(2)]);
        mouseWindow = -1;
      }
      else if (choice < 80) {
        if (random.nextInt(4) == 0) {
          drags.add(dragContext());
        }
        // mostly the latest drag, sometimes a late notification of an older one
        final DragSourceContext dsc = drags.get(random.nextInt(4) == 0 ? random.nextInt(drags.size()) : drags.size() - 1);
        if (random.nextBoolean()) {
          awt.dragMouseMoved(dsc);
        }
        else {
          awt.dragDropEnd(dsc);
        }
      }
      else if (choice < 90) {
        if (started) {
          final Sink old = attached[w];
          final Sink fresh = new Sink(w);
          leaving = old;
          attached[w] = fresh;
          source.attach(windows[w], fresh);
          assertGone(old);
        }
      }
      else if (choice < 96) {
        final Sink old = attached[w];
        leaving = old;
        source.detach(windows[w]);
        assertGone(old);
        attached[w] = null;
      }
      else if (started) {
        // stop may cancel only the sink that has the finger, whichever that is
        for (final Sink s : attached) {
          if (s != null && s.fingerDown) {
            leaving = s;
          }
        }
        final Sink old = leaving;
        source.stop();
        assertGone(old);
        attached[0] = null;
        attached[1] = null;
        started = false;
      }
      else {
        source.start(a -> failures.add(a.toString()));
        started = true;
      }
    }

    for (final MouseEvent e : awt.dispatched) {
      assertFalse(e.isConsumed(), () -> "seed " + seed + " consumed " + e.paramString());
    }
    assertTrue(failures.isEmpty(), () -> "seed " + seed + " onFailure " + failures);
  }

  /** A sink that was detached has no finger left. */
  private void assertGone(Sink old) {
    if (old != null) {
      assertFalse(old.fingerDown, () -> context + ": detached without a CANCEL, window " + old.window);
    }
    leaving = null;
  }

  private static void mouse(FakeAwt awt, Random random, Component c) {
    final int x = random.nextInt(800) - 100;
    final int y = random.nextInt(600) - 100;
    final int[] buttons = { MouseEvent.BUTTON1, MouseEvent.BUTTON2, MouseEvent.BUTTON3 };
    final int[] masks = { InputEvent.BUTTON1_DOWN_MASK, InputEvent.BUTTON2_DOWN_MASK, InputEvent.BUTTON3_DOWN_MASK };
    final int b = random.nextInt(2) == 0 ? 0 : random.nextInt(3);

    switch (random.nextInt(12)) {
    case 0:
    case 1:
    case 2:
      awt.send(c, MouseEvent.MOUSE_PRESSED, masks[b], buttons[b], x, y);
      break;
    case 3:
    case 4:
      awt.send(c, MouseEvent.MOUSE_RELEASED, 0, buttons[b], x, y);
      break;
    case 5:
    case 6:
      awt.send(c, MouseEvent.MOUSE_DRAGGED, masks[b], MouseEvent.NOBUTTON, x, y);
      break;
    case 7:
      awt.send(c, MouseEvent.MOUSE_MOVED, 0, MouseEvent.NOBUTTON, x, y);
      break;
    case 8:
      awt.send(c, MouseEvent.MOUSE_CLICKED, 0, buttons[b], x, y);
      break;
    case 9:
      awt.send(c, MouseEvent.MOUSE_ENTERED, 0, MouseEvent.NOBUTTON, x, y);
      break;
    case 10:
      awt.send(c, MouseEvent.MOUSE_EXITED, 0, MouseEvent.NOBUTTON, x, y);
      break;
    default:
      awt.wheel(c, x, y);
      break;
    }
  }
}
