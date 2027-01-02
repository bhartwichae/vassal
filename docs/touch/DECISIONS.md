# Decisions

Every entry names its phase in the heading and in a `**Phase:**` line (phases are listed in `CLAUDE.md`).

## 2026-12-12: Linux touch input: what Swing receives, and which adapter to build (Phase 1)

**Phase:** 1 (Spike and exploration), Linux only; Windows not yet tested.
**Status:** decided for the first iteration, with open questions below.

**Evidence:** touch spike on a Lenovo Yoga 7 (touchscreen "Wacom HID 53FC Finger", 1920x1200 panel plus a 2560x1440 external monitor),
Ubuntu GNOME, kernel 7.0.0-43, stock OpenJDK 21.0.2. Logs: `~/IdeaProjects/touch-spike/touch-spike-logs.tgz`.
Four configurations (Wayland and Xorg, each at 100% and 150%), seven gestures each. The Java AWT log, `libinput debug-events`
and `xinput test-xi2 --root` were captured at the same time and lined up by timestamp.
The results table in PROTOCOL.md was not filled in during the run, so everything below comes from the logs.
Each gesture was done once per step, not three times.

### 1. What Java delivers today

In all four configurations Java gets **core-pointer mouse emulation of the first touch only** (button 1).
There is no `MOUSE_WHEEL`, no gesture event and no AWT event type beyond Mouse/Focus/Window/Component/Key.

| Gesture | What Java received (same in all 4 configs unless noted) |
|---|---|
| Tap | PRESSED, then RELEASED. CLICKED only if the finger moved ≤ AWT's 4 px click smudge. Wayland-100: 1 click from 3 taps, Wayland-150: 2/3, Xorg-150: 2/3, Xorg-100: 3/3. |
| Double-tap | Two PRESSED/RELEASED pairs, **never `clickCount=2`**. The second tap landed 7–16 px from the first (3 px in one Xorg case), more than the 4 px multi-click smudge. |
| Press and hold (1.2–1.4 s) | One PRESSED and one RELEASED, with DRAGGED jitter in between. No `popupTrigger`, no button 3: a long press is not turned into a right-click. |
| Drag | PRESSED, then a continuous DRAGGED stream (380–530 events), then RELEASED. Works in every config. |
| Two-finger pan | A drag of the first finger only; the second finger is invisible. When the emulating finger lifts while another stays down, a new touch takes over emulation and Java sees an extra RELEASED/PRESSED pair with a position jump (Wayland-100: 9 touches became 4 press/release pairs). |
| Pinch in/out | A drag of the first finger only. No zoom and no wheel. |
| Three-finger tap | One PRESSED/RELEASED for the first finger. GNOME did not swallow it: all touches reached libinput, XI2 and the window. |

On **Xorg**, the emulated button press arrives late. For a tap, PRESSED and RELEASED both arrive at finger lift. For a hold,
PRESSED arrives about 150 ms after TouchBegin. On XWayland the delay is 1–3 ms. One possible cause, not tested, is the
capture tool itself: `xinput test-xi2 --root` selects touch events on the root window.

### 2. Is multi-touch visible?

- **To Java:** no, in no configuration. Only one pointer stream arrives.
- **To XInput2:** yes, on both Xorg and **XWayland**. XI2.2 `TouchBegin/Update/End` and the matching `RawTouch*` events
  arrived for every touch, with separate touch IDs and up to 3 touches at once. Each event carried root coordinates and the
  Java window as `child`; the first touch was flagged `emulating`. The touch device is "Wacom HID 53FC Finger touch" (id 10)
  on Xorg and "xwayland-touch" (id 10) on XWayland. The XI2 touch counts matched libinput's `TOUCH_DOWN` counts in every cell.
  (One small difference: in Wayland-100 step 5, libinput saw 4 touches at once and XI2 saw 3.)

### 3. Coordinates under 150% scaling

**Correct in both 150% sessions: no offset, and scale factor 1.0 between Java and the X server.**
Java's `xOnScreen/yOnScreen` matches the XI2 root coordinates of the emulating touch to within 1 px. It also matches the
libinput position mapped onto the laptop screen's X bounds to within 2 px. Taps landed within 1–10 px of the crosshairs,
about finger accuracy. But neither 150% session makes Java render at 150%:

- **Wayland-150:** XWayland reports the laptop screen as 1280x800, the logical size at 1.5x. Java's `defaultTransform` is 1.0,
  so Java draws at 1x and mutter enlarges it 1.5x. Input is correct but the window looks blurry, and the 1200x800 test panel
  did not fit on the screen.
- **Xorg-150:** GNOME uses a 2560x1600 framebuffer for the 1920x1200 panel (it draws at 2x, then shrinks by 0.75). Java's
  `defaultTransform` is 1.0 (dpi reported as 119), so the UI shows at **0.75x its 100% size** instead of 1.5x. Input coordinates
  are still correct in X pixels.

### 4. Toolkit class

`sun.awt.X11.XToolkit` with `sun.awt.X11GraphicsEnvironment` in **all four sessions**, including both Wayland sessions,
where Java runs through XWayland (`DISPLAY=:0`, `WAYLAND_DISPLAY=wayland-0`).

**WLToolkit follow-up run** (same day, JBR 25.0.4.1 bundled with IntelliJ, `-Dawt.toolkit.name=WLToolkit`, labels
`wayland100-wl` / `wayland150-wl`, all 7 steps with 3 repetitions each): the log confirms `sun.awt.wl.WLToolkit` and
`sun.awt.wl.WLGraphicsEnvironment`.
- **Java received no touch input at all.** There was no PRESSED/RELEASED/DRAGGED/CLICKED/WHEEL in any of the 14 steps, and no
  unexpected AWT event type either. The only mouse event was one MOUSE_ENTERED at window open (wayland150-wl step 1), and it
  came from the mouse cursor. libinput recorded 3–12 TOUCH_DOWNs per step while the window was open (up to 3 at once), so the
  touches happened. As expected, XI2 saw nothing.
- **Cause (checked with `strings`):** JBR 25.0.4.1's `libawt_wlawt.so` references `wl_pointer_interface` and `wl_keyboard_interface` but has no `wl_touch` symbol at all. Wayland compositors
  do not turn touch into pointer events for native clients (only XWayland does that for X11 clients), so the touches never reach
  Java.
- **Scaling works better:** at 150%, WLToolkit reports a 1280x800 logical screen with `defaultTransform` **2.0**. It draws at 2x and
  mutter shrinks that to 1.5x, so the window is sharp, unlike XToolkit on XWayland (1.0, enlarged and blurry). Touch coordinates
  could not be checked because no touch events arrived.

### 5. Recommendation

| Session | Viable adapter | Why |
|---|---|---|
| Xorg (any scale) | **Tier 1:** a gesture layer on the emulated mouse events, for tap, drag and long-press-as-right-click, with its own tap and double-tap tolerances. **Tier 2:** a native XI2.2 touch listener on the Java window (`XISelectEvents` TouchBegin/Update/End through JNA, or a small JNI shim) for pan and pinch. | XI2 provides full multi-touch with correct coordinates. Java's emulation is single-pointer, has no multi-click, no popup and adds about 150 ms of delay. |
| Wayland + stock JDK (XToolkit on XWayland) | **The same adapter as Xorg.** XWayland exposes XI2 touch events with correct logical coordinates, at 100% and 150%. | Spike data matched Xorg in every cell. Emulation latency is lower here. |
| Wayland + WLToolkit (JBR 25.0.4.1) | **None from Java code: touch is unusable.** Not even Tier 1 works, because no mouse emulation exists. Until JBR adds `wl_touch` support, run VASSAL with XToolkit on XWayland (the default for stock JDKs; with JBR, do not pass `-Dawt.toolkit.name=WLToolkit`). The alternative is a native `wl_touch` binding on JBR's own `wl_display`/`wl_surface`, which is not feasible without JBR internals. | The spike recorded zero touch-generated events. The binary has no touch code. |

Whatever the session, VASSAL must not rely on AWT's `clickCount`, `isPopupTrigger()` or `MOUSE_WHEEL` for touch. It must
detect taps, double-taps and long presses itself, with a tolerance of about 20 px (about 16 px of jitter was observed), and
treat a second finger as "gesture, not drag".

**Still unknown:**
1. Whether an XI2 touch selection on the Java window works alongside XToolkit's own XI2 use, and whether taking touch
   ownership stops the core-pointer emulation (risk: events counted twice, or lost).
2. Whether the roughly 150 ms emulation delay on Xorg is real or caused by the root-window capture. Re-run Xorg steps 1 and 3 without `capture-x11.sh`.
3. When or whether JBR's WLToolkit will support `wl_touch`, and whether it will deliver real multi-touch or only emulated
   mouse events. Track JetBrains' JBR issue tracker and re-run the `-wl` steps on each JBR update.
4. Whether HiDPI rendering can be fixed with `-Dsun.java2d.uiScale` (2 on Xorg-150, 1.5 on Wayland-150), and whether input
   coordinates stay correct when it is set. Untested. WLToolkit renders HiDPI correctly but gives up touch, so this matters
   for the XToolkit path.
5. Whether GNOME's three- and four-finger *swipe* gestures are intercepted. Only a three-finger tap was tested, and it was not intercepted.
6. Other hardware and desktops (KDE/KWin, other touchscreens), and touchscreen mapping with the external monitor arranged
   differently. Only this one laptop and layout were tested.

