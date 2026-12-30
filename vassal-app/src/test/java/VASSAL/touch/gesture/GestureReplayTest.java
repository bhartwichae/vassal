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
package VASSAL.touch.gesture;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;

import VASSAL.touch.api.Gesture;
import VASSAL.touch.api.TouchEvent;
import VASSAL.touch.api.TouchPoint;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Replays real finger data from the Phase 1 touch spike through {@link GestureRecognizer} with default thresholds.
 * The fixtures in {@code VASSAL/touch/replay} are XI2 captures turned into events by
 * docs/touch/tools/xi2_to_replay.py; see the 2026-12-30 DECISIONS entry "Replay test of the Phase 1 captures".
 */
public class GestureReplayTest {

  private static final long MS = 1_000_000L;

  static List<Gesture> replay(String name) throws IOException {
    final List<Gesture> out = new ArrayList<>();
    final GestureRecognizer r = new GestureRecognizer(GestureConfig.defaults(), out::add);
    final Map<Integer, TouchPoint> active = new LinkedHashMap<>();
    long last = 0;
    try (InputStream in = GestureReplayTest.class.getResourceAsStream("/VASSAL/touch/replay/" + name + ".csv")) {
      assertNotNull(in, "missing fixture " + name);
      final BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
      String line;
      while ((line = br.readLine()) != null) {
        if (line.isEmpty() || line.startsWith("#")) {
          continue;
        }
        final String[] f = line.split(",");
        last = Long.parseLong(f[0]) * MS;
        final TouchEvent.Type type = TouchEvent.Type.valueOf(f[1]);
        final int id = Integer.parseInt(f[2]);
        final TouchPoint p = new TouchPoint(id, Double.parseDouble(f[3]), Double.parseDouble(f[4]), "1".equals(f[5]));
        active.put(id, p);
        r.onEvent(new TouchEvent(type, id, List.copyOf(active.values()), last));
        if (type == TouchEvent.Type.UP) {
          active.remove(id);
        }
      }
    }
    assertTrue(active.isEmpty(), name + ": fingers still down at the end");
    for (OptionalLong d = r.nextDeadline(); d.isPresent(); d = r.nextDeadline()) {
      r.onTick(Math.max(d.getAsLong(), last));
    }
    return out;
  }

  private static String summary(List<Gesture> gestures) {
    final StringBuilder sb = new StringBuilder();
    String prev = "";
    int n = 0;
    for (final Gesture g : gestures) {
      String s = g.getClass().getSimpleName();
      if (g instanceof Gesture.LongPress x) {
        s += ":" + x.phase();
      }
      else if (g instanceof Gesture.Drag x) {
        s += ":" + x.phase();
      }
      else if (g instanceof Gesture.Pan x) {
        s += ":" + x.phase();
      }
      else if (g instanceof Gesture.Pinch x) {
        s += ":" + x.phase();
      }
      if (s.equals(prev)) {
        n++;
        continue;
      }
      if (n > 1) {
        sb.append('x').append(n);
      }
      sb.append(' ').append(s);
      prev = s;
      n = 1;
    }
    if (n > 1) {
      sb.append('x').append(n);
    }
    return sb.toString().trim();
  }

  private static <T extends Gesture> List<T> only(List<Gesture> gestures, Class<T> type) {
    final List<T> found = new ArrayList<>();
    for (final Gesture g : gestures) {
      if (type.isInstance(g)) {
        found.add(type.cast(g));
      }
    }
    return found;
  }

  @ParameterizedTest
  @ValueSource(strings = {"wayland100", "wayland150", "xorg-100", "xorg150"})
  void step1TapOnEachCrosshairGivesThreeTaps(String config) throws IOException {
    final List<Gesture> out = replay(config + "-g1");
    assertEquals("Tapx3", summary(out));
  }

  @ParameterizedTest
  @ValueSource(strings = {"wayland100", "wayland150", "xorg-100", "xorg150"})
  void step2DoubleTapGivesTapThenDoubleTap(String config) throws IOException {
    final List<Gesture> out = replay(config + "-g2");
    assertEquals("Tap DoubleTap", summary(out));
  }

