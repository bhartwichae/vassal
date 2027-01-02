# Touch support: design (Phase 2)

Status: **Approved** (2026-12-29). Phase 3 starts only after the human approves this document.
Amended after approval, each through a DECISIONS.md entry: §2 the layer table and rule 2 (reflection ban, then narrowed to core Java with a ban list set by the threat
model in §2), the new rule 9, the §4 row "Down, LongPressed | UP beyond slop" and the §4 property tests (their preconditions). The human accepted these amendments on 2026-12-30.
After Phase 4a (2026-12-30, accepted by the human): §6 the pinch row (centring, DECISIONS "Pinch keeps the map point under the fingers") and
the N1 result; §9 rows N1, N6 and N9 answered.
For Phase 4b (2026-12-31, accepted by the human with the 4b plan): §5.1 last bullet, and §6 the bridge rules and the drag seam, each a pointer to its DECISIONS.md entry; §6 the long press on empty space, corrected.
After the security review (2027-01-01, accepted by the human; SECURITY_FINDINGS.md SEC-1 to SEC-4, and three DECISIONS.md entries of that date): §2 threat
model, §3 `TouchSource` and three table rows, §5.1 last bullet and the Tier 2 row, §5.2 Tier 2, the new §5.5, §6 "Which map a touch belongs to", §9 row N10, §10 row 5.
With the 5a plan (2027-01-01, accepted by the human; three DECISIONS.md entries of that date): §5.1 the Tier 1 row, §5.2 how Tier 1 listens and when its finger ends,
§6 the precondition of check 2, §10 the column "Java above 17?".
After the 5b hardware runs (2027-01-02, **proposed, waits for the human**; DECISIONS "XI2 beside AWT"): §5.2 Tier 2, §5.5 native code rules 2 and 5, §6 N2, §9 rows U1, U2, U4, N2, N3 and N10.
Sources: `CLAUDE.md`, `DECISIONS.md` (Phase 1 entry 2026-12-12 and the Phase 2 entries), `CODEBASE_MAP.md` (CM),
`TEST_BASELINE.md` (TB). Abbreviations: M = `vassal-app/src/main/java/VASSAL`, MM = `M/build/module/map`,
T = `vassal-app/src/test/java/VASSAL`. **UNVERIFIED** marks a claim that no test or hardware run has checked yet.

## 1. Goals and non-goals

| Goals | Non-goals (for now) |
|---|---|
| Touch is opt-in: one global preference, **off by default**. | macOS adapter (it would be one more adapter package later). |
| With touch off, nothing changes: no listener, no source started, no thread. | Pen and stylus as a separate input kind. |
| Windows and Linux (Xorg, and XWayland with XToolkit) first. | Touch under WLToolkit (impossible today, see §5.4). |
| Gestures: tap, double-tap, long press, one-finger drag, two-finger pan, pinch. | Fixing HiDPI rendering (Phase 1 unknown 4 is tracked, not solved). |
| Adding an OS means adding one adapter package (plus one services line, §2). | New VASSAL gestures (rotation, three-finger actions). |

## 2. Layers and package layout

All touch code lives inside `vassal-app`, as packages (decision 2026-12-29 "Packages, not Maven modules").

| Layer | Package | May depend on |
|---|---|---|
| api | `VASSAL.touch.api` | `java.lang`, `java.util`, `java.util.function` (rule 1) |
| gesture | `VASSAL.touch.gesture` | api, `java.lang`, `java.util`, `java.util.function` (rule 2) |
| platform | `VASSAL.touch.platform.<os>` (`linux`, `windows`, later `mac`) and `VASSAL.touch.platform.awt` (shared AWT helpers) | api, `java.base`, `java.desktop` (AWT), JNA (Tier 2 only) |
| integration | `VASSAL.touch.integration` | api, gesture, VASSAL internals, AWT/Swing; platform only through `ServiceLoader<TouchSource>` |

Dependencies point downward only: integration -> gesture -> api, and platform -> api.
Adapters are registered in `vassal-app/src/main/resources/META-INF/services/VASSAL.touch.api.TouchSource`, one line each.
That line is the only file outside the new adapter package that a new OS touches.

**Enforcement:** `T/touch/TouchArchitectureTest.java` (vassal-app, ArchUnit with JUnit 5, test scope). One rule per line:

1. `api` depends on nothing outside `java.lang`, `java.util`, `java.util.function`.
2. `gesture` depends only on `api` and the packages `java.lang`, `java.util` and `java.util.function` (not their subpackages). So it uses no `java.awt..`, `javax.swing..`, `VASSAL..` outside `VASSAL.touch.api`, `com.sun.jna..`, `sun..`, `jdk.internal..`, files, network or `java.time..`. In those packages it uses no `System`, `Thread`, `Timer`, `TimerTask`, `Date`, `Calendar` or `ServiceLoader` (nested classes included), and no `Class.forName`, `Class.newInstance` or `loadClass` on any `ClassLoader`. These are the classes a contributor might reach for to read a clock, start a thread, find adapters or load a class by name; other routes are accepted residuals (see the threat model below).
3. `platform..` uses no `VASSAL..` outside `VASSAL.touch.api` and `VASSAL.touch.platform..`.
4. `platform..` does not depend on `gesture`, `Gesture` or `GestureHandler`. A platform adapter cannot see gesture types, so it cannot contain gesture logic.
5. `platform.<os>` packages do not depend on each other. Each may use `platform.awt`.
6. Only `integration` depends on VASSAL internals (`VASSAL..` outside `VASSAL.touch..`).
7. No upward dependency: `api` does not depend on gesture, platform or integration; `gesture` does not depend on platform or integration; nothing in `VASSAL.touch..` except `integration` is referenced from outside `VASSAL.touch..`.
8. `com.sun.jna..` is used only in `platform..`.
9. `integration` depends on no class in `platform..`: it finds adapters only through `ServiceLoader<TouchSource>`.

