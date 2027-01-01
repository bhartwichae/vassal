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
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.AWTError;
import java.awt.AWTEvent;
import java.awt.Dialog;
import java.awt.Window;
import java.awt.dnd.DragSourceContext;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.JPanel;

import VASSAL.touch.api.TouchEvent;
import VASSAL.touch.api.TouchPoint;
import VASSAL.touch.api.TouchSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Linux Tier 1: DESIGN.md §3, §5.1, §5.2, §5.4, §5.5 and DECISIONS.md "2027-01-01: Tier 1 listens through the toolkit, and
 * when its finger ends (Phase 5)" (cited as "Tier 1 entry, item n").
 *
 * <p>Preconditions (Tier 1 entry): the sinks do not throw, and delivery is made during the call that causes it. The methods are
 * called on one thread, the test's, which stands for the event thread.</p>
 */
public class LinuxEmulatedPointerSourceTest {

  /** An event and the sink that got it. */
  private record Got(String sink, TouchEvent event) { }

  private final FakeAwt awt = new FakeAwt();
  private final LinuxEmulatedPointerSource source = new LinuxEmulatedPointerSource(awt);
  private final List<Got> log = new ArrayList<>();
  private final List<TouchSource.Availability> failures = new ArrayList<>();

  private final Window windowA = window();
  private final Window windowB = window();
  private final JPanel paneA = paneIn(windowA);
  private final JPanel paneB = paneIn(windowB);

  private Consumer<TouchEvent> sink(String name) {
    return e -> log.add(new Got(name, e));
  }

  private void startAndAttach() {
    source.start(failures::add);
    source.attach(windowA, sink("A"));
    source.attach(windowB, sink("B"));
  }

  @BeforeEach
  public void setUp() {
    awt.now = 1_000;
  }

  /** DECISIONS Tier 1 entry (the source only watches) and Javadoc of the class: no mouse event is consumed, in any test. */
  @AfterEach
  public void noMouseEventWasConsumed() {
    for (final MouseEvent e : awt.dispatched) {
      assertFalse(e.isConsumed(), () -> "consumed: " + e.paramString());
    }
    assertTrue(failures.isEmpty(), () -> "onFailure was called: " + failures);
  }

  private static Got got(String sink, TouchEvent.Type type, int x, int y, long time) {
    return new Got(sink, new TouchEvent(type, type == TouchEvent.Type.CANCEL ? -1 : 0,
      List.of(new TouchPoint(0, x, y, true)), time));
  }

  private static Got down(String sink, int x, int y, long time) {
    return got(sink, TouchEvent.Type.DOWN, x, y, time);
  }

  private static Got move(String sink, int x, int y, long time) {
    return got(sink, TouchEvent.Type.MOVE, x, y, time);
  }

  private static Got up(String sink, int x, int y, long time) {
    return got(sink, TouchEvent.Type.UP, x, y, time);
  }

  private static Got cancel(String sink, int x, int y, long time) {
    return got(sink, TouchEvent.Type.CANCEL, x, y, time);
  }

  private void assertLog(Got... expected) {
    assertEquals(List.of(expected), log);
  }

  // identity and probe

  /** DESIGN.md §3 and §5.1, row "Linux Tier 1": id and priority 100. DECISIONS 2026-12-29 and the constructor's Javadoc: creation does no work. */
  @Test
  public void idPriorityAndCreationWithoutWork() {
    assertEquals(0, awt.calls);
    assertEquals("linux-emulated", source.id());
    assertEquals(100, source.priority());
  }

  /** DESIGN.md §5.1, row "Linux Tier 1": available when the toolkit is XToolkit. */
  @Test
  public void availableOnXToolkit() {
    final TouchSource.Availability a = source.probe();

    assertTrue(a.available());
    assertEquals(TouchSource.Reason.NONE, a.reason());
  }

  /** DESIGN.md §5.4: WLToolkit gives UNSUPPORTED_TOOLKIT with this detail. */
  @Test
  public void unsupportedOnWlToolkit() {
    awt.toolkit = () -> "sun.awt.wl.WLToolkit";

    assertEquals(TouchSource.Availability.no(TouchSource.Reason.UNSUPPORTED_TOOLKIT, "WLToolkit has no wl_touch support"),
      source.probe());
  }