  @ParameterizedTest
  @ValueSource(strings = {"wayland100", "wayland150", "xorg-100", "xorg150"})
  void step3PressAndHoldGivesLongPress(String config) throws IOException {
    final List<Gesture> out = replay(config + "-g3");
    assertEquals("LongPress:BEGIN LongPress:END", summary(out));
  }

  @ParameterizedTest
  @ValueSource(strings = {"wayland100", "wayland150", "xorg-100", "xorg150"})
  void step4DragGivesOneDragLeftToRight(String config) throws IOException {
    final List<Gesture> out = replay(config + "-g4");
    assertTrue(summary(out).matches("Drag:BEGIN Drag:UPDATEx\\d+ Drag:END"), summary(out));
    final List<Gesture.Drag> drags = only(out, Gesture.Drag.class);
    final Gesture.Drag end = drags.get(drags.size() - 1);
    final double dx = end.x() - end.startX();
    final double dy = end.y() - end.startY();
    assertTrue(dx > 100 && dx > Math.abs(dy), "dx " + dx + ", dy " + dy);
  }

  /**
   * The wayland100 take holds several attempts: short three-finger touches that pass no threshold, a finger that
   * lands about 110 ms before the second one (Drag, then Drag CANCEL), and a one-finger drag. Its pan is short (about 40 px). Every take holds a pan.
   */
  @ParameterizedTest
  @ValueSource(strings = {"wayland100", "wayland150", "xorg-100", "xorg150"})
  void step5TwoFingerPanGivesPanLeftToRight(String config) throws IOException {
    final List<Gesture> out = replay(config + "-g5");
    final String s = summary(out);
    assertTrue(s.contains("Pan:BEGIN Pan:UPDATEx") && s.contains("Pan:END"), s);
    assertTrue(only(out, Gesture.Pinch.class).isEmpty(), s);
    assertTrue(only(out, Gesture.LongPress.class).isEmpty(), s);
    double dx = 0;
    double dy = 0;
    for (final Gesture.Pan p : only(out, Gesture.Pan.class)) {
      dx += p.dx();
      dy += p.dy();
    }
    assertTrue(dx > GestureConfig.defaults().panMinMovePx() && dx > Math.abs(dy), "dx " + dx + ", dy " + dy);
  }

  @ParameterizedTest
  @ValueSource(strings = {"wayland100", "wayland150", "xorg-100", "xorg150"})
  void step6PinchInThenOutGivesOnePinchThatShrinksThenGrows(String config) throws IOException {
    final List<Gesture> out = replay(config + "-g6");
    assertTrue(summary(out).matches("Pinch:BEGIN Pinch:UPDATEx\\d+ Pinch:END"), summary(out));
    double min = Double.MAX_VALUE;
    double maxAfterMin = 0;
    for (final Gesture.Pinch p : only(out, Gesture.Pinch.class)) {
      if (p.scale() < min) {
        min = p.scale();
        maxAfterMin = 0;
      }
      maxAfterMin = Math.max(maxAfterMin, p.scale());
    }
    assertTrue(min < 0.5, "pinch in reached only " + min);
    assertTrue(maxAfterMin > 1.0, "pinch out after the minimum reached only " + maxAfterMin);
  }

  /**
   * No single-finger gesture. The xorg150 take is known to give a small Pinch (scale 1.05): only two fingers
   * registered, and one slid 32 px in 40 ms, past the 20 px pinch threshold. See docs/touch/FOLLOWUPS.md.
   */
  @ParameterizedTest
  @ValueSource(strings = {"wayland100", "wayland150", "xorg-100", "xorg150"})
  void step7ThreeFingerTapGivesNoSingleFingerGesture(String config) throws IOException {
    final List<Gesture> out = replay(config + "-g7");
    for (final Gesture g : out) {
      assertTrue(g instanceof Gesture.Pinch || g instanceof Gesture.Pan, summary(out));
    }
    assertEquals("xorg150".equals(config) ? "Pinch:BEGIN Pinch:UPDATEx2 Pinch:END" : "", summary(out));
  }
}
