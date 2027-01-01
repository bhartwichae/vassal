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

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;
import java.util.Random;
import java.util.function.Predicate;

import VASSAL.touch.api.FakeTouchSource;
import VASSAL.touch.api.FakeTouchSource.Script;
import VASSAL.touch.api.Gesture;
import VASSAL.touch.api.Gesture.Phase;
import VASSAL.touch.api.GestureHandler;
import VASSAL.touch.api.TouchEvent;
import VASSAL.touch.api.TouchPoint;
import VASSAL.touch.api.TouchSource;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests {@link GestureRecognizer} against the state table in docs/touch/DESIGN.md section 4 and the
 * 2026-12-30 DECISIONS entry. Times in scripts are milliseconds.
 */
public class GestureRecognizerTest {

  private static final long MS = 1_000_000L;

  private final List<Gesture> out = new ArrayList<>();
  private GestureRecognizer r = new GestureRecognizer(GestureConfig.defaults(), out::add);

  private static Script script() {
    return FakeTouchSource.script();
  }

  private void play(Script s) {
    s.play(r::onEvent, r::onTick);
  }

  private static Gesture.Tap tap(double x, double y, long ms) {
    return new Gesture.Tap(x, y, ms * MS, false);
  }

  private static Gesture.LongPress longPress(Phase p, double x, double y, long ms) {
    return new Gesture.LongPress(p, x, y, ms * MS, false);
  }

  private static Gesture.Drag drag(Phase p, double sx, double sy, double x, double y, long ms) {
    return new Gesture.Drag(p, sx, sy, x, y, ms * MS, false);
  }

  private static Gesture.Pan pan(Phase p, double dx, double dy, double cx, double cy, long ms) {
    return new Gesture.Pan(p, dx, dy, cx, cy, ms * MS, false);
  }

  private static Gesture.Pinch pinch(Phase p, double scale, double cx, double cy, long ms) {
    return new Gesture.Pinch(p, scale, cx, cy, ms * MS, false);
  }

  private static OptionalLong deadline(long ms) {
    return OptionalLong.of(ms * MS);
  }

  /** Two fingers at (0,0) and (100,0), then both move down by 30: a pan with BEGIN at 30 ms. */
  private static Script twoFingerPan() {
    return script().down(1, 0, 0).at(0).down(2, 100, 0).at(10).move(1, 0, 30).at(20).move(2, 100, 30).at(30);
  }

  /** Two fingers at (0,0) and (100,0), then finger 2 moves out to (130,0): a pinch with BEGIN at 20 ms. */
  private static Script twoFingerPinch() {
    return script().down(1, 0, 0).at(0).down(2, 100, 0).at(10).move(2, 130, 0).at(20);
  }

  // --- One test per row of the DESIGN.md section 4 table ---

  @Test
  public void idleDownArmsLongPressDeadline() {
    play(script().down(1, 10, 10).at(0));
    assertEquals(List.of(), out);
    assertEquals(deadline(600), r.nextDeadline());
  }

  @Test
  public void downMoveWithinSlopDoesNothing() {
    play(script().down(1, 10, 10).at(0).move(1, 30, 10).at(20));
    assertEquals(List.of(), out);
    assertEquals(deadline(600), r.nextDeadline());
  }

  @Test
  public void downMoveBeyondSlopStartsDragAndDisarmsLongPress() {
    play(script().down(1, 10, 10).at(0).move(1, 40, 10).at(50).tick(700));
    assertEquals(List.of(drag(Phase.BEGIN, 10, 10, 40, 10, 50)), out);
    assertEquals(OptionalLong.empty(), r.nextDeadline());
  }

  @Test
  public void downUpEmitsTapAtOnceAndArmsDoubleTapDeadline() {
    play(script().down(1, 10, 10).at(0).up(1).at(80));
    assertEquals(List.of(tap(10, 10, 80)), out);
    assertEquals(deadline(480), r.nextDeadline());
  }

  @Test
  public void downDeadlineStartsLongPress() {
    play(script().down(1, 10, 10).at(0).move(1, 15, 12).at(100).tick(599));
    assertEquals(List.of(), out);
    play(script().tick(600));
    assertEquals(List.of(longPress(Phase.BEGIN, 15, 12, 600)), out);
    assertEquals(OptionalLong.empty(), r.nextDeadline());
  }

  @Test
  public void secondDownInDownEntersMulti() {
    play(script().down(1, 0, 0).at(0).down(2, 100, 0).at(50));
    assertEquals(List.of(), out);
    assertEquals(OptionalLong.empty(), r.nextDeadline());
    play(script().tick(700));
    assertEquals(List.of(), out);
  }

  @Test
  public void secondDownInDraggingCancelsDragAndEntersMulti() {
    play(script().down(1, 0, 0).at(0).move(1, 30, 0).at(20).down(2, 130, 0).at(40)
      .move(1, 30, 30).at(50).move(2, 130, 30).at(60));
    assertEquals(List.of(
      drag(Phase.BEGIN, 0, 0, 30, 0, 20),
      drag(Phase.CANCEL, 0, 0, 30, 0, 40),
      pan(Phase.BEGIN, 0, 30, 80, 30, 60)), out);
  }

  @Test
  public void secondDownInLongPressedCancelsLongPressAndEntersMulti() {
    play(script().down(1, 0, 0).at(0).tick(600).down(2, 100, 0).at(700)
      .move(1, 0, 30).at(710).move(2, 100, 30).at(720));
    assertEquals(List.of(
      longPress(Phase.BEGIN, 0, 0, 600),
      longPress(Phase.CANCEL, 0, 0, 700),
      pan(Phase.BEGIN, 0, 30, 50, 30, 720)), out);
  }

  @Test
  public void draggingMoveUpdatesAndUpEndsThenIdle() {
    play(script().down(1, 10, 10).at(0).move(1, 40, 10).at(50).move(1, 60, 20).at(60).up(1).at(70));
    assertEquals(OptionalLong.empty(), r.nextDeadline());
    play(script().down(1, 60, 20).at(100).up(1).at(150));
    assertEquals(List.of(
      drag(Phase.BEGIN, 10, 10, 40, 10, 50),
      drag(Phase.UPDATE, 10, 10, 60, 20, 60),
      drag(Phase.END, 10, 10, 60, 20, 70),
      tap(60, 20, 150)), out);
  }