## 2026-12-29: Touch code lives in vassal-app packages, not new Maven modules (Phase 2)

**Phase:** 2 (Design)
**Depends on:** 2026-12-12 Linux touch input (Phase 1)
**Decision:** `VASSAL.touch.api`, `.gesture`, `.platform.<os>`, `.platform.awt` and `.integration` are packages inside
`vassal-app`. The layer rules are enforced by `TouchArchitectureTest` (ArchUnit), not by Maven module boundaries.
**Why:** release packaging, the Makefile and CI do not change. The ArchUnit rules give the same protection, and a later split into modules
is mechanical because the rules already hold. **Cost:** a new OS adds one line to
`META-INF/services/VASSAL.touch.api.TouchSource` besides its own package. That is a small deviation from "touch nothing else".

## 2026-12-29: Touch coordinates, time and the pointerEmulated flag (Phase 2)

**Phase:** 2 (Design)
**Depends on:** 2026-12-12 Linux touch input (Phase 1), sections 1 to 3
**Decision:** `TouchPoint` uses `double` screen coordinates in AWT logical pixels (the `MouseEvent.getXOnScreen` space).
`TouchEvent.timeNanos` uses the `System.nanoTime()` base. Ids are `int`, unique while the finger is down. Each point carries
`pointerEmulated`: true when the OS has already sent this touch to Swing as mouse events.
**Why:** Phase 1 found XI2 root coordinates equal `xOnScreen` at scale 1.0. One clock base lets Swing timers and events agree.
`pointerEmulated` is the single rule that stops double handling: integration acts only where the mouse stream lacks something.
**Open:** coordinates with `sun.java2d.uiScale` set (Phase 1 unknown 4).

## 2026-12-29: Clock-free recognizer and its default thresholds (Phase 2)

**Phase:** 2 (Design)
**Depends on:** 2026-12-12 Linux touch input (Phase 1), section 5
**Decision:** `GestureRecognizer` reads no clock. It has `onEvent`, `onTick(now)` and `nextDeadline()`, and integration drives
it with a one-shot Swing timer. Defaults: tap slop 20 px, double-tap distance 40 px and interval 400 ms, long press 600 ms,
pan and pinch start at 20 px. `Tap` is emitted at once, before a possible `DoubleTap`.
**Why:** this makes the Phase 3 tests deterministic without threads. The long press goes down from the spike's 1.2 s to 600 ms because
1.2 to 1.4 s was the hold time used in the test, not a measured threshold. An immediate `Tap` avoids a 400 ms delay on every tap.
**Open:** whether 600 ms and 400 ms feel right on hardware (Phase 6).

## 2026-12-29: Linux Tier 1 first, and Phase 5 does Linux before Windows (Phase 2)

**Phase:** 2 (Design)
**Depends on:** 2026-12-12 Linux touch input (Phase 1), section 5
**Decision:** the first adapter is `LinuxEmulatedPointerSource`. It is pure AWT, single finger, with every point
`pointerEmulated = true`, and it registers only under XToolkit. Tier 2 (XI2 through JNA) follows only if Phase 1 unknown 1 allows it.
The Windows adapter waits for a Windows spike. This reverses the CLAUDE.md order "Windows adapter, then Linux adapter".
**Why:** Tier 1 needs no native code and no new dependency. It gives tap, double-tap, long press and drag, and it cannot
count events twice, because it emits nothing that AWT is not delivering to Swing as well (wording corrected 2027-01-01: it sees each event just before the component does). There is no Windows evidence to design against.
**Cost:** Tier 1 cannot tell a mouse from a finger, so with touch on, the long press and the wider double-tap tolerance also apply to the mouse.

## 2026-12-29: ArchUnit as a test dependency (Phase 2)

**Phase:** 2 (Design)
**Depends on:** 2026-12-29 Touch code lives in vassal-app packages (Phase 2)
**Decision:** add `com.tngtech.archunit:archunit-junit5` in test scope to `vassal-app/pom.xml` in Phase 3. The version is fixed then.
**Why:** CLAUDE.md requires an automatic check of the layer rules, and with packages instead of modules nothing else enforces them.
Apache 2.0, pure Java, test scope only, so it is not shipped.

## 2026-12-29: JNA deferred to Linux Tier 2 and Windows (Phase 2)

**Phase:** 2 (Design)
**Depends on:** 2026-12-12 Linux touch input (Phase 1); 2026-12-29 Linux Tier 1 first (Phase 2)
**Decision:** add no native dependency in Phases 3 and 4. If Tier 2 (XI2) or the Windows adapter needs native calls, use
JNA (`net.java.dev.jna:jna`, Apache 2.0 or LGPL 2.1), with a new entry recording the version and the `libjnidispatch` platforms it ships.
**Why:** JNA avoids a JNI build for each OS in VASSAL's build. Deferring it keeps the native dependency out unless the hardware
results (Phase 1 unknown 1, the Windows spike) show it is needed.

## 2026-12-30: Gesture recognizer details left open by DESIGN.md §4 (Phase 3)

**Phase:** 3 (Gesture recognizer)
**Depends on:** 2026-12-29 Clock-free recognizer and its default thresholds (Phase 2)
**Decision:** the §4 state table is implemented with these rules, agreed with the human before coding:
1. Late timer: `onEvent(e)` first fires every deadline `<= e.timeNanos`, as if `onTick(e.timeNanos)` had been called.
   A gesture started by a deadline (LongPress BEGIN) carries the deadline as its `timeNanos`.
2. Multi tracks the first two fingers. Their positions at the second DOWN are the reference. Pinch(BEGIN) has scale 1.0, and the span at
   BEGIN is the reference for later scales. Pan(BEGIN) carries dx/dy measured from the reference centroid, so the map does not lag behind
   the fingers. If both thresholds pass on the same MOVE, the larger value/threshold ratio wins; an exact tie goes to Pan.
3. Double tap: distance from the first tap's DOWN point to the second DOWN point. Interval: from the first UP to the second DOWN
   (DOWN time `<` first UP + interval: a DOWN exactly at the deadline is late, because rule 1 fires that deadline first). Tap and DoubleTap carry their own DOWN point. A second-tap Down is a normal Down: long press is armed,
   a move past the slop starts a Drag (the mark is dropped), and a second finger gives Multi.
4. CANCEL and `reset()` both go to Idle, because CANCEL ends every touch and no UP follows. In Multi, the gesture ends when either of the
   first two fingers lifts, even if an ignored third finger is still down. The recognizer then stays Cancelled until every finger is up.
5. Follows from the text, no choice needed: a DOWN for an id already down, and MOVE or UP for an unknown id, are ignored. MOVE within slop in Down
   does nothing. A deadline fires at `now >= deadline`. `pointerEmulated` is the OR over every point seen for the gesture's fingers
   (for DoubleTap, both taps). Pan and Pinch positions are the centroid of the two fingers. Spans below 1 px count as 1 px, so a Pinch scale stays finite and positive.
**Why:** DESIGN.md §4 did not specify these cases. Each choice keeps the output independent of timer lateness and avoids a visible jump or lag.

## 2026-12-30: An UP beyond the slop is handled as a MOVE first (Phase 3)

**Phase:** 3 (Gesture recognizer)
**Depends on:** 2026-12-30 Gesture recognizer details left open by DESIGN.md §4 (Phase 3)
**Decision:** in Down and LongPressed, an UP whose position is beyond the tap slop from the down point is first handled as a MOVE to that
position, then as the UP. Down therefore gives `Drag(BEGIN)` and `Drag(END)` at the same time (not a `Tap`), and LongPressed gives
`LongPress(CANCEL)` (not `END`). DESIGN.md §4 has a row for it. The test `FakeTouchSource` can now give an UP its own position
(`up(id, x, y)`) and set `pointerEmulated` on a MOVE or UP, so every part of the OR in rule 5 of the entry above is tested.
**Why:** found in review. A source that coalesces moves, or an XI2 TouchEnd whose position differs from the last update, would otherwise
turn a short swipe into a Tap or fire a long-press popup after the finger slid away. Treating the UP position as a last MOVE gives the
same result as if the source had sent that MOVE.

## 2026-12-30: ArchUnit version 1.5.1 (Phase 3)

**Phase:** 3 (Gesture recognizer)
**Depends on:** 2026-12-29 ArchUnit as a test dependency (Phase 2)
**Decision:** `com.tngtech.archunit:archunit-junit5` **1.5.1**, test scope (latest release on Maven Central, 2026-12-30).
**Why:** the Phase 2 entry left the version to Phase 3. Its JUnit 5 engine runs on the project's JUnit 6.1.3 platform (checked).

## 2026-12-30: Review fixes: rules proven to fail, no reflection in gesture, wrap-safe deadlines (Phase 3)

**Phase:** 3 (Gesture recognizer)
**Depends on:** 2026-12-30 Gesture recognizer details left open by DESIGN.md §4 (Phase 3)
**Decision:**
1. `TouchArchitectureRulesCanFailTest` checks rules 1 to 7 against test-only fixture classes in the real layer packages (and one in
   `VASSAL.touchfixture`, outside `VASSAL.touch`) and expects each to fail, and to pass on a clean fixture. A failure caused by a rule
   checking no classes does not count. This also proves the package names in the rules, including the platform rules that still check
   nothing in the main code. Rule 8 has no fixture until JNA is on the classpath.