**Threat model:** the rules catch accidental or convenient misuse by an honest contributor, not a deliberate bypass; code review catches
that. A ban is added for a class such a contributor might plausibly use. Known routes left open on purpose are listed in DECISIONS.md
(entry "Threat model for the layer rules"). This is not a security threat model: what a source may see and do to the process is in §5.5, and security
reviews are the job of the `security-reviewer` agent, with results in SECURITY_FINDINGS.md.

**A failing rule means the change is wrong, not the test.** A rule may only change through a new DECISIONS.md entry.

## 3. The api types

Java 17 records and interfaces, immutable, no behaviour beyond validation
(decision 2026-12-29 "Touch coordinates, time and the pointerEmulated flag").

```java
package VASSAL.touch.api;

/** One finger. x, y: screen coordinates in AWT logical pixels (same space as MouseEvent.getXOnScreen()). */
public record TouchPoint(int id, double x, double y, boolean pointerEmulated) { }

public record TouchEvent(Type type, int changedId, List<TouchPoint> points, long timeNanos) {
  public enum Type { DOWN, MOVE, UP, CANCEL }
  // Compact constructor: points = List.copyOf(points); changedId must be in points (for UP, with its last position).
  // All points belong to the window whose sink gets the event (see attach).
  // CANCEL: every active touch of that window is cancelled (window lost, OS took over the touch); changedId = -1.
}

public sealed interface Gesture {
  enum Phase { BEGIN, UPDATE, END, CANCEL }
  long timeNanos();
  boolean pointerEmulated();       // true if any finger in the gesture was already delivered to Swing as mouse events
  record Tap(double x, double y, long timeNanos, boolean pointerEmulated) implements Gesture { }
  record DoubleTap(double x, double y, long timeNanos, boolean pointerEmulated) implements Gesture { }
  record LongPress(Phase phase, double x, double y, long timeNanos, boolean pointerEmulated) implements Gesture { }
  record Drag(Phase phase, double startX, double startY, double x, double y, long timeNanos,
              boolean pointerEmulated) implements Gesture { }
  record Pan(Phase phase, double dx, double dy, double centroidX, double centroidY, long timeNanos,
             boolean pointerEmulated) implements Gesture { }          // dx, dy: change since the last Pan event
  record Pinch(Phase phase, double scale, double centroidX, double centroidY, long timeNanos,
               boolean pointerEmulated) implements Gesture { }        // scale: span now / span at BEGIN
}

@FunctionalInterface
public interface GestureHandler { void onGesture(Gesture gesture); }

public interface TouchSource {
  enum Reason { NONE, UNSUPPORTED_OS, UNSUPPORTED_TOOLKIT, NO_TOUCH_DEVICE, NATIVE_LIBRARY_MISSING, FAILED }
  record Availability(boolean available, Reason reason, String detail) {
    public static Availability yes() { return new Availability(true, Reason.NONE, ""); }
    public static Availability no(Reason reason, String detail) { return new Availability(false, reason, detail); }
  }
  String id();                          // for example "linux-emulated", "linux-xi2"
  int priority();                       // higher wins among available sources
  Availability probe();                 // cheap, no side effects, any thread
  void start(Consumer<Availability> onFailure); // IllegalStateException if probe() is not available
  void attach(Object awtWindow, Consumer<TouchEvent> sink); // a java.awt.Window that shows a map; sink gets only touches that the OS
                                        // delivered to that window; may be called for several windows
  void detach(Object awtWindow);        // sends CANCEL to that window's sink if it has active touches
  void stop();                          // idempotent; like detach for every window
}
```

| Question | Decision | Reason |
|---|---|---|
| Records or classes | Records, a sealed `Gesture` | Immutable values, built-in `equals`, so tests compare them directly. Java 17 (pom.xml:47). |
| Coordinate space | `double` screen coordinates in AWT logical pixels | Phase 1: Java `xOnScreen` matched XI2 root coordinates with scale 1.0 on Xorg and XWayland at 100% and 150%. The adapter converts native units to this space. With `sun.java2d.uiScale` set the relation is **UNVERIFIED** (Phase 1 unknown 4). |
| Screen to map | Integration only: `SwingUtilities.convertPointFromScreen` on the map view, then `Map.componentToMap` (M/build/module/Map.java:1590) | `componentToMap` ignores the OS scale; drawing code passes it in separately (Map.java:1413-1417). |
| Time | `long timeNanos` on the `System.nanoTime()` base; the source stamps on receipt if it cannot map the native clock | The recognizer never reads a clock (§4). Swing timers in integration use the same base. |
| Touch id | `int`, unique while that finger is down, may be reused afterwards | XI2 and Windows both give per-contact ids (Windows: **UNVERIFIED**). |
| `pointerEmulated` | Per point: the OS already sent this touch to Swing as mouse events | This is the rule that stops double handling (§6). |
| Threading | The source calls a `sink` or `onFailure` on any thread. Integration always re-posts with `SwingUtilities.invokeLater`. The recognizer and `GestureHandler` run only on the EDT. | One thread for recognizer state, timers and VASSAL calls; always posting keeps event order. |
| Lifecycle | `probe` -> `start(onFailure)` -> `attach(window, sink)` per map window -> `detach` -> `stop` | Maps can live in their own windows; integration attaches when a map view gets a window (HierarchyListener). |
| Which window | One sink per attached window. A touch belongs to the window that the OS delivered it to, from DOWN to UP; `points` holds only that window's touches | Integration need not guess which of several overlapping windows was touched (SEC-2), and a source has nowhere to send a touch from outside VASSAL (SEC-1). |
| Failure after `start` | The source calls `onFailure` at most once, with `available = false`, a reason and a detail. Before that it sends CANCEL where touches are active; after it, nothing more. Covers a failed `attach`: one window that cannot be attached fails the whole source | Otherwise touch is dead without a word, because a source with a lower priority is never tried (SEC-3). An exception from `start` or `attach` counts as the same failure. |
| Window type | `Object`, documented as `java.awt.Window` | api may use only core Java (rule 1); platform casts. |
| Unavailable | `probe()` returns `Availability.no(reason, detail)`. `Reason` is an enum, so integration turns it into a translated message; `detail` goes to the log only. | Platform cannot use VASSAL's `Resources` (rule 3). |