  private void assertUnsupported(String toolkit) {
    awt.toolkit = () -> toolkit;

    final TouchSource.Availability a = source.probe();

    assertFalse(a.available());
    assertEquals(TouchSource.Reason.UNSUPPORTED_TOOLKIT, a.reason());
    assertTrue(a.detail().contains(toolkit), a.detail());
  }

  /** DESIGN.md §5.1: only XToolkit is available. That the detail names the class is asked by the task, not by the spec. */
  @Test
  public void unsupportedOnHeadlessToolkit() {
    assertUnsupported("sun.awt.HeadlessToolkit");
  }

  /** DESIGN.md §5.3: Tier 1 does not claim Windows. The class name in the detail is asked by the task, not by the spec. */
  @Test
  public void unsupportedOnWindowsToolkit() {
    assertUnsupported("sun.awt.windows.WToolkit");
  }

  private void assertFailedProbe() {
    final TouchSource.Availability a = assertDoesNotThrow(source::probe);

    assertFalse(a.available());
    assertEquals(TouchSource.Reason.FAILED, a.reason());
  }

  /** DECISIONS Tier 1 entry, item 7: a toolkit that cannot be created is FAILED. */
  @Test
  public void runtimeExceptionFromTheToolkitIsFailed() {
    awt.toolkit = () -> {
      throw new IllegalStateException("no toolkit");
    };
    assertFailedProbe();
  }

  /** DECISIONS Tier 1 entry, item 7: a toolkit that cannot be created is FAILED. */
  @Test
  public void awtErrorFromTheToolkitIsFailed() {
    awt.toolkit = () -> {
      throw new AWTError("cannot connect to the X server");
    };
    assertFailedProbe();
  }

  /** DECISIONS Tier 1 entry, item 7: a toolkit that cannot be created is FAILED. */
  @Test
  public void noClassDefFoundErrorFromTheToolkitIsFailed() {
    awt.toolkit = () -> {
      throw new NoClassDefFoundError("sun/awt/X11/XToolkit");
    };
    assertFailedProbe();
  }

  /** DESIGN.md §3: probe has no side effects. */
  @Test
  public void probeRegistersNoListener() {
    source.probe();

    assertTrue(awt.eventListeners.isEmpty());
    assertTrue(awt.dragListeners.isEmpty());
  }

  // lifecycle

  private void assertNothingRegistered() {
    assertTrue(awt.eventListeners.isEmpty(), "event listener registered");
    assertTrue(awt.dragListeners.isEmpty(), "drag listener registered");
  }

  /** DESIGN.md §5.5 rules 1 and 2, Tier 1 entry, item 1: nothing before start, then mouse and motion masks only, and no keys. */
  @Test
  public void startRegistersMouseAndMotionListenerAndDragListener() {
    assertNothingRegistered();

    source.start(failures::add);

    assertEquals(1, awt.eventListeners.size());
    assertEquals(AWTEvent.MOUSE_EVENT_MASK | AWTEvent.MOUSE_MOTION_EVENT_MASK, awt.eventListeners.get(0).mask);
    assertEquals(1, awt.dragListeners.size());
  }

  /** DESIGN.md §3: stop undoes start. */
  @Test
  public void stopRemovesBothListeners() {
    startAndAttach();

    source.stop();

    assertNothingRegistered();
  }

  /** DESIGN.md §3, Javadoc of TouchSource.stop: idempotent. */
  @Test
  public void stopTwice() {
    startAndAttach();
    source.stop();

    assertDoesNotThrow(source::stop);

    assertNothingRegistered();
    assertLog();
  }

  /** DESIGN.md §3: stop is idempotent, also without a start. */
  @Test
  public void stopWithoutStart() {
    assertDoesNotThrow(source::stop);

    assertNothingRegistered();
  }