2. Rule 2 also bans `java.lang.reflect..`, `java.lang.invoke..`, and calls to `Class.forName` (every overload), `Class.newInstance`
   and `loadClass` on any `ClassLoader` subtype in gesture, so the layer rule cannot be bypassed by reflection. DESIGN.md §2 rule 2
   says so.
3. Deadlines are compared by subtraction, as `System.nanoTime()` requires, so a clock near `Long.MAX_VALUE` works. `GestureConfig`
   rejects durations above `MAX_DURATION_MILLIS` (one hour), which keeps every deadline far from overflowing. Phase 6 preferences
   choose their own, narrower range.
4. `onEvent` runs in a `try/finally`, deadline handling included. The `finally` removes an UP's finger, clears everything on CANCEL,
   and returns to Idle when no finger is down and the state is neither Idle nor TapPending. So a handler that throws, on any gesture
   and from any path, cannot leave a finger recorded as down or a gesture open with no finger (found in the second review).
**Why:** found in review. Coordinates near `Double.MAX_VALUE` can still make a centroid or delta infinite; real screens are far from
that, so it is left alone.

## 2026-12-30: Rule 2 narrowed to core Java with no clock, thread or OS classes (Phase 3)

**Phase:** 3 (Gesture recognizer)
**Depends on:** 2026-12-30 Review fixes: rules proven to fail, no reflection in gesture, wrap-safe deadlines (Phase 3)
**Decision:** rule 2 allows `gesture` only `api` and the packages `java.lang`, `java.util` and `java.util.function`, without
subpackages (as rule 1 does for `api`), and bans `System`, `Runtime`, `ProcessBuilder`, `Process`, `ProcessHandle`, `Thread` and its
subclasses, `Timer`, `TimerTask`, `Date` and `Calendar` and its subclasses. The `Class.forName`, `Class.newInstance` and `loadClass`
bans stay. `TouchArchitectureRulesCanFailTest` has a failing fixture for the clock (`System.nanoTime`, `Instant.now`), a thread, a
process, files and the network. DESIGN.md §2 rule 2 says so; its Status line lists the amendments made after approval.
**Why:** found in the second review. Allowing all of `java.lang..`, `java.io..`, `java.net..` and `java.nio..` left the CLAUDE.md
"no OS API" rule and the §4 "never reads a clock" rule to review alone. The recognizer needs nothing outside the allowed set, so
ArchUnit can now enforce both.

## 2026-12-30: Rule 2 also bans service loading, resource bundles and time zones; every ban has a fixture (Phase 3)

**Phase:** 3 (Gesture recognizer)
**Depends on:** 2026-12-30 Rule 2 narrowed to core Java with no clock, thread or OS classes (Phase 3)
**Decision:** rule 2 also bans `ServiceLoader`, and `ResourceBundle` and `TimeZone` with their subclasses. Every class in the rule 2
ban list now has a failing fixture in `TouchArchitectureRulesCanFailTest`. Where a ban covers subclasses, the fixture uses a JDK
subclass (`GregorianCalendar`, `SimpleTimeZone`, `ListResourceBundle`), which proves the subclass part.
**Why:** found in the third review: `ServiceLoader.load(TouchSource.class)` would give gesture the platform adapters and break rules
4 and 7, and `ResourceBundle.getBundle` creates a class named in a string. `TimeZone` reads the OS zone; it was found by checking
every other allowed `java.lang` and `java.util` class for a way around the rule. The remaining routes need a banned type: resources
need `java.io` or `java.net`, and `Module` or `ModuleLayer` lead only to `ClassLoader.loadClass`.

## 2026-12-30: What the recognizer guarantees when a handler throws (Phase 3)

**Phase:** 3 (Gesture recognizer)
**Depends on:** 2026-12-30 Review fixes: rules proven to fail, no reflection in gesture, wrap-safe deadlines (Phase 3)
**Decision:** if the handler throws, the exception reaches the caller of `onEvent` or `onTick`, and the recognizer's own state stays
consistent: no finger is left recorded as down, and the state matches the fingers that are down. The handler is not promised an END
or CANCEL for a BEGIN it threw on, or for a BEGIN that the same event would have ended. Two places emit and then keep working on the
same event: a long press that falls due during a late UP, and an UP beyond the slop handled as a MOVE first. The rest of that event
is lost. "Every BEGIN gets an END or CANCEL" (DESIGN.md §4) holds for a handler that does not throw. Item 4 of the review-fixes entry
means this.
**Why:** found in the third review. Integration (Phase 4) must not throw from the handler; if it does, the recognizer stays usable
but the integration's own gesture state may be stale.

## 2026-12-30: Threat model for the layer rules; rule 2 ban list set by it; rule 9 (Phase 3)

**Phase:** 3 (Gesture recognizer)
**Depends on:** 2026-12-30 Rule 2 also bans service loading, resource bundles and time zones; every ban has a fixture (Phase 3)
**Decision:**
1. Threat model: the ArchUnit rules catch accidental or convenient misuse by an honest contributor, not a deliberate bypass, which code
   review catches. A ban is added only for a class such a contributor might plausibly use. This supersedes the "every other route"
   sweep of the entry above.
2. Rule 2 bans `System`, `Thread`, `Timer`, `TimerTask`, `Date`, `Calendar` and `ServiceLoader` (with their nested classes), plus the
   `Class.forName`, `Class.newInstance` and `loadClass` calls, on top of the package allowlist (`api`, `java.lang`, `java.util`,
   `java.util.function`). The bans on `Runtime`, `ProcessBuilder`, `Process`, `ProcessHandle`, `ResourceBundle`, `TimeZone` and the
   subclass checks are dropped: nobody writing a recognizer reaches for them by accident. Each remaining ban keeps its own fixture.
3. Rule 9: `integration` depends on no class in `platform..`, as DESIGN.md §2 already said in its layer table. Fixture:
   `VASSAL.touch.integration.archfixture.IntegrationFixtures`.
4. Accepted residuals (known, left open on purpose; a review lists a new one here as a nit, not a should-fix):
   - rule 2: `Runtime`, `Process`, `ProcessBuilder`, `ProcessHandle`, `ThreadGroup`; `new Formatter(fileName)` (writes a file);
     `Integer.getInteger`, `Long.getLong`, `Boolean.getBoolean` (system properties); `Locale.getDefault`, `TimeZone`, `ResourceBundle`;
     subclasses of a banned class used without naming it (`GregorianCalendar`); `Throwable.printStackTrace`; `new Random()` and
     `UUID.randomUUID()` (seeded from the clock or the OS).
   - rules 5 and 7: a class placed directly in `VASSAL.touch.platform` is outside the rule 5 slices; ArchUnit cannot see
     `META-INF/services` files or class names in strings. None exist yet; Phase 5 reviews them.
5. Found in the fourth review: `Pan(BEGIN)` and `Pan(UPDATE)` were emitted before `lastCentroid` was set, and `endMulti` emitted
   before `kind` was cleared. Every emit site now sets all state first, except the CANCEL emits in `cancelActive`, whose state
   the `finally` in `onEvent` clears. So the "handler throws" entry above holds as written, if `cancelActive` is only called
   from inside `onEvent`.
   `FakeTouchSource.stop()` clears its state before it calls the sink.
**Why:** each review found one more JDK route and blocked the merge; without a threat model that has no end. Severity definitions
that go with it are in CLAUDE.md (Workflow).

## 2026-12-30: Agent roles became session modes; a Reviewer agent is added (Phase 3)

**Phase:** 3 (Gesture recognizer)
**Depends on:** the Phase 0 agent roles (journal section 3, not recorded in this file); 2026-12-29 Touch code lives in
vassal-app packages (Phase 2)
**Decision:** the five Phase 0 roles are not separate agents. The Explorer stays a read-only subagent (Phase 1).
The Architect is plan mode in the main session, with the human's approval as the gate (Phases 2 and 3). The
Implementer and the Test writer are main sessions. The Reviewer becomes a project subagent,
`.claude/agents/reviewer.md`: read-only, fresh context, it reviews a phase branch against DESIGN.md, DECISIONS.md
and the CLAUDE.md layer rules before the branch is merged. From Phase 4 on, tests written before the code (the 4a
characterisation tests) run in a session of their own, separate from the session that writes the code.
**Why:** the token rules (subagents only for wide searches or when asked) and one-session phase prompts turned roles
into phases. That cost nothing for the Architect, whose value is the approval gate. It did cost independence: in
Phase 3 one session wrote both the recognizer and its tests, and nothing reviewed the logic with fresh eyes.
ArchUnit checks the layer rules but not behaviour. A Reviewer subagent and separate test sessions restore that
independence at the cost of one extra session per phase.
**Open:** whether the Reviewer finds enough to be worth its cost; check after its first runs on Phase 3 and Phase 4.

## 2026-12-30: Replay test of the Phase 1 captures (Phase 3)