  @Test
  public void longPressedMoveBeyondSlopCancelsAndWaitsForLastUp() {
    play(script().down(1, 10, 10).at(0).tick(600)
      .move(1, 25, 10).at(650)
      .move(1, 40, 10).at(700)
      .move(1, 80, 10).at(750).up(1).at(800)
      .down(1, 10, 10).at(900).up(1).at(950));
    assertEquals(List.of(
      longPress(Phase.BEGIN, 10, 10, 600),
      longPress(Phase.CANCEL, 40, 10, 700),
      tap(10, 10, 950)), out);
  }

  @Test
  public void longPressedUpEndsThenIdle() {
    play(script().down(1, 10, 10).at(0).tick(600).up(1).at(900).down(1, 10, 10).at(1000).up(1).at(1050));
    assertEquals(List.of(
      longPress(Phase.BEGIN, 10, 10, 600),
      longPress(Phase.END, 10, 10, 900),
      tap(10, 10, 1050)), out);
  }

  @Test
  public void tapPendingNearDownGivesTapThenDoubleTapThenIdle() {
    play(script().down(1, 10, 10).at(0).up(1).at(80).down(1, 20, 15).at(200).up(1).at(260));
    assertEquals(List.of(tap(10, 10, 80), new Gesture.DoubleTap(20, 15, 260 * MS, false)), out);
    assertEquals(OptionalLong.empty(), r.nextDeadline());
    play(script().down(1, 20, 15).at(300).up(1).at(350));
    assertEquals(tap(20, 15, 350), out.get(2));
  }

  @Test
  public void tapPendingDeadlineReturnsToIdle() {
    play(script().down(1, 10, 10).at(0).up(1).at(80).tick(480));
    assertEquals(OptionalLong.empty(), r.nextDeadline());
    play(script().down(1, 10, 10).at(500).up(1).at(550));
    assertEquals(List.of(tap(10, 10, 80), tap(10, 10, 550)), out);
  }

  @Test
  public void tapPendingFarDownIsNotADoubleTap() {
    play(script().down(1, 10, 10).at(0).up(1).at(80).down(1, 100, 10).at(200).up(1).at(260));
    assertEquals(List.of(tap(10, 10, 80), tap(100, 10, 260)), out);
    assertEquals(deadline(660), r.nextDeadline());
  }

  @Test
  public void secondTapJustInsideIntervalIsADoubleTap() {
    play(script().down(1, 10, 10).at(0).up(1).at(80).down(1, 10, 10).at(479).up(1).at(500));
    assertEquals(List.of(tap(10, 10, 80), new Gesture.DoubleTap(10, 10, 500 * MS, false)), out);
  }

  @Test
  public void secondTapAtDeadlineIsLate() {
    play(script().down(1, 10, 10).at(0).up(1).at(80).down(1, 10, 10).at(480).up(1).at(500));
    assertEquals(List.of(tap(10, 10, 80), tap(10, 10, 500)), out);
  }

  @Test
  public void multiMoveDecidesPanAndLocksIt() {
    play(twoFingerPan().move(2, 160, 40).at(40));
    assertEquals(List.of(
      pan(Phase.BEGIN, 0, 30, 50, 30, 30),
      pan(Phase.UPDATE, 30, 5, 80, 35, 40)), out);
  }

  @Test
  public void multiMoveDecidesPinchAndLocksIt() {
    play(twoFingerPinch().move(2, 195, 0).at(30).move(1, 0, 100).at(40).move(2, 195, 100).at(50));
    assertEquals(pinch(Phase.BEGIN, 1.0, 65, 0, 20), out.get(0));
    assertEquals(pinch(Phase.UPDATE, 1.5, 97.5, 0, 30), out.get(1));
    assertTrue(out.stream().allMatch(Gesture.Pinch.class::isInstance), out::toString);
    assertEquals(pinch(Phase.UPDATE, 1.5, 97.5, 100, 50), out.get(out.size() - 1));
  }

  @Test
  public void multiTieBetweenPanAndPinchGoesToPan() {
    r = new GestureRecognizer(new GestureConfig(20, 40, 400, 600, 20, 10), out::add);
    play(script().down(1, 0, 0).at(0).down(2, 100, 0).at(10).move(2, 140, 0).at(20));
    assertEquals(List.of(pan(Phase.BEGIN, 20, 0, 70, 0, 20)), out);
  }

  @Test
  public void multiUpEndsGestureAndLastFingerDoesNotDrag() {
    play(twoFingerPinch().up(2).at(30).move(1, 200, 0).at(40).tick(2000).up(1).at(2050)
      .down(1, 10, 10).at(2100).up(1).at(2150));
    assertEquals(List.of(
      pinch(Phase.BEGIN, 1.0, 65, 0, 20),
      pinch(Phase.END, 1.0, 65, 0, 30),
      tap(10, 10, 2150)), out);
  }

  @Test
  public void multiPanUpEndsWithZeroDelta() {
    play(twoFingerPan().up(1).at(50));
    assertEquals(pan(Phase.END, 0, 0, 50, 30, 50), out.get(1));
  }

  @Test
  public void multiPanUpWithItsOwnPositionEndsWithTheJumpToIt() {
    play(twoFingerPan().up(1, 0, 70).at(50));
    assertEquals(pan(Phase.END, 0, 20, 50, 50, 50), out.get(1));
  }

  @Test
  public void multiPinchUpWithItsOwnPositionEndsWithTheScaleAtIt() {
    play(twoFingerPinch().move(2, 260, 0).at(25).up(2, 195, 0).at(30));
    assertEquals(List.of(
      pinch(Phase.BEGIN, 1.0, 65, 0, 20),
      pinch(Phase.UPDATE, 2.0, 130, 0, 25),
      pinch(Phase.END, 1.5, 97.5, 0, 30)), out);
  }

  @Test
  public void multiUpBeforeDecisionEmitsNothing() {
    play(script().down(1, 0, 0).at(0).down(2, 100, 0).at(10).up(2).at(20).move(1, 100, 0).at(30).up(1).at(40));
    assertEquals(List.of(), out);
    assertEquals(OptionalLong.empty(), r.nextDeadline());
  }