  /** Tier 1 entry, item 7: start while probe is not available throws. */
  @Test
  public void startWhenUnavailableThrows() {
    awt.toolkit = () -> "sun.awt.wl.WLToolkit";

    assertThrows(IllegalStateException.class, () -> source.start(failures::add));

    assertNothingRegistered();
  }

  /** Tier 1 entry, item 7: start while started throws, and adds nothing. */
  @Test
  public void startTwiceThrows() {
    source.start(failures::add);

    assertThrows(IllegalStateException.class, () -> source.start(failures::add));

    assertEquals(1, awt.eventListeners.size());
    assertEquals(1, awt.dragListeners.size());
  }

  /** Tier 1 entry, item 7: attach before start throws. */
  @Test
  public void attachBeforeStartThrows() {
    assertThrows(IllegalStateException.class, () -> source.attach(windowA, sink("A")));
  }

  /** Javadoc of LinuxEmulatedPointerSource.attach (not in the spec): attach after stop throws, as the source is not started. */
  @Test
  public void attachAfterStopThrows() {
    source.start(failures::add);
    source.stop();

    assertThrows(IllegalStateException.class, () -> source.attach(windowA, sink("A")));
  }

  /** Tier 1 entry, item 7: attach of an attached window is detach then attach; the finger gets a CANCEL on the old sink. */
  @Test
  public void attachAgainWithTheFingerDown() {
    startAndAttach();
    awt.press(paneA, 200, 150);
    awt.now = 2_000;

    source.attach(windowA, sink("A2"));

    awt.now = 3_000;
    awt.drag(paneA, 210, 150);
    awt.release(paneA, 210, 150);
    awt.now = 4_000;
    awt.press(paneA, 220, 160);

    assertLog(down("A", 200, 150, 1_000), cancel("A", 200, 150, 2_000), down("A2", 220, 160, 4_000));
  }

  /** Tier 1 entry, item 7: attach again without a finger sends the old sink nothing, then only the new sink gets events. */
  @Test
  public void attachAgainWithoutAFinger() {
    startAndAttach();

    source.attach(windowA, sink("A2"));
    awt.press(paneA, 200, 150);
    awt.release(paneA, 200, 150);

    assertLog(down("A2", 200, 150, 1_000), up("A2", 200, 150, 1_000));
  }

  /** Tier 1 entry, item 7: detach of an unknown window does nothing, also with a finger down. */
  @Test
  public void detachOfAnUnknownWindow() {
    startAndAttach();
    awt.press(paneA, 200, 150);

    assertDoesNotThrow(() -> source.detach(window()));
    awt.release(paneA, 200, 150);

    assertLog(down("A", 200, 150, 1_000), up("A", 200, 150, 1_000));
  }

  /** Javadoc of LinuxEmulatedPointerSource.start (not in the spec): stop removes what a start that threw had added. */
  @Test
  public void stopAfterAFailedStartRemovesWhatWasAdded() {
    awt.dragListenerFailure = new UnsupportedOperationException("no drag and drop here");
    final RuntimeException thrown = assertThrows(RuntimeException.class, () -> source.start(failures::add));
    // not the stub's own exception: the one from Awt reached the caller (DESIGN.md §3, row "Failure after start")
    assertEquals("no drag and drop here", rootOf(thrown).getMessage());

    source.stop();

    assertNothingRegistered();
  }

  private static Throwable rootOf(Throwable t) {
    Throwable root = t;
    while (root.getCause() != null) {
      root = root.getCause();
    }
    return root;
  }

  /** Javadoc of LinuxEmulatedPointerSource.start (not in the spec): onFailure is never called. Checked after every test too. */
  @Test
  public void onFailureIsNeverCalled() {
    startAndAttach();
    final DragSourceContext dsc = dragContext();
    awt.press(paneA, 200, 150);
    awt.dragMouseMoved(dsc);
    awt.dragDropEnd(dsc);
    awt.press(paneB, 300, 150);
    source.detach(windowB);
    source.stop();

    assertTrue(failures.isEmpty());
  }

  // mapping