**Phase:** 3 (Gesture recognizer), added after Phase 3 and before Phase 4; not in the DESIGN.md §10 plan
**Depends on:** 2026-12-12 Linux touch input (Phase 1); 2026-12-29 Clock-free recognizer and its default thresholds (Phase 2)
**Decision:** `T/touch/gesture/GestureReplayTest` replays real finger data through `GestureRecognizer` with the default
thresholds. Its fixtures (`vassal-app/src/test/resources/VASSAL/touch/replay/<config>-g<step>.csv`, 28 files, about 350 KB)
come from the Phase 1 `xinput test-xi2 --root` captures of the four XToolkit sessions (wayland100, wayland150, xorg-100,
xorg150; the WLToolkit runs had no XI2 touches), converted by `docs/touch/tools/xi2_to_replay.py`. Each line is one XI2
TouchBegin, TouchUpdate or TouchEnd: X server time in ms, touch id, root x and y, and the `emulating` flag as
`pointerEmulated`. The test builds each `TouchEvent` with every finger that is down, as a Tier 2 source would. Each step gets
the gesture PROTOCOL.md asked for: steps 1 to 4 an exact sequence, step 5 a pan to the right and no pinch, step 6 one pinch
that goes below 0.5 and then above 1.0, step 7 no single-finger gesture.
**Result (2026-12-30):** all 28 pass. The recognizer finds the intended gesture in every take, with defaults chosen in
Phase 2 without these numbers. Two takes show behaviour that integration must handle:
1. xorg150 step 7 (three-finger tap): only two fingers registered, one slid 32 px in 40 ms, and the recognizer emits a
   `Pinch` that ends at scale 1.05. The test pins this as known; see FOLLOWUPS.md.
2. wayland100 step 5: a finger landed about 110 ms before the second and slid past the slop, so `Drag(BEGIN)` and then
   `Drag(CANCEL)` came before the `Pan`. That is the designed behaviour (§4, second DOWN), and integration must undo or
   ignore a cancelled drag.
**Preconditions:** XI2 root coordinates equal AWT logical pixels at scale 1.0 (Phase 1 finding 3). On xorg150 the X
pixels are smaller on the glass (2560x1600 framebuffer for a 1920x1200 panel), so the same px thresholds are about 0.75x as
long physically there; the takes still pass. One laptop, one person, one take per step: this is not a threshold study.
**Why:** before Phase 4 builds on the recognizer, it had only seen scripted events. The captures already existed, so this
costs no hardware session and runs on CI.

## 2026-12-30: Architect, Implementer and Test writer from Phase 4 (Phase 4)

**Phase:** 4 (VASSAL integration), decided before Phase 4 starts
**Depends on:** 2026-12-30 Agent roles became session modes; a Reviewer agent is added (Phase 3)
**Decision:** this refines the roles entry above for the three roles it left as session modes.
1. Architect: stays plan mode in the main session, with the human's approval as the gate. It is not redundant after
   DESIGN.md: each phase plan fills design gaps (Phase 3 needed four, each a DECISIONS entry) and fixes the public
   signatures the test writer works from. The Windows design after its spike (DESIGN.md §5.3) is Architect work, as a
   DESIGN.md amendment the human approves.
2. Implementer: the main session that holds the approved plan. No agent: a cold subagent would lose the plan context.
   It may change a test the test writer wrote only with a spec reason in the commit message; the reviewer checks those.
3. Test writer: a project subagent, `.claude/agents/test-writer.md`. It reads the spec and the public signatures of
   stubs, never the implementation bodies, and writes only under `src/test`. Order in a code phase: plan (signatures) ->
   human approval -> stubs committed -> test writer -> main session checks the tests against the spec and commits them ->
   implementation until they pass -> reviewer.
4. Characterisation tests on existing VASSAL code (Phase 4a) stay a main session of their own: they must read the code
   they pin, so a spec-only test writer cannot write them.
**Why:** in Phase 3 one session wrote the recognizer and its tests, and four review rounds found gaps that tests
written from the spec alone might have caught. The reviewer restores independence after the code; the test writer
restores it before.
**Preconditions:** the independence holds only if the test writer's prompt names stubs, not finished code, and the
signatures are fixed before it runs. Instructions keep it from reading method bodies; no tool setting enforces that
(accepted residual).
**Open:** which model the test writer needs (it inherits the session model; the reviewer's cost is an open question
too, journal 2026-12-30). Check after its first run in Phase 4b.

## 2026-12-30: Test-writer calibration on the Phase 3 recognizer (Phase 4)

**Phase:** 4 (VASSAL integration), before Phase 4b
**Depends on:** 2026-12-30 Architect, Implementer and Test writer from Phase 4 (Phase 4)
**Decision:** the `test-writer` agent, on Sonnet, wrote `GestureRecognizerSpecTest` (85 tests) for the finished
`GestureRecognizer` from DESIGN.md §3 and §4 and the Phase 3 recognizer entries, reading only the public declarations.
It took 63,130 tokens, 8 tool calls and 233 s. One test failed. Reconciled against `GestureRecognizerTest`:
- A (fails on the code): 0. No bug found.
- B (duplicates an existing test): 61, dropped.
- C (new coverage): 21, moved into `GestureRecognizerTest` with their citations: slop and deadline boundaries on the
  event path, repeated `onTick`, a late MOVE beyond the slop, the pan and pinch ratio winner, the 1 px span floor,
  `pointerEmulated` on a second tap, on a long press and on a pinch, wrap-safe double-tap intervals and late events,
  `GestureConfig` validation, and two handler-throws paths.
- D (agent error): 3, dropped. All three fed invalid input: a DOWN again for a finger already down, with the time back
  at 0. Cause: each `FakeTouchSource.Script.play` starts with no finger down (FakeTouchSource.java:299-334). In the
  failing test, a centroid move of exactly 20 px then started the Pan one MOVE early (spec gap 1).
- E (existing tests that pin behaviour the spec does not state): 8 gaps, below.
Spec gaps. The code decided each one. None changes behaviour; each needs a line in DESIGN.md §4 or none:
1. Pan and Pinch start at exactly the threshold (`>=`, GestureRecognizer.java:352), but the slop needs strictly more
   (`>`, :442). §4 says "first threshold passed"; the Phase 2 entry says "start at 20 px". Tests:
   `panStartsAtExactlyTheThreshold`, `pinchStartsAtExactlyTheThreshold`, `downMoveWithinSlopDoesNothing`.
2. Gesture field values: `timeNanos` is the event's time (:243, :299). Drag start is the down point (:243). LongPress,
   and every CANCEL or END, carries the finger's current position (:196, :304, :411, :414); only Tap and DoubleTap are
   stated (the DOWN point). Nearly every row test pins this.
3. In LongPressed, a MOVE within the slop emits nothing (:253-261).
4. In Multi, the END carries the UP's own position (the jump to it), because an UP first updates the point
   (:123-126, :386-403). Tests: `multiPanUpWithItsOwnPositionEndsWithTheJumpToIt`, `multiPinchUpWithItsOwnPosition...`.
5. A Multi UP before Pan or Pinch is decided emits nothing and goes to Cancelled (:306-311, :398-400).
6. After a handler throws on Pan BEGIN or UPDATE, the next delta is measured from the event that threw (:362-374).
   Tests: `aHandlerThrowingOnPanBegin...`, `...OnPanUpdate...`. The handler-throws entry does not promise this.
7. The 1 px span floor applies to the scale only (:446). The pinch threshold uses the raw spans (:351). Item 5 of the
   details entry says only "spans below 1 px count as 1 px".
8. Rules stated only in code or Javadoc: the api record validation (TouchPoint id and coordinates, Pinch scale > 0,
   Availability), `GestureConfig` finite and positive values (GestureConfig.java:42), `onTick` "early or more than once
   does no harm" (GestureRecognizer.java:151), and `FakeTouchSource.stop` sending CANCEL once even if the sink throws.
The agent also reported two gaps that the spec does decide. The tie goes to Pan (details item 2). The long press is
disarmed in Multi, because the table has no deadline row for Multi.
**Questions for the human:** gaps 1, 4, 6 and 7: should DESIGN.md §4 state the code's choice, or should the choice
change? Gaps 2, 3, 5 and 8 follow from the code's structure; say if you want them written into §4 too.
**Resolved 2026-12-30:** the human chose to write gaps 2, 3, 4 and 5 into DESIGN.md §4 as the code decided them,
because the Phase 4b bridge relies on them and its test writer reads only the spec. Gaps 1, 6, 7 and 8 stay open.
**Coverage** (IntelliJ, `GestureRecognizer` branches): `GestureRecognizerTest` before 101/110 (91.8%), after 102/110
(92.7%); the new branch is the DoubleTap `emulated` short-circuit (:285). The remaining branches are guards the spec
makes unreachable: switch paths with no case (:110, :348), the changed point missing from an event (:176, ruled out by
`TouchEvent`), a deadline in another state (:198), and a second finger's MOVE or UP in a one-finger state (:237, :248,
:254, :276; the §4 row "second DOWN" always goes to Multi).
**Steering** (`.claude/agents/test-writer.md`): input streams must be valid (times never go down across scripts, no
repeated DOWN, how a harness carries state between calls). Inputs stay off threshold boundaries the spec leaves open.
Citations name the real source, and a rule found only in Javadoc is a spec gap. Javadoc is read with grep, not a ranged
Read (the agent saw one line of a method body that way). A failing test is reported, not weakened. In a new worktree
the build needs `-am`.
**Verdict on the Open line:** Sonnet is enough for the test writer in Phase 4b, with the main session reconciling its
tests as planned. It made no false bug claim, diagnosed its own failing test correctly, found 21 cases four reviews had
not added, and reported real gaps. Its errors were harness use and citation labels, which the steering now covers.
**Preconditions:** one run on a pure state machine with a full spec. Phase 4b tests VASSAL integration with mocks,
where the api surface is larger. Check the first 4b run with the same buckets before relying on it.