## 4. Gesture recognizer

`VASSAL.touch.gesture.GestureRecognizer` is pure Java, single-threaded and has no clock
(decision 2026-12-29 "Clock-free recognizer and its default thresholds").

```java
public final class GestureRecognizer {
  public GestureRecognizer(GestureConfig config, GestureHandler handler);
  public void onEvent(TouchEvent e);      // feed every event in order
  public void onTick(long nowNanos);      // call at or after nextDeadline()
  public OptionalLong nextDeadline();     // empty when no timer is needed
  public void reset();                    // like CANCEL, without emitting
}
public record GestureConfig(double tapSlopPx, double doubleTapDistancePx, long doubleTapIntervalMillis,
                            long longPressMillis, double pinchMinSpanChangePx, double panMinMovePx) {
  public static GestureConfig defaults();  // 20, 40, 400, 600, 20, 20
}
```

| Threshold | Default | Reason |
|---|---|---|
| `tapSlopPx` | 20 px | Phase 1 saw about 16 px of jitter in a tap or hold; recommendation was about 20 px. |
| `doubleTapDistancePx` | 40 px | The second tap landed 7 to 16 px from the first; 40 px leaves room on larger screens. |
| `doubleTapIntervalMillis` | 400 ms | Common desktop double-click range; not measured in Phase 1. |
| `longPressMillis` | 600 ms | The spike's 1.2 to 1.4 s was how long the finger was held, not a threshold. 600 ms is closer to OS defaults. |
| `pinchMinSpanChangePx`, `panMinMovePx` | 20 px each | The same scale as the tap slop. Whichever is passed first decides pan or pinch. |

States and transitions ("slop" = `tapSlopPx` from the down point):

| State | Event | Next state, gestures emitted |
|---|---|---|
| Idle | DOWN | Down; arm the long-press deadline |
| Down | MOVE beyond slop | Dragging; `Drag(BEGIN)`; disarm long press |
| Down | UP within slop | TapPending; `Tap` (emitted at once, not delayed); arm the double-tap deadline |
| Down | deadline (long press) | LongPressed; `LongPress(BEGIN)` |
| Down, Dragging, LongPressed | second DOWN | Multi; `Drag(CANCEL)` or `LongPress(CANCEL)` if one was active |
| Down, LongPressed | UP beyond slop | Handled as a MOVE to the UP position, then as the UP: Down gives `Drag(BEGIN)` and `Drag(END)`; LongPressed gives `LongPress(CANCEL)`, then Idle |
| Dragging | MOVE / UP | `Drag(UPDATE)` / `Drag(END)`, then Idle |
| LongPressed | MOVE within slop | Nothing (`LongPress` has no UPDATE) |
| LongPressed | MOVE beyond slop | Cancelled; `LongPress(CANCEL)` |
| LongPressed | UP within slop | Idle; `LongPress(END)` (integration acts on END) |
| TapPending | DOWN within distance and interval | Down, marked "second tap"; its UP emits `DoubleTap` instead of `Tap`, then Idle |
| TapPending | deadline or a DOWN too far away | Idle (a far DOWN is handled as a new Idle DOWN) |
| Multi | MOVE | First threshold passed decides: `Pan(BEGIN)` or `Pinch(BEGIN)`, then UPDATEs. Locked until fewer than 2 fingers. |
| Multi | UP leaving fewer than 2 fingers | `Pan(END)` / `Pinch(END)` if one began, nothing if neither did. The END is computed with the lifted finger at its UP position, so it includes any jump from the last MOVE. Cancelled until every finger is up (the last finger does not start a drag) |
| Multi | a third DOWN | Ignored; the first two fingers keep the gesture |
| any | CANCEL, `reset()` | Cancelled or Idle; the active gesture gets `CANCEL` (nothing for `reset()`) |
| Cancelled | last UP | Idle |

`Tap` is emitted before a possible `DoubleTap`, the way AWT reports clickCount 1 and then 2. A handler must accept
`Tap` followed by `DoubleTap`. The Phase 1 emulation hand-over (a second finger taking over emulation, with a position jump)
looks like UP plus DOWN to a Tier 1 source; the double-tap distance rule keeps it from becoming a double tap.

Values carried by each gesture (decided by the human on 2026-12-30, from the test-writer calibration in DECISIONS.md):
- `timeNanos` is the time of the event that caused the gesture. A gesture started by a deadline (`LongPress(BEGIN)`)
  carries the deadline, also when a late event fires it.