  /** DESIGN.md §5.2 and §3 rows "Time", "Touch id", "pointerEmulated": DOWN, MOVE, UP, id 0, screen position, time of receipt. */
  @Test
  public void buttonOnePressDragReleaseAreDownMoveUp() {
    startAndAttach();

    awt.now = 5_000;
    awt.press(paneA, 200, 150);
    awt.now = 6_000;
    awt.drag(paneA, 230, 170);
    awt.now = 7_000;
    awt.release(paneA, 240, 180);

    // local coordinates and getWhen() differ from these values
    assertLog(down("A", 200, 150, 5_000), move("A", 230, 170, 6_000), up("A", 240, 180, 7_000));
  }

  // nothing for

  /** Tier 1 entry, item 3: button 1 only. */
  @Test
  public void buttonsTwoAndThreeGiveNothing() {
    startAndAttach();

    awt.send(paneA, MouseEvent.MOUSE_PRESSED, InputEvent.BUTTON2_DOWN_MASK, MouseEvent.BUTTON2, 200, 150);
    awt.send(paneA, MouseEvent.MOUSE_RELEASED, 0, MouseEvent.BUTTON2, 200, 150);
    awt.send(paneA, MouseEvent.MOUSE_PRESSED, InputEvent.BUTTON3_DOWN_MASK, MouseEvent.BUTTON3, 200, 150);
    awt.send(paneA, MouseEvent.MOUSE_RELEASED, 0, MouseEvent.BUTTON3, 200, 150);

    assertLog();
  }

  /** DESIGN.md §5.2: only button-1 PRESSED, DRAGGED and RELEASED are turned into touch events. */
  @Test
  public void movedWheelClickedEnteredExitedGiveNothing() {
    startAndAttach();

    awt.send(paneA, MouseEvent.MOUSE_ENTERED, 0, MouseEvent.NOBUTTON, 200, 150);
    awt.send(paneA, MouseEvent.MOUSE_MOVED, 0, MouseEvent.NOBUTTON, 201, 150);
    awt.wheel(paneA, 201, 150);
    awt.send(paneA, MouseEvent.MOUSE_CLICKED, 0, MouseEvent.BUTTON1, 201, 150);
    awt.send(paneA, MouseEvent.MOUSE_EXITED, 0, MouseEvent.NOBUTTON, 202, 150);

    assertLog();
  }

  /** DESIGN.md §5.2: MOVED, CLICKED, ENTERED, EXITED and the wheel add nothing while the finger is down either. */
  @Test
  public void otherEventsWhileDownGiveNothing() {
    startAndAttach();
    awt.press(paneA, 200, 150);

    awt.send(paneA, MouseEvent.MOUSE_EXITED, InputEvent.BUTTON1_DOWN_MASK, MouseEvent.NOBUTTON, 200, 150);
    awt.send(paneA, MouseEvent.MOUSE_ENTERED, InputEvent.BUTTON1_DOWN_MASK, MouseEvent.NOBUTTON, 200, 150);
    awt.wheel(paneA, 200, 150);
    awt.release(paneA, 200, 150);
    awt.send(paneA, MouseEvent.MOUSE_CLICKED, 0, MouseEvent.BUTTON1, 200, 150);

    assertLog(down("A", 200, 150, 1_000), up("A", 200, 150, 1_000));
  }

  /** Tier 1 entry, item 3: DRAGGED counts only if button 1 is in getModifiersEx(). */
  @Test
  public void draggedWithoutButtonOneGivesNothing() {
    startAndAttach();
    awt.press(paneA, 200, 150);

    awt.send(paneA, MouseEvent.MOUSE_DRAGGED, InputEvent.BUTTON3_DOWN_MASK, MouseEvent.NOBUTTON, 230, 170);

    assertLog(down("A", 200, 150, 1_000));
  }

  /** Tier 1 entry, item 3: button 1 only, so a release with NOBUTTON does not end the finger. */
  @Test
  public void releaseWithNoButtonGivesNothing() {
    startAndAttach();
    awt.press(paneA, 200, 150);

    awt.send(paneA, MouseEvent.MOUSE_RELEASED, 0, MouseEvent.NOBUTTON, 200, 150);
    awt.release(paneA, 200, 150);

    assertLog(down("A", 200, 150, 1_000), up("A", 200, 150, 1_000));
  }