  @Test
  public void multiThirdFingerIsIgnored() {
    play(twoFingerPan()
      .down(3, 300, 300).at(40).move(3, 0, 0).at(50).up(3).at(55)
      .move(1, 0, 40).at(60)
      .down(3, 300, 300).at(65).up(1).at(70)
      .move(2, 500, 500).at(80).move(3, 0, 0).at(85).up(2).at(90).up(3).at(95)
      .down(1, 10, 10).at(200).up(1).at(250));
    assertEquals(List.of(
      pan(Phase.BEGIN, 0, 30, 50, 30, 30),
      pan(Phase.UPDATE, 0, 5, 50, 35, 60),
      pan(Phase.END, 0, 0, 50, 35, 70),
      tap(10, 10, 250)), out);
  }

  // --- CANCEL, reset() and nextDeadline() in every state ---

  /** A script that leaves the recognizer in one state, a time for the CANCEL, and what to expect. */
  enum Setup {
    IDLE(script(), 100, null, OptionalLong.empty()),
    DOWN(script().down(1, 10, 10).at(0), 100, null, deadline(600)),
    SECOND_TAP_DOWN(script().down(1, 10, 10).at(0).up(1).at(80).down(1, 12, 10).at(200), 300, null, deadline(800)),
    DRAGGING(script().down(1, 10, 10).at(0).move(1, 40, 10).at(50), 100,
      drag(Phase.CANCEL, 10, 10, 40, 10, 100), OptionalLong.empty()),
    LONG_PRESSED(script().down(1, 10, 10).at(0).tick(600), 700,
      longPress(Phase.CANCEL, 10, 10, 700), OptionalLong.empty()),
    TAP_PENDING(script().down(1, 10, 10).at(0).up(1).at(80), 100, null, deadline(480)),
    MULTI_UNDECIDED(script().down(1, 0, 0).at(0).down(2, 100, 0).at(10), 100, null, OptionalLong.empty()),
    MULTI_PAN(twoFingerPan(), 100, pan(Phase.CANCEL, 0, 0, 50, 30, 100), OptionalLong.empty()),
    MULTI_PINCH(twoFingerPinch(), 100, pinch(Phase.CANCEL, 1.0, 65, 0, 100), OptionalLong.empty()),
    CANCELLED(script().down(1, 10, 10).at(0).tick(600).move(1, 40, 10).at(700), 800, null, OptionalLong.empty());

    final Script prefix;
    final long cancelAt;
    final Gesture expectedCancel;
    final OptionalLong expectedDeadline;

    Setup(Script prefix, long cancelAt, Gesture expectedCancel, OptionalLong expectedDeadline) {
      this.prefix = prefix;
      this.cancelAt = cancelAt;
      this.expectedCancel = expectedCancel;
      this.expectedDeadline = expectedDeadline;
    }
  }

  private void assertIdleAfter(long ms) {
    assertEquals(OptionalLong.empty(), r.nextDeadline());
    out.clear();
    play(script().down(1, 12, 10).at(ms + 10).up(1).at(ms + 20));
    assertEquals(List.of(tap(12, 10, ms + 20)), out, "a tap after the cancel is a plain Tap");
  }

  @ParameterizedTest
  @EnumSource(Setup.class)
  public void cancelEmitsCancelForTheActiveGestureThenIdle(Setup s) {
    play(s.prefix);
    out.clear();
    play(script().cancel().at(s.cancelAt));
    assertEquals(s.expectedCancel == null ? List.of() : List.of(s.expectedCancel), out);
    assertIdleAfter(s.cancelAt);
  }

  @ParameterizedTest
  @EnumSource(Setup.class)
  public void resetEmitsNothingThenIdle(Setup s) {
    play(s.prefix);
    out.clear();
    r.reset();
    assertEquals(List.of(), out);
    assertIdleAfter(s.cancelAt);
  }

  @ParameterizedTest
  @EnumSource(Setup.class)
  public void nextDeadlineInEveryState(Setup s) {
    play(s.prefix);
    assertEquals(s.expectedDeadline, r.nextDeadline());
  }

  // --- Decisions of 2026-12-30 ---

  @Test
  public void lateTimerLongPressFiresBeforeTheEvent() {
    play(script().down(1, 10, 10).at(0).up(1).at(650));
    assertEquals(List.of(longPress(Phase.BEGIN, 10, 10, 600), longPress(Phase.END, 10, 10, 650)), out);
  }

  @Test
  public void lateTimerTapPendingExpiresBeforeTheEvent() {
    play(script().down(1, 10, 10).at(0).up(1).at(80).down(1, 10, 10).at(600).up(1).at(650));
    assertEquals(List.of(tap(10, 10, 80), tap(10, 10, 650)), out);
  }

  @Test
  public void secondTapDownCanBecomeALongPress() {
    play(script().down(1, 10, 10).at(0).up(1).at(80).down(1, 10, 10).at(200).tick(800).up(1).at(900));
    assertEquals(List.of(
      tap(10, 10, 80),
      longPress(Phase.BEGIN, 10, 10, 800),
      longPress(Phase.END, 10, 10, 900)), out);
  }

  @Test
  public void secondTapDownCanBecomeADrag() {
    play(script().down(1, 10, 10).at(0).up(1).at(80).down(1, 10, 10).at(200).move(1, 50, 10).at(250).up(1).at(300));
    assertEquals(List.of(
      tap(10, 10, 80),
      drag(Phase.BEGIN, 10, 10, 50, 10, 250),
      drag(Phase.END, 10, 10, 50, 10, 300)), out);
  }

  @Test
  public void pointerEmulatedIsTheOrOverTheGesture() {
    play(script().down(1, 10, 10, true).at(0).up(1).at(80).down(1, 10, 10, false).at(200).up(1).at(260));
    assertEquals(List.of(
      new Gesture.Tap(10, 10, 80 * MS, true),
      new Gesture.DoubleTap(10, 10, 260 * MS, true)), out);

    out.clear();
    play(script().down(1, 0, 0, false).at(1000).down(2, 100, 0, true).at(1010)
      .move(1, 0, 30).at(1020).move(2, 100, 30).at(1030));
    assertEquals(List.of(new Gesture.Pan(Phase.BEGIN, 0, 30, 50, 30, 1030 * MS, true)), out);
  }