- `Tap` and `DoubleTap` carry their own DOWN point (for `DoubleTap`, the second DOWN), not the UP position.
- `Drag`: `startX`, `startY` are the DOWN point; `x`, `y` are the finger's position at that event (the MOVE or UP
  position, or the last known position for a `CANCEL`).
- `LongPress`: `x`, `y` are the finger's current position: its last known position at BEGIN and on a `CANCEL` from a
  second DOWN or a CANCEL event, the MOVE position on a `CANCEL` from a move beyond the slop, the UP position at END.
- `Pan` and `Pinch`: the centroid of the first two fingers at that event; `dx`, `dy` and `scale` as in §3.

**Phase 3 tests:** `T/touch/gesture/GestureRecognizerTest` uses `FakeTouchSource` (test scope, in `T/touch/api/`), which
implements `TouchSource` and has a script builder such as `down(1, 10, 10).at(0).move(1, 40, 10).at(50).up(1).at(80)`.
The test feeds events and calls `onTick` with scripted times, then compares the recorded `Gesture` list with `equals`.
There is one test per table row, plus property tests (no event order may throw, and every BEGIN gets an END or CANCEL). Both hold as long as the handler does not
throw (see DECISIONS.md, "What the recognizer guarantees when a handler throws") and the coordinates are small enough that centroids,
spans and deltas stay finite (real screens are far from that limit; DECISIONS.md, "Review fixes").

## 5. Platform adapters

### 5.1 Registration, selection, fallback

- `ServiceLoader.load(TouchSource.class)` in integration, only when touch is turned on.
- Call `probe()` on every source. Pick the available one with the highest `priority()`; ties go to the lower `id()`.
- None available: integration logs each `id`, `reason` and `detail`, shows one message (§7), and installs nothing.
  VASSAL keeps today's mouse behaviour exactly.
- The source fails: `start` or `attach` throws, or the source calls `onFailure` (§3). Integration logs the `id`, reason and detail, calls `stop()`, ignores
  whatever that source still sends, and starts the available source with the next lower priority on the windows that show maps now. A source that
  failed is not tried again before VASSAL restarts. With none left, VASSAL keeps today's mouse behaviour.
  A CANCEL alone is routine and never counts as a failure.

| Source | Package | Priority | `probe()` is available when |
|---|---|---|---|
| Linux Tier 2, XI2 | `platform.linux` | 200 | Phase 5: XToolkit, JNA loads and an XI2.2 touch device exists. `probe()` has no window, so a selection that is refused shows only in `attach`, as a failure (§3) |
| Windows | `platform.windows` | 200 | Designed after the Windows spike (§5.3) |
| Linux Tier 1, emulated pointer | `platform.linux` | 100 | The toolkit class is `sun.awt.X11.XToolkit` |
| none on WLToolkit | (every Linux source) | | never: `UNSUPPORTED_TOOLKIT` when the toolkit class is `sun.awt.wl.WLToolkit` |

### 5.2 Linux