  /** DESIGN.md §5.2 and §5.5 rule 1: only events inside an attached window count. */
  @Test
  public void eventsInAWindowThatIsNotAttachedGiveNothing() {
    startAndAttach();
    final Window other = window();
    final JPanel pane = paneIn(other);

    awt.press(pane, 200, 150);
    awt.drag(pane, 210, 150);
    awt.release(pane, 210, 150);

    assertLog();
  }

  /** DESIGN.md §5.2: a component in no window is in no attached window. */
  @Test
  public void eventsOnAComponentInNoWindowGiveNothing() {
    startAndAttach();
    final JPanel orphan = new JPanel();

    awt.press(orphan, 200, 150);
    awt.drag(orphan, 210, 150);
    awt.release(orphan, 210, 150);

    assertLog();
  }

  // windows

  /** DESIGN.md §3, row "Which window": each touch goes only to the sink of its window. */
  @Test
  public void eachWindowHasItsOwnSink() {
    startAndAttach();

    awt.press(paneA, 200, 150);
    awt.release(paneA, 200, 150);
    awt.press(paneB, 300, 160);
    awt.drag(paneB, 310, 160);
    awt.release(paneB, 310, 160);

    assertLog(down("A", 200, 150, 1_000), up("A", 200, 150, 1_000),
      down("B", 300, 160, 1_000), move("B", 310, 160, 1_000), up("B", 310, 160, 1_000));
  }

  /** Tier 1 entry, item 2: "the nearest Window at or above its component, the component included". */
  @Test
  public void theWindowItselfAndNestedComponentsCount() {
    startAndAttach();
    final JPanel nested = new JPanel(null) {
      private static final long serialVersionUID = 1L;
    };
    final JPanel outer = paneIn(windowB);
    outer.add(nested);

    awt.press(windowA, 200, 150);
    awt.release(windowA, 200, 150);
    awt.press(nested, 300, 150);
    awt.release(nested, 300, 150);

    assertLog(down("A", 200, 150, 1_000), up("A", 200, 150, 1_000),
      down("B", 300, 150, 1_000), up("B", 300, 150, 1_000));
  }

  /** Tier 1 entry, item 2: a dialog owned by a map window is a window of its own. */
  @Test
  public void anOwnedDialogIsAWindowOfItsOwn() {
    startAndAttach();
    final Dialog dialog = FakeAwt.dialogOf(windowA);
    final JPanel inDialog = paneIn(dialog);

    awt.press(inDialog, 200, 150);
    awt.drag(inDialog, 210, 150);
    awt.release(inDialog, 210, 150);
    awt.press(dialog, 200, 150);
    awt.release(dialog, 200, 150);

    assertLog();
  }

  /** DESIGN.md §3, detach: nothing after it. */
  @Test
  public void eventsOfADetachedWindowGiveNothing() {
    startAndAttach();
    source.detach(windowA);

    awt.press(paneA, 200, 150);
    awt.drag(paneA, 210, 150);
    awt.release(paneA, 210, 150);
    awt.press(paneB, 300, 150);

    assertLog(down("B", 300, 150, 1_000));
  }

  // finger states: Tier 1 entry, items 3 and 4

  /** Item 4: a second button-1 press gives CANCEL, then DOWN, with the last position and the time of sending. */
  @Test
  public void secondPressInTheSameWindowCancelsThenDowns() {
    startAndAttach();
    awt.press(paneA, 200, 150);
    awt.drag(paneA, 210, 155);
    awt.now = 2_000;

    awt.press(paneA, 400, 300);
    awt.release(paneA, 400, 300);

    assertLog(down("A", 200, 150, 1_000), move("A", 210, 155, 1_000),
      cancel("A", 210, 155, 2_000), down("A", 400, 300, 2_000), up("A", 400, 300, 2_000));
  }