  // --- Thresholds at their exact values ---

  @Test
  public void doubleTapAtExactlyTheDistanceCounts() {
    play(script().down(1, 10, 10).at(0).up(1).at(80).down(1, 50, 10).at(200).up(1).at(260));
    assertEquals(List.of(tap(10, 10, 80), new Gesture.DoubleTap(50, 10, 260 * MS, false)), out);
  }

  @Test
  public void doubleTapJustBeyondTheDistanceIsTwoTaps() {
    play(script().down(1, 10, 10).at(0).up(1).at(80).down(1, 51, 10).at(200).up(1).at(260));
    assertEquals(List.of(tap(10, 10, 80), tap(51, 10, 260)), out);
  }

  @Test
  public void panStartsAtExactlyTheThreshold() {
    play(script().down(1, 0, 0).at(0).down(2, 100, 0).at(10).move(1, 0, 20).at(20).move(2, 100, 19).at(30));
    assertEquals(List.of(), out);
    play(script().move(2, 100, 20).at(40));
    assertEquals(List.of(pan(Phase.BEGIN, 0, 20, 50, 20, 40)), out);
  }

  @Test
  public void pinchStartsAtExactlyTheThreshold() {
    play(script().down(1, 0, 0).at(0).down(2, 100, 0).at(10).move(2, 119, 0).at(20));
    assertEquals(List.of(), out);
    play(script().move(2, 120, 0).at(30));
    assertEquals(List.of(pinch(Phase.BEGIN, 1.0, 60, 0, 30)), out);
  }

  @Test
  public void secondFingerOnASecondTapGivesMultiNotADoubleTap() {
    play(script().down(1, 10, 10).at(0).up(1).at(80)
      .down(1, 12, 10).at(200).down(2, 112, 10).at(210).move(2, 142, 10).at(220)
      .up(2).at(230).up(1).at(240));
    assertEquals(List.of(
      tap(10, 10, 80),
      pinch(Phase.BEGIN, 1.0, 77, 10, 220),
      pinch(Phase.END, 1.0, 77, 10, 230)), out);
  }

  // --- Robustness ---

  @Test
  public void deadlinesWorkWhenTheClockWraps() {
    final long t0 = Long.MAX_VALUE - 100 * MS;
    r.onEvent(new TouchEvent(TouchEvent.Type.DOWN, 1, List.of(new TouchPoint(1, 10, 10, false)), t0));
    r.onTick(t0 + 100 * MS);
    assertEquals(List.of(), out, "the deadline has wrapped below zero but is still 500 ms away");
    r.onTick(t0 + 600 * MS);
    assertEquals(List.of(new Gesture.LongPress(Phase.BEGIN, 10, 10, t0 + 600 * MS, false)), out);
  }

  /** Makes the handler throw on the first gesture that matches, and record every other gesture. */
  private void throwOnFirst(Predicate<Gesture> when) {
    final boolean[] thrown = {false};
    r = new GestureRecognizer(GestureConfig.defaults(), g -> {
      if (!thrown[0] && when.test(g)) {
        thrown[0] = true;
        throw new IllegalStateException("handler failed");
      }
      out.add(g);
    });
  }

  /** After the handler threw, the same id must be a new finger, not a duplicate DOWN, and nothing may throw. */
  private void assertATapWorksAt(long ms) {
    out.clear();
    play(script().down(1, 200, 200).at(ms).up(1).at(ms + 80));
    assertEquals(List.of(tap(200, 200, ms + 80)), out);
  }

  @Test
  public void aHandlerThrowingOnTapLeavesNoFingerDown() {
    throwOnFirst(g -> g instanceof Gesture.Tap);
    assertThrows(IllegalStateException.class, () -> play(script().down(1, 10, 10).at(0).up(1).at(80)));
    assertATapWorksAt(1000);
  }

  @Test
  public void aHandlerThrowingOnDragBeginFromAnUpLeavesNoGestureOpen() {
    throwOnFirst(g -> g instanceof Gesture.Drag && ((Gesture.Drag) g).phase() == Phase.BEGIN);
    assertThrows(IllegalStateException.class, () -> play(script().down(1, 10, 10).at(0).up(1, 80, 10).at(50)));
    assertEquals(OptionalLong.empty(), r.nextDeadline());
    assertATapWorksAt(1000);
  }

  @Test
  public void aHandlerThrowingOnALateLongPressDuringAnUpLeavesNoFingerDown() {
    throwOnFirst(g -> g instanceof Gesture.LongPress);
    assertThrows(IllegalStateException.class, () -> play(script().down(1, 10, 10).at(0).up(1).at(700)));
    assertATapWorksAt(1000);
  }

  @Test
  public void aHandlerThrowingOnCancelStillGoesToIdle() {
    throwOnFirst(g -> g instanceof Gesture.Drag && ((Gesture.Drag) g).phase() == Phase.CANCEL);
    assertThrows(IllegalStateException.class,
      () -> play(script().down(1, 10, 10).at(0).move(1, 50, 10).at(20).cancel().at(30)));
    assertATapWorksAt(1000);
  }

  @Test
  public void aHandlerThrowingOnTheLongPressCancelFromASecondDownLeavesNoLongPressOpen() {
    throwOnFirst(g -> g instanceof Gesture.LongPress && ((Gesture.LongPress) g).phase() == Phase.CANCEL);
    play(script().down(1, 10, 10).at(0).tick(600));
    assertThrows(IllegalStateException.class, () -> play(script().down(2, 110, 10).at(700)));
    out.clear();
    play(script().up(1).at(750).up(2).at(760));
    assertTrue(out.stream().noneMatch(g -> g instanceof Gesture.LongPress), () -> "late long press: " + out);
    assertEquals(OptionalLong.empty(), r.nextDeadline());
    assertATapWorksAt(1000);
  }