**Tier 1 is built first** (decision 2026-12-29 "Linux Tier 1 first").
`LinuxEmulatedPointerSource` listens with one `AWTEventListener` for mouse and mouse-motion events, and keeps only events whose component is inside an attached
window (amended 2027-01-01, DECISIONS "Tier 1 listens through the toolkit"; the same entry says when its finger ends without a release). It turns button-1 PRESSED, DRAGGED and RELEASED into DOWN, MOVE and UP for touch id 0, with `pointerEmulated = true`
on every point. It emits nothing that AWT is not delivering to Swing as well (it sees each event just before the component does; integration's re-post restores the order), so nothing is counted twice: integration ignores
gestures whose mouse equivalent already happened (§6).
Limits, by evidence: one finger only (Phase 1: the second finger is invisible to Java), so no pan or pinch.
It cannot tell a finger from a mouse (**UNVERIFIED** whether any `MouseEvent` field differs; risk N3).

**Tier 2, second:** `LinuxXi2Source` selects XI2.2 `TouchBegin/Update/End` on the map window through JNA.
It marks the touch that XI2 flags as `emulating` with `pointerEmulated = true` and every other touch with `false`.
The window id comes from JNA (`Native.getWindowID`; works with XToolkit, 5b). It selects on that window only, never on the root window and never raw events (§5.5), and
**for the touchscreen's own (slave) device, not for the master pointer**: that gives mode A, every finger plus the emulated mouse events once each, on Xorg and XWayland. With the
master pointer either no touch or no mouse event arrives (DECISIONS "XI2 beside AWT"). The device is the one with a direct touch class, never a fixed id or name.
Logical position = XI2 root coordinate divided by the scale of the screen's `defaultTransform`, at 100%, at 150% and with `uiScale=2`; screens with different scales are **UNVERIFIED**.
XI2 events come before the emulated ones (Xorg: TouchBegin about 151 ms before PRESSED). On XWayland every touch ends for XI2 when a Swing drag starts.

### 5.3 Windows: every claim UNVERIFIED

No Windows spike has run. The working assumptions: Windows sends emulated mouse messages for the primary contact, maps
press-and-hold to a right-click, and offers `WM_POINTER` or `WM_TOUCH` to a window subclassed through JNA.
None of these is confirmed for Java's `WToolkit`.
Until the spike runs, no Windows source is registered and Tier 1 does not claim Windows (risk of duplicate popups).
**Before the detailed design**, a hardware run must show (same 7-gesture protocol as the Linux spike, stock JDK 21,
Windows 11 at 100% and 150%):

1. The AWT log per gesture: does a double tap give `clickCount=2`? Does press-and-hold give button 3 or `popupTrigger`? Does pinch give `MOUSE_WHEEL`?
2. `xOnScreen` against the touch position at 150%: the scale factor and any offset.
3. A JNA probe on the VASSAL window: does `RegisterTouchWindow` or `WM_POINTER` subclassing deliver every contact, and does it stop the mouse emulation?
4. Whether edge swipes and system gestures reach the window.

### 5.4 Wayland with WLToolkit

Phase 1: JBR 25.0.4.1's WLToolkit has no `wl_touch` code, and Java received no touch events at all.
Every Linux source's `probe()` returns `no(UNSUPPORTED_TOOLKIT, "WLToolkit has no wl_touch support")`. VASSAL keeps mouse
behaviour. The user sees (§7): "Touch input is not available with the Wayland toolkit. Start VASSAL without
-Dawt.toolkit.name=WLToolkit to use touch." Re-check on each JBR update (Phase 1 unknown 3).

### 5.5 Rules for every source: what it may see, and native code

ArchUnit cannot check these rules. Code review and a `security-reviewer` run on the diff of each native source do.

**What a source may see** (SEC-1)
1. It reports touches only for attached windows, and the OS gives it no input from outside VASSAL's own windows. It may not take in the whole screen and filter afterwards.
   An AWT listener meets this, because AWT gets events only for this program's windows.
2. So not: XI2 selections or raw events on the root window, touch or pointer grabs on windows that are not VASSAL's, `/dev/input`, global Windows hooks, macOS
   event taps or global event monitors. Never keyboard events. Nothing that needs root, a device group, elevation or a privacy permission.
3. If the limited interface does not work, the source is not available, or it fails (§3). It never falls back to a wider one.
4. Coordinates are never logged at a level that is on by default.

Only a new DECISIONS.md entry that the human accepts can allow an exception. Measuring tools outside the repository are not covered.

**Native code** (SEC-4; applies to JNA)
1. A source uses its own connection to the OS where there is one (X11: its own `Display`). One daemon thread makes every call on it. It never uses AWT's.
   Windows has no such connection, and a window can be hooked only from the thread that owns it, so its design sets its own thread rule (SEC-5).
2. It changes no state that belongs to the whole process. AWT owns the X error handler, so a source does not replace it. It finds a refused
   selection by reading it back: `XISelectEvents`, `XSync`, then `XIGetSelectedEvents`, which returns this client's own masks (confirmed on Xorg and XWayland, 5b).
   It causes no X errors in normal use: they would reach AWT's handler.
3. Every callback given to native code is held by a strong reference until after it is unhooked. No exception leaves a callback: it is caught, and the source fails.
4. `detach` and `stop` undo everything in reverse order, and also work if the native window is already gone. `stop` ends the thread within a time limit, also while it waits
   for an event. Both hold as long as the OS call itself returns.
5. A lost connection or a native error ends in `onFailure`, never in the end of the JVM. For X11 that needs an answer to Xlib's default of ending the process when a
   connection is lost: `XSetIOErrorExitHandler`, set for the source's own connection only (libX11 1.7 or later; confirmed in 5b). Where it is missing, the prompt for the source
   decides what `probe()` answers.

## 6. Integration with VASSAL

Entry point: `VASSAL.touch.integration.TouchSupport`. One call in `Map.addTo` next to the DnD set-up
(M/build/module/Map.java:958, 971-982) registers the map. It does nothing while touch is off.
`TouchSupport` owns the source, one `GestureRecognizer` per window, and `TouchGestureBridge implements GestureHandler`.
The bridge finds the `Map.View` under the gesture's screen point and converts the point (§3). It registers on a map
only through `Map.addLocalMouseListener` (Map.java:1820) and the view's `add*Listener` methods, so `PrivateMap` keeps
its listener gating (TB, Unverified items, `PrivateMap.View`).

**Two modes.** Mode A, `pointerEmulated = true` (Tier 1, and the emulating finger in Tier 2): the bridge does nothing for
gestures whose mouse events Swing already delivered, and acts only where the mouse stream lacks something.
Mode B, `false`: the bridge also synthesises tap and drag. Mode B is built only once a source needs it (risks U1, N5).

| Gesture | VASSAL action | How (mode A) | Class called |
|---|---|---|---|
| Tap | select / click | nothing: the emulated PRESSED and RELEASED already went through `Map.mousePressed` (Map.java:1964) to `KeyBufferer.mousePressed` (MM/KeyBufferer.java:198) | none |
| Double-tap | expand a stack | post a synthetic `MOUSE_RELEASED`, `clickCount=2`, button 1, through `Map.mouseReleased` (Map.java:2003). Skip it if the last real release already had `clickCount >= 2` (a mouse double-click). | `StackExpander.mouseReleased` (MM/StackExpander.java:57-59). `PieceMover` ignores it: `canHandleEvent` needs `clickCount == 1` (MM/PieceMover.java:1316-1323). |
| Long press | piece context menu | on `LongPress(END)`, post a synthetic `MOUSE_RELEASED` with `popupTrigger=true`, button 3, at the press point, through Map dispatch. `translateEvent` copies `popupTrigger` (Map.java:1901-1907). It is shown on finger lift, so the lift cannot select a menu item. | `MenuDisplayer.maybePopup` (MM/MenuDisplayer.java:248-252, gate :259) |
| One-finger drag | move a piece / band-select | nothing: the emulated stream already drives the DnD recognizer (Map.java:971-976) and `PieceMover.dragGestureRecognized` (MM/PieceMover.java:1840), or `KeyBufferer` band-select | none |
| Two-finger pan | scroll the map | move the `scroll` viewport (Map.java:3885) by `-dx, -dy` in component pixels | `JViewport.setViewPosition` |
| Pinch | zoom around the fingers | coalesced to one change per EDT turn: `Zoomer.setZoomFactor(start * scale)` (MM/Zoomer.java:649), then `Map.centerAt(Point,int,int)` (Map.java:3325) with tolerance 0, at the map point that puts the centroid's map point back at its viewport position. `centerAt` alone would move that point to the view centre. Near a map edge the scroll is clamped, so the point stays under the fingers only where the map can scroll (DECISIONS "Pinch keeps the map point under the fingers"). Does nothing if `map.getZoomer()` (Map.java:844) is null. | `Zoomer`, `Map` |
| any `CANCEL` | none | drop pending synthetic events | none |

**Rules this table leaves open** (the order of real and synthetic releases, movement during a long press, finding the map and the window,
`PrivateMap`, pan and zoom limits) are in DECISIONS "Bridge rules that DESIGN.md §6 leaves open".

**Which map a touch belongs to** (SEC-2). The source names the window (§3). Within it, a finger belongs to a map only if, when its DOWN is handled:
1. the map view is the deepest component at the point, searched from the window's **root pane**, not from the map's own layered pane. So a popup, a visible glass pane or anything else
   drawn above the map in that window hides it;
2. no menu is open (`MenuSelectionManager.defaultManager().getSelectedPath()` is empty). This covers popups that have a window of their own;
3. no modal dialog blocks the window. Swing has no public method for that, so integration is strict: any showing modal dialog counts, except the window itself and its owners.

Otherwise the finger is ignored until it lifts. Checks 1 to 3 run again when a synthetic event is due, and if one fails, the event is dropped.
Precondition for 2: the DOWN is handled before the press or release that closes the menu. Tier 1 does not always meet it; accepted (DECISIONS "With Tier 1, a press that
closes a menu can count as on the map").

**Drag-and-drop risk (explicit).**

- **N1:** whether Swing/X11 DnD starts and drops correctly when driven by an emulated finger is **UNVERIFIED**. Phase 1 only showed that AWT gets a DRAGGED stream. This is a hardware hand-back before Phase 4 changes any drag code (§9).
  **Result (2026-12-30, DECISIONS "N1 result"):** a finger drag works on Xorg. On XWayland the DnD gesture starts and `startDrag` returns, but no drop reaches the target and `dragDropEnd` reports failure; a mouse drag works there. The seam below is therefore needed for XWayland, and Tier 1 can choose it per drag only if some event field tells a finger from a mouse (N3, open).
- If DnD fails, the fallback is PieceMover's legacy path. A press, drag and release that DnD did not consume ends in `performDrop` (MM/PieceMover.java:1367-1371, 1401). It needs a seam that keeps the DnD recognizer from starting for a touch drag. Today the only gate is `mouseListenerStack.isEmpty()` (Map.java:971-976), and pushing a listener would also take the events away from `PieceMover`. The seam is a Phase 4 change, protected by gap 4 tests.
  **Decided 2026-12-31:** the seam waits for a source that can tell a finger from a mouse (DECISIONS "Drag seam").
- **N2:** in Tier 2 the emulating first finger may already have started a piece DnD or a band-select when the second finger lands. Whether a started DnD can be aborted cleanly is unknown; it needs investigation in Phase 5 with hardware.
  **Result (2027-01-02, DECISIONS "XI2 beside AWT", 4 and 5):** on Xorg the drag goes on and drops when the first finger lifts, and two fingers put down together on a piece still start one, so a pan would also
  move the piece. On XWayland XI2 loses every finger when the drag starts. Aborting from code was not tested.
- Pinch and pan in mode A therefore depend on N2. Until it is solved, Tier 2 starts pan or pinch only if the second finger lands before the first passed the drag threshold (`GlobalOptions.getDragThreshold`, M/build/module/GlobalOptions.java:889).

Long press on empty map space does the same as a right-click today: if the map has a `MapCenterer`, it centres the map there
(MM/MapCenterer.java:80-96); no empty-space popup was found (CM "Unknowns"). Corrected 2026-12-31: this said that nothing happens
(DECISIONS "Bridge rules", 16). A zoom-around-a-point method on `Zoomer` may replace the two-call pinch if flicker shows. That would
change `Zoomer`, so it is protected by the gap 5 `Zoomer` test (§10).

## 7. Preferences and UX

| Key | Type, default | Where | Read by |
|---|---|---|---|
| `touchEnabled` | `BooleanConfigurer`, `false` | Global prefs, General tab, next to `windowRemember` (M/preferences/Prefs.java:331-339) | `TouchSupport` (starts or stops the source on change) |
| `touchLongPressMillis` | `IntConfigurer`, 600 | Global prefs, General tab (Phase 6 may move these to their own tab) | `TouchSupport` -> `GestureConfig` |
| `touchTapSlop` | `IntConfigurer`, 20 | same | `TouchSupport` -> `GestureConfig` |

- Labels and messages use `Resources.getString` keys `Prefs.touch_*` and `Touch.*` (existing labels: `Prefs.general_tab`). No contractions: "Touch input is not available", not "isn't".
- How settings reach the layers: integration reads `Prefs.getGlobalPrefs()` (Prefs.java:303). It builds a `GestureConfig` and passes it to the `GestureRecognizer` constructor, and calls `start`/`stop` on the source. Gesture and platform never see `Prefs`.
- Unavailable: when the user turns touch on, or at startup with touch on, show the reason once in the chat log, and log `detail`. The checkbox stays on, so the setting survives a toolkit change.
- Mouse-only users: with `touchEnabled = false`, `TouchSupport` registers no listener and loads no service. The behaviour is the same as today, and the gap 1 to 5 tests prove it.
- Mouse or pen with touch on:
  - Tier 2 and Windows sources report only touch contacts. Pen and mouse are other devices, so they pass through unchanged (**UNVERIFIED** for pen on this hardware).
  - Tier 1 cannot tell a mouse from a finger. With Tier 1 on, a mouse hold of 600 ms also opens the menu on release, and a mouse "double click" with up to 40 px between clicks also expands a stack. Both are additive, and the label says so: "Enable touch input (a long press also opens menus for the mouse)".

## 8. Dependencies

| Library | Scope | Why | Licence | Native | Phase | DECISIONS entry |
|---|---|---|---|---|---|---|
| ArchUnit (`com.tngtech.archunit:archunit-junit5`) | test | Enforces §2 rules | Apache 2.0 | no | 3 | 2026-12-29 "ArchUnit as a test dependency" |
| JNA (`net.java.dev.jna:jna`, maybe `jna-platform`) | runtime | XI2 (Linux Tier 2) and Windows pointer APIs without a native build | Apache 2.0 or LGPL 2.1 (dual) | **yes**: ships `libjnidispatch` per OS and CPU | 5, only if Tier 2 or Windows needs it | 2026-12-29 "JNA deferred to Tier 2" |

Neither is in the poms today (CM §8, checked with grep 2026-12-29). Versions are fixed when each is added.

## 9. Risks and open questions

U1 to U6 are the Phase 1 "Still unknown" list. N1 to N9 are new. "HW" means it needs hardware: a hand-back to the human.

| # | Question | Phase | HW | What to capture |
|---|---|---|---|---|
| U1 | Does an XI2 touch selection work beside XToolkit, and does ownership stop emulation (double or lost events)? | 5 (Tier 2) | yes | JNA probe log (BadAccess or not) plus the AWT log for a tap and a drag with the probe active. **Answered 2027-01-02:** yes, mode A, if the selection names the touchscreen's own device; each event once (DECISIONS "XI2 beside AWT") |
| U2 | Is the 150 ms Xorg emulation delay real? | 5 | yes | Xorg steps 1 and 3 without `capture-x11.sh`; AWT and libinput timestamps. **Answered 2027-01-01:** yes, about 155 ms without the capture; a shorter touch arrives at lift (DECISIONS "Tier 1 on hardware"). Most likely GNOME's own wait; XI2 events do not have it (DECISIONS "XI2 beside AWT", 2) |
| U3 | Will JBR WLToolkit support `wl_touch`? | each JBR update; check in 6 | yes | the `-wl` spike steps |
| U4 | Does `-Dsun.java2d.uiScale` fix HiDPI, and do input coordinates stay right? | 5 | yes | spike at uiScale 2 (Xorg-150) and 1.5 (Wayland-150): `xOnScreen` against XI2 root at the crosshairs. **Input answered 2027-01-02:** at 150% and with `uiScale=2`, `xOnScreen` is the root coordinate divided by the scale, in both sessions. How sharp it looks was not judged |
| U5 | Does GNOME take three- and four-finger swipes? | 6 | yes | libinput plus AWT log for 3- and 4-finger swipes |
| U6 | Other hardware, KDE/KWin, other monitor layouts | 6 | yes | the same 7-step protocol |
| N1 | Does piece DnD work with a finger in today's VASSAL (Tier 1 depends on it)? | before Phase 4 drag work | yes | today's VASSAL on Xorg and XWayland: drag a piece with a finger; does it move, is there a drag image, any `errorLog` exception. **Answered 2026-12-30:** works on Xorg; fails on XWayland after `startDrag` (DECISIONS "N1 result") |
| N2 | Can a started DnD or band-select be aborted when a second finger lands? | 5 | yes | Tier 2 prototype log: second finger at 0, 100 and 300 ms after the first. **Partly answered 2027-01-02:** the drag is not aborted by itself (Xorg); on XWayland XI2 loses the fingers. Open: aborting from code, and a band-select (DECISIONS "XI2 beside AWT", 4 and 5) |
| N3 | Does any `MouseEvent` field tell a finger from a mouse under XToolkit? | 5 | yes | Tier 1 log of all fields (modifiersEx, button, source component) for a mouse and a finger. **Partly answered 2027-01-01:** no field does. The events just before PRESSED differ on Xorg and on XWayland, but only one mouse press per session was compared (DECISIONS "Tier 1 on hardware"). **Answered 2027-01-02:** not reliably on XWayland, 2 of 40 mouse presses look the same; XI2 does tell them apart |
| N4 | Is the long-press popup on lift usable (no stray selection, no menu shown twice)? | 4 (fake), 5 (HW) | yes | screen recording plus AWT log. **Answered 2027-01-01:** yes, one menu on lift, on Xorg and XWayland. Limit: a hold while a menu is open only closes that menu. Not tested: a piece whose Action Button opens a menu. Step 10b found a lost release, fixed in `KeyBufferer` (DECISIONS "Tier 1 on hardware") |
| N5 | All of Windows (§5.3) | 5 | yes | the Windows spike, §5.3 items 1 to 4 |
| N6 | Synthetic popup and double-click events through Map dispatch: effects on `KeyBufferer` (selection on a button-3 release) | 4 | no | gap 2 and 3 tests. **Answered by 4a:** a release with no open band-select leaves the selection unchanged; a release during an open band-select resolves it (TEST_BASELINE "Phase 4a characterisation tests") |
| N7 | Several map windows, and docked maps: attach per window | 4 | no | integration test with two `Map` instances |
| N8 | Pinch flicker from `setZoomFactor` followed by `centerAt` | 4 (fake), 5 | partly | visual check on hardware |
| N9 | `PrivateMap` and its listener gating with touch synthetic events | 4 | no | test with a `PrivateMap` that is not set up. **Answered by 4a:** `PrivateMap` builds headless; one that is not set up passes no mouse listener to its view (`PrivateMapListenerGateTest`) |
| N10 | With a touch selection on VASSAL's window only, do emulated mouse events still reach every component that is not a map (toolbars, chat, menus, dialogs)? **Exit condition for Tier 2:** if not, it does not ship in that form | 5b | yes | probe variant W: tap a button, a menu item, a text field and a scroll bar; the AWT log of each, against the run without a selection. **Answered 2027-01-02: met.** All of them react in both sessions, also a menu in an X window of its own. Dialogs were not tried |

## 10. Phase plan (Phases 3 to 6)

| Phase | Deliverables | Done when (test) | Baseline tests needed | Java above 17? |
|---|---|---|---|---|
| 3 | `VASSAL.touch.api` types, `GestureRecognizer`, `GestureConfig`, `FakeTouchSource` (test), ArchUnit dependency and `TouchArchitectureTest` | `GestureRecognizerTest` (one test per §4 row, cancel and second-finger cases) and `TouchArchitectureTest` pass; `./mvnw -q compile` passes with Checkstyle and PMD | **None.** Pure Java, no VASSAL code changed. | no |
| 4 | 4a characterisation tests (below), then `TouchSupport`, `TouchGestureBridge`, the `touchEnabled` key (default off), the `Map.addTo` hook, mode A | 4a tests pass on unchanged code first; then bridge tests drive a headless `new Map()` with `FakeTouchSource` for every §6 row; with touch off every 4a test still passes unchanged | Yes, gaps 1 to 4 plus part of gap 5 | no |
| 5 | First the api change of §3 and its use in integration (prompt 5a-0). Linux Tier 1 source, then Tier 2 (XI2, JNA) if U1 allows it; Windows after its spike. Order change against CLAUDE.md ("Windows adapter, then Linux adapter"), because the Windows spike has not run. | Unit tests: Mockito `MouseEvent`s into Tier 1 give the expected `TouchEvent`s; selection and fallback tests with fake sources; hardware hand-back checklist (§9) signed off | **None.** Adapters import no VASSAL code (rules 3 and 6), so they cannot change VASSAL behaviour. | 5a: no. 5b, 5c, Windows: **to be checked before the phase starts**, with the JNA version |
| 6 | Preference UI, labels, unavailable messages, threshold prefs, docs | Prefs test: configurers registered on General tab, default `false`; toggling starts/stops a fake source; message text has no contractions | **None.** Preferences and UX only, covered by its own tests. | **to be checked before the phase starts** |

The last column is the Java gate of CLAUDE.md, "Phases" (DECISIONS "No phase needs more than JDK 17 without the human's approval").

**Phase 4, step 1: characterisation tests for TB gaps 1 to 4** (TB §3.2), headless, on unchanged VASSAL code, before
any VASSAL file is edited. They use the `new Map()` plus `mockStatic(GameModule)` harness (TB §0 item 5).

| Gap | First test (TB §3.1) | Phase 4 change it protects |
|---|---|---|
| 1. Map dispatch | Headless `new Map()` plus a recording listener; fire `map.mousePressed/Released`; assert point, order, clickCount, popupTrigger, stack before multicaster (area A) | Synthetic double-click and popup events sent through Map dispatch; the `TouchSupport` local listener |
| 2. KeyBufferer | Mock `Map`; `KeyBufferer.mousePressed/Released` for click, shift, ctrl-toggle, empty space, band-select (area C) | The synthetic button-3 and clickCount=2 releases must not change the selection (N6) |
| 3. MenuDisplayer.maybePopup | `maybePopup` with popupTrigger true/false, alt/shift, lasso (area E) | Long press -> popup |
| 4. PieceMover legacy mouse path | Press, drag, release into `PieceMover` with a stub `Map`; override `performDrop`; assert `canHandleEvent`, `isClick`, threshold (area D) | The synthetic clickCount=2 release must not drop; the legacy-drag seam if N1 fails |
| 5 (part). StackExpander, Zoomer | `StackExpander.mouseReleased` with clickCount 1 against 2 on a real `Stack` (area F); `Zoomer.setZoomFactor`/`getZoomFactor` plus `centerAt` (area G, without the wheel part) | Double-tap -> expand; pinch -> zoom (and a later zoom-around-point method) |

Gap 5 is included because the design feeds `StackExpander` (double-tap) and calls `Zoomer` (pinch). No extraction is needed:
`StackExpander` is a plain listener, and pinch uses `setZoomFactor`, not the Ctrl+wheel lambda. The `Zoomer` wheel and
`ScrollPane` wheel parts of gap 5 are left out, because pan moves the viewport directly and the design touches neither wheel path.
Run the TB §3.4 "Always" set before and after each Phase 4 step.