  /** Item 4: across two windows the old one gets the CANCEL and the new one the DOWN. */
  @Test
  public void secondPressInAnotherWindowCancelsTheOldAndDownsTheNew() {
    startAndAttach();
    awt.press(paneA, 200, 150);
    awt.now = 2_000;

    awt.press(paneB, 400, 300);
    awt.drag(paneB, 410, 300);

    assertLog(down("A", 200, 150, 1_000), cancel("A", 200, 150, 2_000), down("B", 400, 300, 2_000),
      move("B", 410, 300, 2_000));
  }

  /** Item 4 and DESIGN.md §3: without a finger down there is nothing to move or lift. */
  @Test
  public void releaseAndDragWithoutAFingerGiveNothing() {
    startAndAttach();

    awt.release(paneA, 200, 150);
    awt.drag(paneA, 210, 150);

    assertLog();
  }

  /** Item 4: after a CANCEL the finger is gone, so a later drag and release give nothing. */
  @Test
  public void releaseAndDragAfterACancelGiveNothing() {
    startAndAttach();
    awt.press(paneA, 200, 150);
    awt.dragMouseMoved(dragContext());

    awt.drag(paneA, 210, 150);
    awt.release(paneA, 210, 150);

    assertLog(down("A", 200, 150, 1_000), cancel("A", 200, 150, 1_000));
  }

  /** Item 3: button 3 while button 1 is down changes nothing. */
  @Test
  public void buttonThreeWhileDownGivesNothing() {
    startAndAttach();
    awt.press(paneA, 200, 150);
    final int both = InputEvent.BUTTON1_DOWN_MASK | InputEvent.BUTTON3_DOWN_MASK;

    awt.send(paneA, MouseEvent.MOUSE_PRESSED, both, MouseEvent.BUTTON3, 200, 150);
    awt.send(paneA, MouseEvent.MOUSE_RELEASED, InputEvent.BUTTON1_DOWN_MASK, MouseEvent.BUTTON3, 200, 150);
    awt.drag(paneA, 220, 150);
    awt.release(paneA, 220, 150);

    assertLog(down("A", 200, 150, 1_000), move("A", 220, 150, 1_000), up("A", 220, 150, 1_000));
  }

  /** DESIGN.md §3, row "Which window": the finger stays with its window although it leaves it; the UP is where it is. */
  @Test
  public void releaseOutsideTheWindowIsAnUpThere() {
    startAndAttach();
    awt.press(paneA, 200, 150);

    awt.drag(paneA, 20, 10);
    awt.release(paneA, 5, 2);

    assertLog(down("A", 200, 150, 1_000), move("A", 20, 10, 1_000), up("A", 5, 2, 1_000));
  }

  /** Item 3: an event in another window than the finger's gives nothing. */
  @Test
  public void eventsInAnotherWindowThanTheFingersGiveNothing() {
    startAndAttach();
    final JPanel unattached = paneIn(window());
    awt.press(paneA, 200, 150);

    awt.drag(paneB, 300, 150);
    awt.release(paneB, 300, 150);
    awt.press(unattached, 500, 150);
    awt.release(paneA, 200, 150);

    assertLog(down("A", 200, 150, 1_000), up("A", 200, 150, 1_000));
  }

  /** Item 4: the first dragMouseMoved cancels, with the last position and the time of sending. */
  @Test
  public void dragMouseMovedCancels() {
    startAndAttach();
    awt.press(paneA, 200, 150);
    awt.drag(paneA, 215, 150);
    awt.now = 2_000;

    awt.dragMouseMoved(dragContext());

    assertLog(down("A", 200, 150, 1_000), move("A", 215, 150, 1_000), cancel("A", 215, 150, 2_000));
  }

  /** Item 4: dragDropEnd cancels if it is the first notification of its drag. */
  @Test
  public void dragDropEndAloneCancels() {
    startAndAttach();
    awt.press(paneA, 200, 150);
    awt.now = 2_000;

    awt.dragDropEnd(dragContext());

    assertLog(down("A", 200, 150, 1_000), cancel("A", 200, 150, 2_000));
  }