  @Test
  public void aHandlerThrowingOnTheDragCancelFromASecondDownLeavesNoDragOpen() {
    throwOnFirst(g -> g instanceof Gesture.Drag && ((Gesture.Drag) g).phase() == Phase.CANCEL);
    play(script().down(1, 10, 10).at(0).move(1, 50, 10).at(20));
    assertThrows(IllegalStateException.class, () -> play(script().down(2, 150, 10).at(30)));
    out.clear();
    play(script().up(1).at(40).up(2).at(50));
    assertTrue(out.stream().noneMatch(g -> g instanceof Gesture.Drag), () -> "late drag: " + out);
    assertEquals(OptionalLong.empty(), r.nextDeadline());
    assertATapWorksAt(1000);
  }

  @Test
  public void aHandlerThrowingOnPanBeginKeepsTheNextDeltasRight() {
    throwOnFirst(g -> g instanceof Gesture.Pan && ((Gesture.Pan) g).phase() == Phase.BEGIN);
    assertThrows(IllegalStateException.class, () -> play(twoFingerPan()));
    play(script().move(1, 0, 40).at(40).move(2, 100, 40).at(50));
    assertEquals(List.of(pan(Phase.UPDATE, 0, 5, 50, 35, 40), pan(Phase.UPDATE, 0, 5, 50, 40, 50)), out);
  }

  @Test
  public void aHandlerThrowingOnPanUpdateDoesNotGetTheSameDeltaAgain() {
    throwOnFirst(g -> g instanceof Gesture.Pan && ((Gesture.Pan) g).phase() == Phase.UPDATE);
    play(twoFingerPan());
    assertThrows(IllegalStateException.class, () -> play(script().move(1, 0, 40).at(40)));
    out.clear();
    play(script().move(2, 100, 40).at(50));
    assertEquals(List.of(pan(Phase.UPDATE, 0, 5, 50, 40, 50)), out);
  }

  // --- An UP away from the last MOVE (a source that coalesces moves) ---

  @Test
  public void downUpBeyondSlopIsADragNotATap() {
    play(script().down(1, 10, 10).at(0).up(1, 80, 10).at(50));
    assertEquals(List.of(
      drag(Phase.BEGIN, 10, 10, 80, 10, 50),
      drag(Phase.END, 10, 10, 80, 10, 50)), out);
    assertIdleAfter(100);
  }

  @Test
  public void downUpWithinSlopIsATapAtTheDownPoint() {
    play(script().down(1, 10, 10).at(0).up(1, 25, 10).at(50));
    assertEquals(List.of(tap(10, 10, 50)), out);
  }

  @Test
  public void longPressedUpBeyondSlopCancels() {
    play(script().down(1, 10, 10).at(0).tick(600).up(1, 80, 10).at(700));
    assertEquals(List.of(
      longPress(Phase.BEGIN, 10, 10, 600),
      longPress(Phase.CANCEL, 80, 10, 700)), out);
    assertIdleAfter(800);
  }

  @Test
  public void secondTapUpBeyondSlopIsADragNotADoubleTap() {
    play(script().down(1, 10, 10).at(0).up(1).at(80).down(1, 12, 10).at(200).up(1, 80, 10).at(250));
    assertEquals(List.of(
      tap(10, 10, 80),
      drag(Phase.BEGIN, 12, 10, 80, 10, 250),
      drag(Phase.END, 12, 10, 80, 10, 250)), out);
  }

  // --- pointerEmulated set on a MOVE or UP, not on the DOWN ---

  private boolean lastEmulated(Script s) {
    out.clear();
    r.reset();
    play(s);
    return out.get(out.size() - 1).pointerEmulated();
  }

  @Test
  public void pointerEmulatedOnALaterPointCounts() {
    // Down: a MOVE within slop, then a plain UP
    assertTrue(lastEmulated(script().down(1, 10, 10).at(0).move(1, 15, 10, true).at(20).up(1, 15, 10, false).at(40)));
    // Down: the UP
    assertTrue(lastEmulated(script().down(1, 10, 10).at(0).up(1, 10, 10, true).at(40)));
    // Dragging: a MOVE, then a plain UP
    assertTrue(lastEmulated(script().down(1, 10, 10).at(0).move(1, 50, 10).at(20)
      .move(1, 60, 10, true).at(30).up(1, 60, 10, false).at(40)));
    // Dragging: the UP
    assertTrue(lastEmulated(script().down(1, 10, 10).at(0).move(1, 50, 10).at(20).up(1, 50, 10, true).at(40)));
    // LongPressed: a MOVE within slop, then a plain UP
    assertTrue(lastEmulated(script().down(1, 10, 10).at(0).tick(600)
      .move(1, 15, 10, true).at(650).up(1, 15, 10, false).at(700)));
    // LongPressed: the UP
    assertTrue(lastEmulated(script().down(1, 10, 10).at(0).tick(600).up(1, 10, 10, true).at(700)));
    // Multi: a MOVE that starts the pan
    assertTrue(lastEmulated(script().down(1, 0, 0).at(0).down(2, 100, 0).at(10)
      .move(1, 0, 30).at(20).move(2, 100, 30, true).at(30)));
    // Multi: the UP that ends the pan
    assertTrue(lastEmulated(twoFingerPan().up(1, 0, 30, true).at(40)));
  }

  @Test
  public void unknownAndDuplicateIdsAreIgnored() {
    play(script().move(5, 10, 10).at(0).up(6).at(10));
    assertEquals(List.of(), out);
    assertEquals(OptionalLong.empty(), r.nextDeadline());
    play(script().down(1, 10, 10).at(20).down(1, 200, 200).at(30).up(1, 10, 10).at(40));
    assertEquals(List.of(tap(10, 10, 40)), out);
  }

  @Test
  public void fakeSourceStopSendsCancelOnce() {
    final FakeTouchSource src = new FakeTouchSource();
    assertTrue(src.probe().available());
    src.start(a -> { });
    src.attach("window", r::onEvent);
    src.play(script().down(1, 10, 10).at(0).move(1, 40, 10).at(50), r::onTick);
    src.stop();
    src.stop();
    assertEquals(List.of(drag(Phase.BEGIN, 10, 10, 40, 10, 50), drag(Phase.CANCEL, 10, 10, 40, 10, 50)), out);
  }