## 2026-12-30: N1 result: a finger drags a piece on Xorg, not on XWayland (Phase 4)

**Phase:** 4 (VASSAL integration), a hardware hand-back before 4b
**Depends on:** DESIGN.md §6 "Drag-and-drop risk" and §9 row N1; 2026-12-12 Linux touch input (Phase 1)
**Result (human, touch laptop, today's VASSAL with touch off, one-finger piece drag):**
- Xorg: the piece moves and drops, a drag image follows the finger, no `errorLog` exception.
- XWayland: the piece does not move, no drag image, no `errorLog` exception.
**Follow-up checks (human, XWayland):** a mouse drag of a piece works; a finger press selects the piece; a finger drag on
empty map space draws a band-select box. So the emulated press and drag stream reaches `Map` and `KeyBufferer`, and Swing
DnD works on XWayland with a mouse. Only DnD driven by the emulated (touch) pointer fails there, silently.
**Capture (human, XWayland, 2026-12-30):** IntelliJ log points in `PieceMover` (no source change), Player started directly
in Debug, one mouse drag then one finger drag. Both drags use `DragHandlerNoImage` (its `dragGestureRecognized`, MM/PieceMover.java:2169;
the image handler at :2097 was never hit), so on Linux VASSAL draws its own drag cursor.

| Step | Mouse | Finger |
|---|---|---|
| drag gesture recognised (:2169) | yes | yes |
| `dge.startDrag` returns (:1963, :1971) | yes | yes |
| `drop` on the target (:2057) | yes | **no** |
| `dragDropEnd` (:1990) | `success=true` | **`success=false`** |

`action=0` in both, so it does not tell them apart. The `startDrag call` line logged twice per drag, which is most likely the debugger
stopping twice on a statement that spans several lines, not two calls.
**What this shows:** with a finger on XWayland the drag starts normally and then ends without a drop, with no exception. The
fault is after `startDrag`, inside the AWT/X11 drag loop. The drag cursor also did not show, and it is drawn from drag motion
events, so the loop probably got no motion from the emulated pointer at all. That is a guess (possibly a pointer grab XWayland
does not give to an emulated touch pointer), not verified.
**Constraint for the seam:** DESIGN.md §6 plans the legacy `performDrop` path by keeping DnD from starting for a touch drag. A mouse
drag works on XWayland, so the seam must act only for a finger. Tier 1 is assumed not to tell them apart (2026-12-29 Linux Tier 1
first, **Cost**; DESIGN.md §9 N3 is still open), so unless N3 finds a field, Tier 1 cannot choose per drag. "Fall back when `dragDropEnd` fails" is no good either: a mouse drag dropped off the map or cancelled also ends
with `success=false`. The options are for the seam entry to weigh (for example Tier 2 telling finger from mouse through XI2, or a
preference); none is chosen here.
**Consequence for 4b:** per the 4b prompt, N1 failed on one configuration, so 4b stops before any drag code and writes the
seam design as a separate entry for approval. Tap, double-tap, long press, pan and pinch do not depend on N1.

## 2026-12-30: Pinch keeps the map point under the fingers (Phase 4)

**Phase:** 4 (VASSAL integration), found while checking the 4b prompt against the 4a tests
**Depends on:** DESIGN.md §6 pinch row; Phase 4a `ZoomerTest` (TEST_BASELINE "Phase 4a characterisation tests")
**Decision:** DESIGN.md §6 said `centerAt` keeps the centroid under the fingers. It does not: `Map.centerAt` puts the given map point
in the middle of the view (Map.java:3325-3342). The bridge instead keeps the map point `m` (under the centroid at `Pinch(BEGIN)`) at the
centroid's current viewport position `v` (component point minus view position): after `setZoomFactor`, it calls `centerAt(c, 0, 0)` where `c` is the map point
`componentToMap(mapToComponent(m) + (viewport size / 2 - v))` (Map.java:1488, 1590), at the new zoom.
**Why:** a pinch off the view centre would otherwise jump the map. Tolerance 0, because with a tolerance `centerAt` may not scroll
at all (`ZoomerTest.centerAtWithinToleranceDoesNotScroll`).
**Preconditions:** the map can scroll that far. Near a map edge `centerAt` clamps (Map.java:3335-3336), so the point drifts off the
fingers there. Rounding can shift it by up to `zoom / 2 + 1` component pixels, because `Map.scale` truncates to whole map points
(Map.java:1386) and one map point is `zoom` pixels wide (corrected 2026-12-31: this said one pixel, which is false above zoom 1). The
bridge keeps `m` unrounded and computes from the pinch's BEGIN zoom and point each time, so the error does not add up. Pinch runs with the centre-copy suppression set after its first step
(`afterSetZoomFactorClampedCenterAtKeepsRequestedCentre`); the 4b tests use the `ZoomerTest` set-up to cover it.

## 2026-12-31: Drag seam: wait for a source that can tell a finger from a mouse (Phase 4)

**Phase:** 4 (VASSAL integration)
**Depends on:** 2026-12-30 N1 result: a finger drags a piece on Xorg, not on XWayland (Phase 4); DESIGN.md §6 "Drag-and-drop risk", §9 N3
**Decision:** 4b changes no drag code. The seam waits until a source can tell a finger from a mouse: Tier 2, or Tier 1 if N3 finds a field.
**Design for later:** one more condition in the drag gate of `Map.addTo` (Map.java:972-977), which refuses DnD while the active source
reports an emulated finger down on that view, on XWayland only. The emulated press, drag and release then reach `PieceMover`'s legacy
path and `performDrop` (MM/PieceMover.java:1367-1371, 1401).
**Preconditions of that design:** the source marks fingers reliably, and the finger is known before DnD starts. Events re-posted with
`invokeLater` can be too late for that, so the source's own thread must set the flag. Neither is verified.
**Why not the alternatives:** a preference would also take DnD away from the mouse, which works on XWayland. Falling back when
`dragDropEnd` fails is wrong for a mouse drag that was cancelled or dropped off the map, which ends the same way.
**Consequence:** until then a finger cannot drag a piece on XWayland, the same as in today's VASSAL. On Xorg it can.

## 2026-12-31: Bridge rules that DESIGN.md §6 leaves open (Phase 4)

**Phase:** 4 (VASSAL integration)
**Depends on:** DESIGN.md §3 and §6; TEST_BASELINE "Phase 4a characterisation tests"; 2026-12-30 Pinch keeps the map point under the
fingers (Phase 4)
**Decision:**
(Rules 6, 7 and 15 were replaced on 2027-01-01 by "A touch belongs to a window, and a source can report failure".)
1. Kinds of synthetic event: only a `MOUSE_RELEASED` with `clickCount=2`, button 1, or with `popupTrigger=true`, button 3, `clickCount=1`.
   Never a main-button release with `clickCount=1`, because `PieceMover` drops on it even without a press (`releaseWithoutPressDrops`).
2. Order: the real release must be handled completely before the synthetic one. Otherwise the synthetic release resolves an open band-select
   (`buttonThreeReleaseDuringBandSelectResolvesIt`), or clears `PieceMover.dragBegin` (MM/PieceMover.java:1373), so that the real release
   then drops. Tier 1 meets this: it sees the release before the view's listeners do, but integration re-posts its event with `invokeLater`,
   so the gesture runs after that AWT event is finished (reason corrected 2027-01-01). Precondition: no listener of that release opens a modal
   dialog. If one does, the gesture runs while the dialog is open, and the dialog check drops its synthetic event. Tier 2 may not: XI2 events come over another connection and can overtake the AWT release.
   Guard for both: a posted synthetic event is dropped if a real mouse button is down on that view when it is due. This also covers a new press
   that arrives in between. The cost is that Tier 2 may lose a menu or a double tap; Phase 5 decides whether it should wait instead.
3. Long press after movement: `LongPress(END)` sends nothing if the finger was ever more than VASSAL's drag threshold
   (`GlobalOptions.getDragThreshold`) from its DOWN point on the x or the y axis. The recognizer's slop is wider, so a piece drag may
   have begun, and `MenuDisplayer` does not check that for a popup trigger (`triggerIgnoresBreachedThresholdAndLasso`).
4. Press point: the bridge keeps the finger's DOWN point. `LongPress` carries the current position, which can be a slop away.
5. `pointerEmulated` makes no difference yet. `Tap` and `Drag` do nothing with either value, because mode B is not built. The other
   gestures act the same in both modes.
6. Finding the map: the map view must be the deepest component at the point, so a toolbar, an inset over the map or a clipped part of the
   view does not count. `Pan` and `Pinch` keep the map they began on.
7. Fingers and windows: `TouchEvent` names no window. A finger belongs to the window of the map view it landed on, until it lifts, and
   each window's recognizer sees only its own fingers. A finger that lands on no map view is ignored. Where map windows overlap on the
   screen, the map with the latest real press wins. That is right if the real press comes before the touch DOWN (Tier 1).
8. "Has a window" (§3, Lifecycle) means that the view is showing in one. A window is attached when its first map view shows, and
   detached when its last one no longer does.
9. `PrivateMap` (N9): `Map.mouseReleased` does not pass through the view's listener gate, so registering through the gated methods is
   not enough. The bridge acts only if the map is a mouse listener of its own view at that moment. So a private map that the
   player may see but not access gets no touch pan or zoom either.
10. Pan: moves by whole pixels, carries the fraction over, and stays within the map. It first clears the auto-centre suppression, as the
    wheel handlers do (M/tools/ScrollPane.java:120), so the next zoom keeps the place the user panned to.
11. Pinch limits: the zoom stays between 0.05 and 8.0, or the zoom at BEGIN if that is outside. With no limit a very small zoom gives a view
    0 pixels wide.
12. Any CANCEL (gesture or touch event) also drops a zoom step that is still pending. The map stays at the last zoom applied.
13. A pinch whose scale stays near 1.0 is not filtered. One take is too little to choose a band; the follow-up stays open for Phase 5.
14. (Human, 2026-12-31, from the test writer's spec gaps) `Pan(END)` and `Pinch(END)` apply their last movement, and a zoom step still
    pending at END is carried out. Precondition: the END is not a CANCEL.
15. (Human, 2026-12-31, same) Where map windows overlap and none of those maps had a real press yet, the map whose window was attached first
    gets the finger. It may be the hidden one; only a source whose DOWN can come before the real press (Tier 2) gets into this case.
16. (Human, 2026-12-31, from the review) A long press on empty map space stays equal to a right-click: a map with a `MapCenterer` centres
    there (MM/MapCenterer.java:80-96). With Tier 1 a mouse hold of 600 ms on empty space does it too, on release.
**Known limits:** a long press on one piece of a multiple selection opens the menu for that piece only, because the real release has
already reduced the selection to it (MM/KeyBufferer.java:391). While an LOS thread or a rotation is on the map's listener stack, a synthetic
release goes to it, as `Map` dispatch does with every event.
**Why:** §6 names the action for each gesture but not these cases. Each choice prefers doing nothing over moving a piece by mistake.

## 2026-12-31: A source that stops later looks like a routine CANCEL (Phase 4)

**Phase:** 4 (VASSAL integration)
**Depends on:** DESIGN.md §5.1, last bullet; §3 `TouchSource`
**Replaced in part** on 2027-01-01 by "A touch belongs to a window, and a source can report failure": there is now a failure signal, and a lower source is tried.
**Decision:** §5.1 asks for the fallback, with reason `FAILED`, when a source sends CANCEL and stops. The api has no signal for "stopped",
and a CANCEL alone is routine. So 4b treats every CANCEL alike: gestures end, pending work is dropped, and later events still work.
It cannot log `FAILED` in this case. When `probe` or `start` throws, it does. If `start` throws, no lower source is tried, because §5.1
says "same fallback" as when none is available.
**Preconditions:** the mouse behaves as today after such a stop, because integration only adds listeners and never takes an event away.
**Open:** Phase 5 decides whether `TouchSource` needs a stop signal, and whether a failed Tier 2 should fall back to Tier 1.

## 2027-01-01: Build or reuse: no library replaces the recognizer or the adapters (Phase 5)

**Phase:** 5 (platform adapters), checked before 5a. This question belonged in Phase 1; it was asked late.
**Depends on:** 2026-12-29 JNA deferred to Linux Tier 2 and Windows (Phase 2); 2026-12-29 Clock-free recognizer and its default thresholds (Phase 2)
**Decision:** keep our own recognizer and write our own adapters. JNA stays the only planned runtime dependency. Two projects are reading
material for the adapters: JogAmp NEWT (Linux, 5b) and FastTouch (Windows spike). No code is copied from either.
**Evidence** (web search, then the repositories on 2027-01-01; read, not run; the search was not exhaustive):

| Project | What it is | Why it is not used |
|---|---|---|
| libGDX `GestureDetector` (Apache 2.0, active) | tap, long press, pan, pinch, fling; 484 lines | Needs a port: it uses the global `Gdx.input`, libGDX's `Timer` and `Vector2`, which layer rule 2 does not allow. Ours is 456 lines, tested, and replays the Phase 1 captures |
| JogAmp NEWT (`sgothel/jogl` at `81433da`, mostly BSD 2-clause, active) | XI2 touch in C, through JNI | It selects touch on windows that NEWT creates, not on an AWT window, so it does not answer U1 |
| FastTouch (`andrestubbe/FastTouch` at `f97f688`, alpha) | `WM_POINTER` on a `JFrame`, through JNI | One window per process, found by its title; VASSAL can have several map windows. The README says MIT, but the repository has no licence file |
| libjam-mt (last push 2015) | Linux multi-touch | Reads `/dev/input` and needs root |
| lectureStudio stylus (Apache 2.0, last push 2024) | pen input for Swing on Linux, macOS, Windows | Made for pens; no XI2 touch code found in its Linux part |
| MT4j (the `mschoettle/mt4j` fork is archived) | a complete multi-touch framework | The application has to be built on it |
| JavaFX in a `JFXPanel` | touch events in its API | Its input comes through AWT, which has no multi-touch (JDK-8090141) |

**Why:** the hard part of the platform layer is living beside the mouse events that the OS emulates and beside Swing drag-and-drop (U1, N2).
None of these projects was seen to solve that, so a library would not save the hardware runs. For the recognizer, a port costs about as much as the code it replaces.
**Preconditions:** before any code is copied after all, check its licence against VASSAL's LGPL and write a new entry. FastTouch
without a licence file is for reading only.
**Look again if:** 5b shows that JNA cannot do the XI2 selection, or a maintained Swing touch library appears.

## 2027-01-01: A touch source sees only VASSAL's windows, and rules for native code (Phase 5)

**Status:** accepted by the human, 2027-01-01. **Phase:** 5 (platform adapters). **Settles:** SEC-1, SEC-4
**Depends on:** 2026-12-12 Linux touch input (Phase 1); 2026-12-29 JNA deferred to Linux Tier 2 and Windows (Phase 2)
**Decision:** DESIGN.md §5.5. A source reports touches only for attached windows, and takes in nothing from outside VASSAL's own windows. Root-window and raw XI2
selections, `/dev/input`, global hooks and event taps are out. If the limited way fails, the source is not available. Native code on X11 runs on its own connection
and thread; on every OS it changes nothing process-wide, holds its callbacks, and undoes everything.
**Why:** X11 sends raw events to the root windows at all times, also while another client holds a grab (XI2 protocol). VASSAL would then receive touches meant for other
programs, for example an on-screen keyboard. A player who turns touch on for a map does not expect that, and filtering afterwards is a promise nobody can check.
**Cost, known in advance:** the Phase 1 evidence for mode A comes from a client that selected on the root. With the window only, 5b may find that the emulated mouse events
stop (mode B, or no Tier 2), or that no touch arrives. Then it comes back to the human with three choices: build mode B; allow a narrow exception, for example raw events
only while a finger is already down in a VASSAL window; or drop Tier 2, which leaves Linux with one finger and no pan or pinch.
**Not enforced by a test:** ArchUnit cannot see native selections. One sink per window (next entry) helps, because a touch from elsewhere has nowhere to go.

## 2027-01-01: A touch belongs to a window, and a source can report failure (Phase 5)

**Status:** accepted by the human, 2027-01-01. **Phase:** 5 (platform adapters), to be built before 5a. **Settles:** SEC-2 and the failure half of SEC-3
**Depends on:** 2026-12-31 Bridge rules that DESIGN.md §6 leaves open (Phase 4); 2026-12-31 A source that stops later looks like a routine CANCEL (Phase 4)
**Decision:**
1. `start(Consumer<Availability> onFailure)` and `attach(Object awtWindow, Consumer<TouchEvent> sink)` replace `start(sink)` and `attach(window)`. `TouchEvent` and the gesture layer do not change.
2. A failed source is stopped, and the available source with the next lower priority takes over (DESIGN.md §5.1).
3. A finger is ignored if something lies above the map, a menu is open or a modal dialog blocks the window (DESIGN.md §6, "Which map a touch belongs to").
**Replaces:** "Bridge rules" 6 (search from the root pane, not the map's pane), 7 and 15 (the source names the window; the latest real press no longer decides); and in "A source that stops later",
the lines "If `start` throws, no lower source is tried" and "the api has no signal for stopped". Its precondition "the mouse behaves as today after such a stop, because
integration never takes an event away" holds for integration only: a native source can take events away while it runs (next entry).
**Why a sink per window, not a window field in `TouchEvent`:** the recognizer reads `TouchEvent` and has no use for a window, and a source cannot forget to fill it in.
**Why now:** only test code implements `TouchSource` today (`FakeTouchSource` and `IntegrationHarness.Source`). After 5a, Tier 1 and its tests would change too.
**Preconditions:** the OS delivers a touch to the window the user sees at that point. An api change, so `startThrowingFallsBackWithoutTryingALowerSource` changes with this entry as its reason.

## 2027-01-01: Tier 2 ships only if fingers keep working outside the map (Phase 5)

**Status:** accepted by the human, 2027-01-01. **Phase:** 5 (platform adapters). **Settles:** the other half of SEC-3
**Depends on:** the two entries above; DESIGN.md §9 U1 and N10
**Decision:** with Tier 2 on, a finger must still work as a mouse on every component that is not a map. 5b measures it (N10). If it does not, Tier 2 does not ship in that form, and
there is no option to turn it on anyway.
**Why:** the XI2 protocol delivers a touch to a window as a touch if a client selected touch there, and as a pointer event only otherwise. Integration ignores fingers that are not on
a map, so toolbars, chat and menus could stop answering to fingers. That would make touch worse than having it off.
**Look again if:** mode B is built for the whole window and not only for the map.

## 2027-01-01: Fallback and hit-test details (Phase 5)

**Status:** accepted by the human with the 5a-0 plan, 2027-01-01. **Phase:** 5 (platform adapters), built in 5a-0
**Depends on:** 2027-01-01 A touch belongs to a window, and a source can report failure (Phase 5); DESIGN.md §5.1 and §6 "Which map a touch belongs to"
**Decision:**
1. A source that fails while it takes over is handled like any other failed one: it is stopped, and the next lower source starts afresh on all current windows. This goes on until one
   source has every window or none is left. Each source is tried at most once, so none gets a window twice.
2. Every source is probed once, when touch is first used. A later fallback uses that answer. A source that is no longer available by then throws from `start`, which is a failure too.
3. Pan and pinch run the three checks of §6 when they begin. If one fails, that whole gesture does nothing, also if the obstacle goes away before it ends. Once begun, they are not checked again.
4. The root pane is found as the topmost ancestor of the map view below its `Window`. This is the same component as the frame's root pane.
5. With no source left, the listeners that integration added to the map views stay and do nothing. Maps added later get none.
6. An exception from `detach` is logged only. It is no failure: §3 names `start`, `attach` and `onFailure`.
**Why:** §5.1 and §6 do not say what happens in these cases. Each choice prefers no touch action over one on the wrong map.
**Preconditions:** 1 holds if `start`, `attach` and `stop` return. 4 holds for Swing windows, where the root pane is the only child of the window.
**Not tested:** the production readers of "menu open" and "all windows" (`TouchSupport.INSTANCE`) need a display. The rule for dialogs itself is tested with mocks.

## 2027-01-01: Tier 1 listens through the toolkit, and when its finger ends (Phase 5)

**Status:** accepted by the human with the 5a plan, 2027-01-01. **Phase:** 5 (platform adapters)
**Depends on:** 2026-12-29 Linux Tier 1 first (Phase 2); 2026-12-31 Bridge rules that DESIGN.md §6 leaves open, 2 and 3 (Phase 4); 2027-01-01 A touch belongs to a window (Phase 5)
**Decision:**
1. One `AWTEventListener` (mouse and mouse-motion masks) replaces the listeners on "each attached window's map views" of DESIGN.md §5.2. `attach` names only a
   window, and rule 3 hides which component is a map. A mouse listener on every component would take events from their parents.
2. An event belongs to the nearest `Window` at or above its component, the component included. A dialog owned by a map window is a window of its own.
3. Button 1 only. DRAGGED counts if button 1 is in `getModifiersEx()`, because X11 gives it no button. An event in another window than the finger's gives
   nothing, except a PRESSED in an attached window (4).
4. CANCEL is sent on a second button-1 PRESSED in an attached window (then DOWN), on `detach` of the finger's window and `stop`, and on the first `dragMouseMoved` or
   `dragDropEnd` of each drag. Later notifications of that drag (same `DragSourceContext`) are ignored, because `dragDropEnd` can come after the next finger is down.
   The first one counts also if no finger is down then. `dragEnter` and `dragOver` are not used: `dragMouseMoved` comes before them. CANCEL carries the finger's last position and the time at which it is sent; ignored events do not change that position.
5. Events are stamped on receipt. A stall of more than 600 ms on the event thread between press and release can make a tap a long press. `getWhen()` would not
   prevent that while integration's timer ticks ahead of queued input.
6. No `platform.awt` package yet: nothing is shared. No class is directly in `VASSAL.touch.platform`, so the residual of rules 5 and 7 (2026-12-30 "Threat model for the
   layer rules", 4) stays empty. A test loads the services file, which ArchUnit cannot see.
7. Wrong calls: `start` while started, or while `probe()` is not available, and `attach` before `start` or after `stop` throw `IllegalStateException`. A stopped source may be
   started again, and `stop` also cleans up after a `start` that threw halfway. `onFailure` is never called. `attach` of an attached window acts as
   `detach`, then `attach`. `detach` of an unknown window does nothing. A toolkit that cannot be
   created is `FAILED`. The detail of `UNSUPPORTED_TOOLKIT` names the toolkit class, except for WLToolkit (DESIGN.md §5.4).
**Why:** §5.2 could not be built as written, and did not say when a finger ends without a release. Until the drag notification of 4 arrives, nothing can go wrong: AWT delivers no
RELEASED during a drag, so the source sends no UP, and a long press acts only on its END ("Bridge rules" 3).
**Preconditions:** the methods run on the event thread; the sink does not throw (an exception would reach AWT's dispatch of that mouse event)
and does not call back into the source; drags use
`DragSource.getDefaultDragSource()` (true for VASSAL and Swing's `TransferHandler`).
**Evidence:** JDK 21.0.2 source (`Container.MouseEventTargetFilter`, `XWindow`, `XDragSourceContextPeer`), read, not run. The methods have the same bytecode in JDK 17, apart from
two differences in `Toolkit` and `Component` that do not change what they do.

## 2027-01-01: With Tier 1, a press that closes a menu can count as on the map (Phase 5)

**Status:** accepted by the human with the 5a plan, 2027-01-01. **Phase:** 5 (platform adapters)
**Depends on:** DESIGN.md §6 "Which map a touch belongs to", check 2; the entry above
**Decision:** accepted for Tier 1. A press beside an open menu closes it (`BasicPopupMenuUI.MouseGrabber`) before integration checks the DOWN. On Xorg a quick tap on a menu item can do
so too, because press and release arrive together at lift. So check 2 may pass. A single tap does nothing extra; a hold opens the menu of the piece there, or on empty space centres a map with a `MapCenterer`,
as a right-click does; two quick taps can expand a stack.
**Correction (hardware, 2027-01-01):** on Linux a hold that closes a menu opens none. Its release is lost, so the long press has no END ("Tier 1 on hardware", 4 and 5). The user holds again.
**Why:** each effect only adds to the mouse's, and no piece moves. A fix belongs in integration (FOLLOWUPS.md).
**Look again if:** hardware step 10 of 5a shows more than this, or in 5b, where XI2 events can arrive in another order.

## 2027-01-01: No phase needs more than JDK 17 without the human's approval (Phase 5)

**Status:** decided by the human, 2027-01-01. **Phase:** 5 (platform adapters), and every later phase
**Depends on:** 2026-12-29 JNA deferred to Linux Tier 2 and Windows (Phase 2)
**Decision:** before a phase starts, its plan says whether it needs anything above JDK 17: to compile, to run, or through a new dependency. If it does, no code is written until the
human agrees to a list of what needs it, which version, why, and the alternative on 17. The rule is in CLAUDE.md ("Phases"), the results in DESIGN.md §10.
**Why:** VASSAL 3.8 promises "Java 17 or later" (README.md:15; `<release>17`, pom.xml:47). Touch is optional and must not raise that for everyone.
**Result for 5a:** no. It uses only `java.desktop` classes that exist in JDK 17, and changes no pom.

## 2027-01-01: Tier 1 on hardware (Phase 5)

**Status:** result, recorded from the human's runs. **Phase:** 5 (platform adapters), prompt 5a. Raw answers: `phase5a-hardware-results.md`
**Depends on:** 2027-01-01 Tier 1 listens through the toolkit; 2026-12-30 N1 result; 2026-12-31 Drag seam
**Result (touch laptop, one module, GNOME 46 on Xorg and Wayland):** tap, double-tap, long press, the modal dialog check and the range check (LOS) work in both sessions. No `Exception`
in the error log. Touch off (Xorg only) is as before. Step 5 (Action Button menu) was not run: the module has none.
1. **XWayland, piece drag: touch stays stuck afterwards**, until a mouse click or Alt-Tab. It happens with touch off too, so this code does not cause it. It adds to the N1 result, which
   said only that the piece does not move. Until the drag seam exists, a finger drag of a piece on XWayland costs the user this recovery step.
2. **U2:** the Xorg delay is real without `capture-x11.sh`: PRESSED came 155 to 160 ms after `TOUCH_DOWN` in the four touches that lasted longer, and 3 to 4 ms after `TOUCH_UP` in the two
   shorter ones. So a long press on Xorg needs about 755 ms of contact (155 + 600).
3. **N3:** no `MouseEvent` field tells a finger from a mouse, but the events just before the PRESSED do in the spike logs. Xorg: a button-1 DRAGGED comes first in 27 of 27 finger presses.
   XWayland: a MOVED to the same point comes less than 3 ms before in 24 of 24. The mouse did neither, but it was logged only once per session, so this is a candidate for the drag seam, not
   proof: a mouse pressed while it moves may look the same on XWayland.
4. **Menu after choosing an item:** the next hold opened a menu in three of three tries in both sessions (human, in chat). A hold on the next piece **while the menu is still open** only closes the
   menu and selects that piece (step 10c, both sessions; the first report of step 3 on Xorg was most likely the same). So holding piece after piece opens a menu every second time.
5. **Step 10b, open menu, tap beside it, hold a piece, choose an item: the command is not applied** ("Disorganized" in the module), in both sessions. With the mouse it is.
   **Cause:** the finger's RELEASED is lost when its PRESSED closes a menu. Seen on hardware with `MenuSpike` (touch-spike, human, 2027-01-01): 6 of 6 presses on XWayland (two later ones, made while closing
   the window and perhaps with the mouse, got theirs), and on Xorg 5 of 6
   logged as lost, the sixth without a release either. `Robot` presses in Xephyr lose none, so a simulated mouse does not show it. `KeyBufferer` then keeps the selection box of that tap, because
   a press on a piece does not reset `selection`. The jitter of the next hold stretches the box from the tap to the piece, and its release selects what is in the box instead of the piece.
   **Evidence:** a scratch program with the real `Map`, `KeyBufferer`, `MenuDisplayer`, `PieceMover` and Tier 1 source, driven by `Robot` in Xephyr. Dropping that one release gives the results
   of 10b and of 10c (no second menu); without the drop neither appears. The selection was empty, or, for a hold on the far side of the piece, **held another piece too, so a
   command can act on a piece the user did not choose**.
   **Fix:** `KeyBufferer.mousePressed` drops a box that is still open when button 1 is pressed: that press proves the earlier release was lost. A press of another button
   does not end the box, because a mouse user may press one during a band-select. **Precondition:** the lost release
   is followed by a button-1 press that reaches `KeyBufferer` of the same map (not while another listener, such as the LOS thread, has the map's mouse). Step 10c stays as it is (4).
   **This also changes one case for mouse-only users**, touch off included: `Map.mouseReleased` does not forward a release outside the map view. Drag a box past the map's edge, let go there, then
   click a piece: before, the click resolved the old box; now it selects the piece. Found by reading (review, 2027-01-02), not run. **Accepted by the human, 2027-01-02.**
   **Confirmed on hardware** (human, 2027-01-02, Xorg and XWayland): with another unit between the tap and the held piece, "Disorganized" changes only the held piece.
   **Similar state, checked:** `PieceMover` (`dragBegin`), `LOS_Thread` (`anchor`) and the Tier 1 source (`finger`) start afresh on a press (`dragBegin` not with Shift,
   Ctrl or a second click; no harm found); `RealMouse` is right again at the next release.

## 2027-01-02: XI2 beside AWT: which selection, which mode (Phase 5)

**Status:** result, recorded from the human's runs; accepted by the human with the DESIGN.md amendments, 2027-01-02. What 5c does with it is decided with the 5c plan. **Phase:** 5 (platform adapters), prompt 5b
**Depends on:** 2026-12-12 Linux touch input (Phase 1); 2027-01-01 A touch source sees only VASSAL's windows; 2027-01-01 Tier 2 ships only if fingers keep working outside the map;
2026-12-31 Drag seam; 2026-12-31 Bridge rules, 2; 2027-01-01 Tier 1 on hardware
**Decision:** Tier 2 is possible, in **mode A**. It selects `XI_TouchBegin/Update/End` on the window of `Native.getWindowID`, for the **touchscreen's own (slave) device**, never for the
master pointer. No exception to "A touch source sees only VASSAL's windows" is needed, and mode B is not.

**Evidence** (touch laptop, GNOME 46, stock JDK 21.0.2, JNA 5.19.1, `XiProbe` in `~/IdeaProjects/touch-spike`, logs `logs/log-xi-*`). The gate, per variant and the same in both sessions:

| Selection | XI2 begin/end | AWT PRESSED/RELEASED | Meaning |
|---|---|---|---|
| none | | 7/7 | baseline |
| **own window, touchscreen** | **7/7** | **7/7** | **mode A** |
| own window, master pointer | 0/0 | 7/7 | AWT's child window is found first, so nothing arrives |
| that child window, master pointer | 7/7 | 0/0 | mode B: the emulated mouse is gone |

| Question | Xorg | XWayland |
|---|---|---|
| Q1 all fingers arrive (taps with 1, 2 and 3 fingers) | 28 of 28; one of them has the emulating flag | 28 of 28, the same |
| Q2 AWT events once each | 19 of 19 touches | 19 of 19 |
| Q3 TouchBegin to PRESSED | 151 to 153 ms; a tap under 150 ms: at lift, within 1 ms | 0.5 to 2 ms |
| Q3 TouchEnd to RELEASED | 0.2 to 2.2 ms | 0.1 to 1.1 ms |
| Q3 XI2 before AWT | 52 of 52 | 52 of 52 |
| Q3 finger known before the drag is recognised | 152 ms or more, 10 of 10 | 75 ms or more, 12 of 12 |
| Q4 second finger during a drag | the drag goes on and drops when the **first** finger lifts, 8 of 8 | cannot happen: XI2 ends every touch when the drag starts |
| Q5 mouse presses with an XI2 touch | 0 of 20 | 0 of 20 |
| Q6 AWT position against XI2 root, at 150% and with `uiScale=2` | root divided by the scale, rounded down | the same |
| Q7 delay of TouchBegin (receipt minus server time) | 1.4 to 3.1 ms | 0.2 to 1.5 ms |
| Q8 button, menus, text field, scroll bar with a finger | all react | all react |
| Q9 a refused selection shows in the read-back, without an error handler | yes | yes |
| Q10 press beside an open menu | RELEASED lost 6 of 6, TouchEnd comes 6 of 6 | the same |
| Q11 XI2 events while touch is stuck after a finger drag | (does not happen) | none in 11 of 12 waits; the twelfth came after a mouse click |

1. **Why the device decides.** The X server handles a touch for the slave device first and then again for its master, and AWT listens only to the master (xserver 21.1.12, `mi/mieq.c` and
   `dix/touch.c`, read). That explains all four rows, and why XI2 comes first. AWT listens for buttons on the `getWindowID` window and on a child that covers it.
2. **The Xorg delay (U2) most likely comes from GNOME,** which holds touches of the master pointer for 150 ms to see whether they are its own gesture (mutter 46.2,
   `meta-gesture-tracker.c`, read). It does not hold TouchBegin for the touchscreen's device. So a long press timed from XI2 needs 600 ms, not 755.
3. **Xorg, three fingers: AWT can get nothing while XI2 gets everything.** Seen in one attempt with XI2 (3 fingers, no PRESSED at all); in the baseline three taps gave no PRESSED either. Probably GNOME kept
   those touches. So a real press or release may never come, and 5c needs a time limit when it waits for one. It may also act on a gesture that GNOME acts on too.
4. **N2, Xorg:** a second finger does not stop a drag that has begun, and two fingers put down together (0 to 1 ms) still start one 200 ms later. So a two-finger pan that begins on a piece
   **would also drag that piece**. The second finger is known before the drag is recognised if both land together, so the seam can refuse the drag in that case; whether a drag that
   has begun can be cancelled from code was not tested. Refusing it is not enough: `PieceMover`'s legacy path moves the piece at the release (MM/PieceMover.java:1367-1371).
5. **XWayland, piece drag:** PRESSED and the drag start normally. 1 to 2 ms after `startDrag` XI2 reports TouchEnd for every finger, and `dragDropEnd` reports failure, though the fingers
   are still down. Touch is then stuck until a mouse click. So XI2 does not see through that state, and cannot end it. What can help is not to start the drag at all: the drag seam.
6. **Drag seam:** both preconditions of "Drag seam" hold with XI2: the finger is known in time, and a mouse press never looks like one. **Tier 1 cannot do it with its XWayland signature**
   (a MOVED to the same point just before PRESSED): it also fits 2 of 40 mouse presses. Checked that no finger was used by mistake: both follow a glide of the pointer in steps of 1 px, where a finger
   jumps to its point, and the one in the run with XI2 has no touch event within a second. Asking for a jump might separate them, but that was not tested, and with XI2 the seam does not need it.
   That settles N3 and "Tier 1 on hardware", 3.
7. **Native rules** (§5.5), run without a finger in both sessions: a second client is refused and sees that by reading back; so does a selection on a window that is gone. With `XSetIOErrorExitHandler` set
   for the source's own connection, the JVM and AWT survive its loss; without it the JVM ends. `XCloseDisplay` on the dead connection returns. AWT's handlers stay in place.

**Preconditions:**
- exactly one direct touch device; found by its touch class, because its id differs (9 and 10 here);
- nobody else selects touch for that device on that window. Only one client can; the read-back shows a refusal;
- the order XI2 before AWT was measured with an idle event thread, between two threads. Nothing guarantees it, so 5c must not depend on it for correctness;
- `XSetIOErrorExitHandler` exists (libX11 1.7 or later). Without it a lost connection ends the JVM, so 5c must say what `probe()` does then;
- the source causes no X errors in normal use. Without a handler of its own they reach AWT's handler, which ignores them, unless AWT is checking for an error of its own at that moment (read, not seen);
- a popup that is an X window of its own is not selected: a finger there gave no XI2 event (0 of 5 presses) and worked as a mouse.

**Gaps in the runs:** the Xorg baseline has no presses on the button and the scroll bar (the human tapped the menus during the button step, and the scroll step was skipped). With the selection both
react, so the exit condition does not depend on it. In XWayland's stuck state the log cannot show that the human really tapped.
**Still unknown:** a second finger during a band-select; cancelling a started drag; whether the seam also prevents the stuck touch on XWayland; suspend and resume or a touchscreen that is plugged in again;
screens with different scales; other desktops than GNOME and other touchscreens.
**Consequence:** prompt 5c is updated. Three points need the human with the 5c plan: how long to wait for a real press and release; the seam on XWayland; and two fingers on a piece (4).