  /** Item 4: later notifications of the same drag are ignored. */
  @Test
  public void oneCancelPerDrag() {
    startAndAttach();
    final DragSourceContext dsc = dragContext();
    awt.press(paneA, 200, 150);

    awt.dragMouseMoved(dsc);
    awt.dragMouseMoved(dsc);
    awt.dragDropEnd(dsc);

    assertLog(down("A", 200, 150, 1_000), cancel("A", 200, 150, 1_000));
  }

  /** Item 4: "dragDropEnd can come after the next finger is down"; it does not cancel that finger. */
  @Test
  public void lateNotificationOfACancelledDragDoesNotCancelTheNextFinger() {
    startAndAttach();
    final DragSourceContext dsc = dragContext();
    awt.press(paneA, 200, 150);
    awt.dragMouseMoved(dsc);
    awt.press(paneB, 300, 150);

    awt.dragMouseMoved(dsc);
    awt.dragDropEnd(dsc);
    awt.release(paneB, 300, 150);

    assertLog(down("A", 200, 150, 1_000), cancel("A", 200, 150, 1_000),
      down("B", 300, 150, 1_000), up("B", 300, 150, 1_000));
  }

  /** Item 4: "the first" notification of a drag counts even if no finger was down then; later ones are ignored. */
  @Test
  public void dragFirstSeenWithoutAFingerDoesNotCancelALaterFinger() {
    startAndAttach();
    final DragSourceContext dsc = dragContext();
    awt.dragMouseMoved(dsc);
    awt.press(paneA, 200, 150);

    awt.dragDropEnd(dsc);
    awt.release(paneA, 200, 150);

    assertLog(down("A", 200, 150, 1_000), up("A", 200, 150, 1_000));
  }

  /** Item 4: "of each drag": another DragSourceContext cancels again. */
  @Test
  public void aSecondDragCancelsAgain() {
    startAndAttach();
    final DragSourceContext first = dragContext();
    awt.press(paneA, 200, 150);
    awt.dragMouseMoved(first);
    awt.dragDropEnd(first);
    awt.press(paneA, 300, 150);

    awt.dragMouseMoved(dragContext());

    assertLog(down("A", 200, 150, 1_000), cancel("A", 200, 150, 1_000),
      down("A", 300, 150, 1_000), cancel("A", 300, 150, 1_000));
  }

  /** Item 4 and DESIGN.md §3: a CANCEL only if there is a touch to cancel. */
  @Test
  public void dragNotificationsWithoutAFingerGiveNothing() {
    startAndAttach();
    final DragSourceContext dsc = dragContext();

    awt.dragMouseMoved(dsc);
    awt.dragDropEnd(dsc);
    awt.dragDropEnd(dragContext());

    assertLog();
  }

  /** Item 4 and DESIGN.md §3, detach: one CANCEL with the last position and the current time, then nothing. */
  @Test
  public void detachOfTheFingersWindowCancels() {
    startAndAttach();
    awt.press(paneA, 200, 150);
    awt.drag(paneA, 215, 160);
    awt.now = 9_000;

    source.detach(windowA);
    source.detach(windowA);
    awt.release(paneA, 215, 160);
    source.stop();

    assertLog(down("A", 200, 150, 1_000), move("A", 215, 160, 1_000), cancel("A", 215, 160, 9_000));
  }

  /** Item 4 and DESIGN.md §3: stop is like detach for every window; a second stop sends nothing. */
  @Test
  public void stopWithTheFingerDownCancelsOnce() {
    startAndAttach();
    awt.press(paneB, 300, 150);
    awt.drag(paneB, 320, 170);
    awt.now = 9_000;

    source.stop();
    source.stop();

    assertLog(down("B", 300, 150, 1_000), move("B", 320, 170, 1_000), cancel("B", 320, 170, 9_000));
  }

  /** DESIGN.md §3, detach: only that window's sink is cancelled, and only if its window has the touch. */
  @Test
  public void detachOfAnotherWindowSendsNoCancel() {
    startAndAttach();
    awt.press(paneA, 200, 150);

    source.detach(windowB);
    awt.release(paneA, 200, 150);

    assertLog(down("A", 200, 150, 1_000), up("A", 200, 150, 1_000));
  }
}