  @Test
  public void fakeSourceStopSendsCancelOnceEvenIfTheSinkThrows() {
    final FakeTouchSource src = new FakeTouchSource();
    final int[] cancels = {0};
    src.start(a -> { });
    src.attach("window", e -> {
      if (e.type() == TouchEvent.Type.CANCEL) {
        cancels[0]++;
        throw new IllegalStateException("sink failed");
      }
    });
    src.play(script().down(1, 10, 10).at(0), r::onTick);
    assertThrows(IllegalStateException.class, src::stop);
    src.stop();
    assertEquals(1, cancels[0]);
  }

  // --- api validation ---

  @Test
  public void touchPointValidates() {
    assertThrows(IllegalArgumentException.class, () -> new TouchPoint(-1, 0, 0, false));
    assertThrows(IllegalArgumentException.class, () -> new TouchPoint(0, Double.NaN, 0, false));
    assertThrows(IllegalArgumentException.class, () -> new TouchPoint(0, 0, Double.POSITIVE_INFINITY, false));
  }

  @Test
  public void touchEventValidatesAndCopiesPoints() {
    final TouchPoint p = new TouchPoint(1, 0, 0, false);
    assertThrows(NullPointerException.class, () -> new TouchEvent(null, 1, List.of(p), 0));
    assertThrows(IllegalArgumentException.class, () -> new TouchEvent(TouchEvent.Type.DOWN, 1, List.of(p, p), 0));
    assertThrows(IllegalArgumentException.class, () -> new TouchEvent(TouchEvent.Type.MOVE, 2, List.of(p), 0));
    assertThrows(IllegalArgumentException.class, () -> new TouchEvent(TouchEvent.Type.CANCEL, 1, List.of(p), 0));

    final List<TouchPoint> points = new ArrayList<>(List.of(p));
    final TouchEvent e = new TouchEvent(TouchEvent.Type.DOWN, 1, points, 0);
    points.add(new TouchPoint(2, 0, 0, false));
    assertEquals(List.of(p), e.points());
    assertThrows(UnsupportedOperationException.class, () -> e.points().add(p));
  }

  @Test
  public void availabilityValidates() {
    assertTrue(TouchSource.Availability.yes().available());
    assertFalse(TouchSource.Availability.no(TouchSource.Reason.NO_TOUCH_DEVICE, "x").available());
    assertThrows(IllegalArgumentException.class, () -> TouchSource.Availability.no(TouchSource.Reason.NONE, ""));
    assertThrows(IllegalArgumentException.class,
      () -> new TouchSource.Availability(true, TouchSource.Reason.FAILED, ""));
    assertThrows(NullPointerException.class, () -> TouchSource.Availability.no(TouchSource.Reason.FAILED, null));
  }

  @Test
  public void gestureRecordsValidate() {
    assertThrows(IllegalArgumentException.class, () -> new Gesture.Pinch(Phase.BEGIN, 0, 0, 0, 0, false));
    assertThrows(NullPointerException.class, () -> new Gesture.LongPress(null, 0, 0, 0, false));
    assertThrows(IllegalArgumentException.class, () -> new Gesture.Tap(Double.NaN, 0, 0, false));
  }

  @Test
  public void gestureConfigValidatesAndHasTheDesignDefaults() {
    assertEquals(new GestureConfig(20, 40, 400, 600, 20, 20), GestureConfig.defaults());
    assertThrows(IllegalArgumentException.class, () -> new GestureConfig(-1, 40, 400, 600, 20, 20));
    assertThrows(IllegalArgumentException.class, () -> new GestureConfig(20, 40, 0, 600, 20, 20));
    assertThrows(IllegalArgumentException.class,
      () -> new GestureConfig(20, 40, 400, GestureConfig.MAX_DURATION_MILLIS + 1, 20, 20));
    assertEquals(GestureConfig.MAX_DURATION_MILLIS,
      new GestureConfig(20, 40, GestureConfig.MAX_DURATION_MILLIS, 600, 20, 20).doubleTapIntervalMillis());
  }

  // --- Spec tests from the test-writer calibration (DECISIONS.md 2026-12-30, Phase 4) ---

  /** DESIGN.md §4 row Down / MOVE beyond slop, just above the slop (20.01 px). */
  @Test
  public void moveJustBeyondSlopIsADrag() {
    play(script().down(1, 10, 10).at(0).move(1, 30.01, 10).at(50));
    assertEquals(List.of(drag(Phase.BEGIN, 10, 10, 30.01, 10, 50)), out);
  }

  /**
   * DECISIONS.md 2026-12-30 "An UP beyond the slop is handled as a MOVE first": an UP exactly at the slop is within it.
   */
  @Test
  public void upExactlyAtSlopIsTap() {
    play(script().down(1, 10, 10).at(0).up(1, 30, 10).at(80));
    assertEquals(List.of(tap(10, 10, 80)), out);
  }

  /** GestureRecognizer.onTick Javadoc (not in DESIGN.md): calling it more than once does no harm. */
  @Test
  public void repeatedTickFiresOnce() {
    play(script().down(1, 10, 10).at(0).tick(700).tick(700).tick(900));
    assertEquals(List.of(longPress(Phase.BEGIN, 10, 10, 600)), out);
  }

  /** DECISIONS.md 2026-12-30 "Gesture recognizer details" item 1: an event exactly at the deadline fires it first. */
  @Test
  public void eventAtDeadlineFiresLongPressFirst() {
    play(script().down(1, 10, 10).at(0).move(1, 12, 10).at(600));
    assertEquals(List.of(longPress(Phase.BEGIN, 10, 10, 600)), out);
  }

  /**
   * DECISIONS.md 2026-12-30 "Gesture recognizer details" items 1 and 5: an event just before the deadline does not fire
   * it.
   */
  @Test
  public void eventJustBeforeDeadlineDoesNotFireLongPress() {
    play(script().down(1, 10, 10).at(0).move(1, 12, 10).at(599));
    assertEquals(List.of(), out);
    assertEquals(deadline(600), r.nextDeadline());
  }

  /**
   * DECISIONS.md 2026-12-30 "Gesture recognizer details" item 1 and DESIGN.md §4 row LongPressed / MOVE beyond slop: a
   * late MOVE.
   */
  @Test
  public void lateMoveBeyondSlopGivesLongPressBeginThenCancel() {
    play(script().down(1, 10, 10).at(0).move(1, 100, 10).at(1000));
    assertEquals(List.of(longPress(Phase.BEGIN, 10, 10, 600), longPress(Phase.CANCEL, 100, 10, 1000)), out);
  }

  /**
   * DECISIONS.md 2026-12-30 "Gesture recognizer details" item 2: both thresholds pass, the larger ratio (pinch, 3 to
   * 1.5) wins.
   */
  @Test
  public void bothThresholdsPassLargerPinchRatioWins() {
    play(script().down(1, 100, 100).at(0).down(2, 200, 100).at(10).move(2, 260, 100).at(20));
    assertEquals(List.of(pinch(Phase.BEGIN, 1.0, 180, 100, 20)), out);
  }

  /**
   * DECISIONS.md 2026-12-30 "Gesture recognizer details" item 2: both thresholds pass, the larger ratio (pan, 2.5 to
   * 2.07) wins.
   */
  @Test
  public void bothThresholdsPassLargerPanRatioWins() {
    play(script().down(1, 100, 100).at(0).down(2, 200, 100).at(10).move(2, 200, 200).at(20));
    assertEquals(List.of(pan(Phase.BEGIN, 0, 50, 150, 150, 20)), out);
  }

  /**
   * DECISIONS.md 2026-12-30 "Gesture recognizer details" item 5: a BEGIN span below 1 px counts as 1 px, so the scale
   * is finite.
   */
  @Test
  public void spanBelowOnePixelCountsAsOne() {
    r = new GestureRecognizer(new GestureConfig(20, 40, 400, 600, 0.5, 20), out::add);
    play(script().down(1, 100, 100).at(0).down(2, 100, 100).at(10).move(2, 100.6, 100).at(20).move(2, 111, 100).at(30));
    assertEquals(2, out.size(), out::toString);
    assertEquals(Phase.BEGIN, assertInstanceOf(Gesture.Pinch.class, out.get(0)).phase());
    final Gesture.Pinch update = assertInstanceOf(Gesture.Pinch.class, out.get(1));
    assertEquals(Phase.UPDATE, update.phase());
    assertEquals(11.0, update.scale(), 1e-9);
  }

  /**
   * DECISIONS.md 2026-12-30 "Gesture recognizer details" item 5: for DoubleTap the flag covers both taps (second tap's
   * DOWN).
   */
  @Test
  public void doubleTapEmulatedFromSecondTap() {
    play(script().down(1, 10, 10, false).at(0).up(1).at(80).down(1, 10, 10, true).at(200).up(1, 10, 10, false).at(260));
    assertEquals(List.of(tap(10, 10, 80), new Gesture.DoubleTap(10, 10, 260 * MS, true)), out);
  }

  /**
   * DECISIONS.md 2026-12-30 "Gesture recognizer details" item 5: a LongPress is emulated when its finger's DOWN was.
   */
  @Test
  public void longPressEmulatedFromDown() {
    play(script().down(1, 10, 10, true).at(0).tick(600));
    assertEquals(List.of(new Gesture.LongPress(Phase.BEGIN, 10, 10, 600 * MS, true)), out);
  }

  /**
   * DECISIONS.md 2026-12-30 "Gesture recognizer details" item 5: for a Pinch the OR runs over both fingers (first
   * finger).
   */
  @Test
  public void pinchEmulatedFromTheFirstFinger() {
    play(script().down(1, 0, 0, true).at(0).down(2, 100, 0, false).at(10).move(2, 130, 0).at(20));
    assertEquals(List.of(new Gesture.Pinch(Phase.BEGIN, 1.0, 65, 0, 20 * MS, true)), out);
  }

  private void touch(TouchEvent.Type type, long nanos) {
    r.onEvent(new TouchEvent(type, 1, List.of(new TouchPoint(1, 10, 10, false)), nanos));
  }

  /**
   * DECISIONS.md 2026-12-30 "Review fixes" item 3 with "Gesture recognizer details" item 1: a late event across a
   * wrapped clock.
   */
  @Test
  public void lateEventAcrossWrapFiresLongPress() {
    final long t0 = Long.MAX_VALUE - 100 * MS;
    touch(TouchEvent.Type.DOWN, t0);
    touch(TouchEvent.Type.UP, t0 + 1000 * MS);
    assertEquals(List.of(
      new Gesture.LongPress(Phase.BEGIN, 10, 10, t0 + 600 * MS, false),
      new Gesture.LongPress(Phase.END, 10, 10, t0 + 1000 * MS, false)), out);
  }

  /**
   * DECISIONS.md 2026-12-30 "Review fixes" item 3 and "Gesture recognizer details" item 3: across a wrap, 399 ms is a
   * double tap.
   */
  @Test
  public void doubleTapIntervalIsWrapSafeInside() {
    final long t0 = Long.MAX_VALUE - 100 * MS;
    touch(TouchEvent.Type.DOWN, t0);
    touch(TouchEvent.Type.UP, t0 + 10 * MS);
    touch(TouchEvent.Type.DOWN, t0 + 409 * MS);
    touch(TouchEvent.Type.UP, t0 + 420 * MS);
    assertEquals(List.of(
      new Gesture.Tap(10, 10, t0 + 10 * MS, false),
      new Gesture.DoubleTap(10, 10, t0 + 420 * MS, false)), out);
  }

  /**
   * DECISIONS.md 2026-12-30 "Review fixes" item 3 and "Gesture recognizer details" item 3: across a wrap, 400 ms is
   * late.
   */
  @Test
  public void doubleTapIntervalIsWrapSafeAtLimit() {
    final long t0 = Long.MAX_VALUE - 100 * MS;
    touch(TouchEvent.Type.DOWN, t0);
    touch(TouchEvent.Type.UP, t0 + 10 * MS);
    touch(TouchEvent.Type.DOWN, t0 + 410 * MS);
    touch(TouchEvent.Type.UP, t0 + 420 * MS);
    assertEquals(List.of(
      new Gesture.Tap(10, 10, t0 + 10 * MS, false),
      new Gesture.Tap(10, 10, t0 + 420 * MS, false)), out);
  }

  /** DECISIONS.md 2026-12-30 "Review fixes" item 3: the longest duration, MAX_DURATION_MILLIS, is one hour. */
  @Test
  public void configMaxDurationIsOneHour() {
    assertEquals(3_600_000L, GestureConfig.MAX_DURATION_MILLIS);
  }

  private static void rejected(double a, double b, long c, long d, double e, double f) {
    assertThrows(IllegalArgumentException.class, () -> new GestureConfig(a, b, c, d, e, f));
  }

  /** GestureConfig Javadoc (not in DESIGN.md): every distance must be finite and positive. */
  @Test
  public void configRejectsNonPositiveAndNonFiniteDistances() {
    for (final double bad : new double[] {0, -1, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
      rejected(bad, 40, 400, 600, 20, 20);
      rejected(20, bad, 400, 600, 20, 20);
      rejected(20, 40, 400, 600, bad, 20);
      rejected(20, 40, 400, 600, 20, bad);
    }
  }

  /** GestureConfig Javadoc (not in DESIGN.md): every duration must be positive. */
  @Test
  public void configRejectsNonPositiveDurations() {
    for (final long bad : new long[] {0, -1}) {
      rejected(20, 40, bad, 600, 20, 20);
      rejected(20, 40, 400, bad, 20, 20);
    }
  }

  /**
   * DECISIONS.md 2026-12-30 "Review fixes" item 3: a duration above MAX_DURATION_MILLIS is rejected, the maximum is
   * allowed.
   */
  @Test
  public void configDurationLimit() {
    final long max = GestureConfig.MAX_DURATION_MILLIS;
    assertEquals(max, new GestureConfig(20, 40, max, max, 20, 20).longPressMillis());
    rejected(20, 40, max + 1, 600, 20, 20);
    rejected(20, 40, 400, max + 1, 20, 20);
    rejected(20, 40, Long.MAX_VALUE, 600, 20, 20);
  }

  /**
   * DECISIONS.md 2026-12-30 "What the recognizer guarantees when a handler throws" and "Review fixes" item 4: a throw
   * from the long press fired by onTick reaches the onTick caller and leaves a usable recognizer.
   */
  @Test
  public void aHandlerThrowingOnALongPressFromOnTickLeavesAUsableRecognizer() {
    throwOnFirst(g -> g instanceof Gesture.LongPress);
    play(script().down(1, 10, 10).at(0));
    assertThrows(IllegalStateException.class, () -> r.onTick(600 * MS));
    play(script().up(1, 10, 10).at(700));
    assertEquals(OptionalLong.empty(), r.nextDeadline());
    assertATapWorksAt(1000);
  }

  /**
   * DECISIONS.md 2026-12-30 "What the recognizer guarantees when a handler throws": a throw on Drag(BEGIN) from a MOVE,
   * then the UP, leaves Idle. No END is promised for the BEGIN that threw, so none is asserted.
   */
  @Test
  public void aHandlerThrowingOnDragBeginFromAMoveLeavesIdleAfterTheUp() {
    throwOnFirst(g -> g instanceof Gesture.Drag && ((Gesture.Drag) g).phase() == Phase.BEGIN);
    assertThrows(IllegalStateException.class, () -> play(script().down(1, 10, 10).at(0).move(1, 50, 10).at(10)));
    play(script().up(1, 50, 10).at(20));
    assertEquals(OptionalLong.empty(), r.nextDeadline());
    assertATapWorksAt(1000);
  }

  // --- Property checks ---

  /** Checks that continuous gestures do not overlap and that every BEGIN is closed by END or CANCEL. */
  private static final class PairingChecker implements GestureHandler {
    Class<?> open;
    String error;

    @Override
    public void onGesture(Gesture g) {
      if (error != null) {
        return;
      }
      final Phase phase = phaseOf(g);
      if (phase == null) {
        if (open != null) {
          error = g + " during an open " + open.getSimpleName();
        }
      }
      else if (phase == Phase.BEGIN) {
        if (open != null) {
          error = g + " while " + open.getSimpleName() + " is open";
        }
        open = g.getClass();
      }
      else if (open != g.getClass()) {
        error = g + " without a BEGIN";
      }
      else if (phase != Phase.UPDATE) {
        open = null;
      }
    }

    private static Phase phaseOf(Gesture g) {
      if (g instanceof Gesture.LongPress lp) {
        return lp.phase();
      }
      if (g instanceof Gesture.Drag d) {
        return d.phase();
      }
      if (g instanceof Gesture.Pan p) {
        return p.phase();
      }
      if (g instanceof Gesture.Pinch p) {
        return p.phase();
      }
      return null;
    }
  }

  private static Script randomScript(Random rnd) {
    final Script s = script();
    long t = 0;
    final int n = 1 + rnd.nextInt(60);
    for (int i = 0; i < n; i++) {
      t += rnd.nextInt(300);
      final int id = rnd.nextInt(4);
      final double x = rnd.nextInt(300);
      final double y = rnd.nextInt(300);
      final int op = rnd.nextInt(100);
      if (op < 30) {
        s.down(id, x, y, rnd.nextBoolean()).at(t);
      }
      else if (op < 60) {
        s.move(id, x, y).at(t);
      }
      else if (op < 70) {
        s.move(id, x, y, rnd.nextBoolean()).at(t);
      }
      else if (op < 80) {
        s.up(id).at(t);
      }
      else if (op < 88) {
        s.up(id, x, y, rnd.nextBoolean()).at(t);
      }
      else if (op < 92) {
        s.cancel().at(t);
      }
      else {
        s.tick(t + rnd.nextInt(800));
      }
    }
    return s.cancel().at(t + 1000);
  }

  @Test
  public void randomSequencesNeverThrowAndCloseEveryBegin() {
    for (long seed = 0; seed < 2000; seed++) {
      final long fSeed = seed;
      final Script s = randomScript(new Random(seed));
      final PairingChecker checker = new PairingChecker();
      final GestureRecognizer rec = new GestureRecognizer(GestureConfig.defaults(), checker);
      assertDoesNotThrow(() -> s.play(rec::onEvent, rec::onTick), () -> "seed " + fSeed);
      assertNull(checker.error, () -> "seed " + fSeed + ": " + checker.error);
      assertNull(checker.open, () -> "seed " + fSeed + ": open at the end");
    }
  }
}
