# Phase 5: Linux touch sources (four main-session prompts; Windows waits for its spike)

Phase 5 runs in **four sessions**, in this order:

| Prompt | What | Output | Needs hardware |
|---|---|---|---|
| 5a-0 | The api change from the security review: one sink per window, a failure signal, fallback | code, merged | no |
| 5a | Tier 1, `LinuxEmulatedPointerSource` (pure AWT, one finger) | code, merged | at the end: checklist |
| 5b | XI2 probe: answers U1, N2 and the event order for Tier 2 | a DECISIONS.md entry, no VASSAL code | yes, it is the point |
| 5c | Tier 2, `LinuxXi2Source` (XI2 through JNA: pan and pinch) | code, merged | at the end: checklist |

5b is done (2027-01-02): Tier 2 works in mode A. 5c was updated from its DECISIONS.md entry, "XI2 beside AWT".
**Windows is not in this file.** DESIGN.md §5.3 needs a hardware spike first (a Windows 11 touch machine, stock JDK 21, 100% and 150%).
After the spike, the Windows design is a DESIGN.md amendment you approve, and only then does it get a prompt. 5a and 5c do not wait for it.

**Notes for the Windows spike** (from DECISIONS.md, "Build or reuse"). FastTouch hooks a `JFrame` for `WM_POINTER`, so read it before writing the JNA probe of
DESIGN.md §5.3 item 3: `https://github.com/andrestubbe/FastTouch/blob/f97f6883ce1b2554ddbd22a02de58997e9d55411/native/FastTouch.cpp`
(`TouchWndProc`, `initNative`). It is reference only: it has no licence file, so copy nothing. What to take from it, all **UNVERIFIED** on hardware:
- It replaces the window procedure with `SetWindowLongPtr(GWLP_WNDPROC)` and returns 0 for every `WM_POINTER` down, update and up, so AWT never sees them. That may stop
  the emulated mouse events. Run the probe both ways, swallowing the messages and passing them on, and log the AWT mouse events each time: this decides mode A or B.
- It does not check the pointer type, so a pen or any other pointer is swallowed too. The probe must log the type. Passing on everything but touch is
  no safe answer: Microsoft documents that as undefined ("selectively consumes some pointer input", `WM_POINTERUPDATE`), so the spike has to test a pen or mouse
  beside a finger (SECURITY_FINDINGS.md, SEC-5). Never call `EnableMouseInPointer`: it works once per process and cannot be undone.
- It converts physical pixels with `ScreenToClient` and does no scaling. Compare with `xOnScreen` at 150% (§5.3 item 2).
- Do not copy its design: one window in global variables, found by its title, and polled every 8 ms, so short touches can be missed. VASSAL has several windows.

Run each prompt in a fresh session started in `~/git/vassal` (`/clear` first), so that CLAUDE.md is loaded. Use the main session, not a
subagent. Start in plan mode (`/plan`) and review the class and test list before any code is written. After you approve the plan,
accept-edits mode (Shift+Tab) cuts down permission prompts. Use `/effort high` for 5a, 5b and 5c (state, threads, native code).

**Preconditions for all:** DESIGN.md says approved; Phase 4b is merged into `touch-support` (done, `f8655114d`).
**Java gate for all:** the plan says whether it needs anything above JDK 17 (CLAUDE.md, "Phases"; results in DESIGN.md §10). If it does, ask the human
before any code is written: what needs it, which version, why, and the alternative on 17. 5b, 5c and Windows also check the JNA version they pick.
**Extra for 5a-0:** the design changes of the security review are accepted (done, 2027-01-01).
**Extra for 5a:** 5a-0 is merged.
**Extra for 5c:** 5a and `touch-phase5b` are merged, and the human has accepted the DESIGN.md amendments of 5b (done, 2027-01-02).

**Turning touch on for a hardware run** (there is no preference UI before Phase 6): close VASSAL, add the line `touchEnabled=true` to
`~/.VASSAL/prefs/V_Global`, start VASSAL. The log `~/.VASSAL/errorLog-<version>` then says `Touch input uses <source id>` once the first map
loads, or why no source is used. Remove the line afterwards.

---

## Prompt 5a-0: one sink per window, and a failure signal

Change `TouchSource` and its use in `TouchSupport` in VASSAL (repository `/home/hardwarebob/git/vassal`), as DESIGN.md §3, §5.1 and §6 ("Which map a touch belongs to")
specify. No touch source exists in `src/main` yet, so this is the cheapest moment.

**Read first, and treat as established:**
1. `CLAUDE.md`: Architecture hard rules, Conventions, Build and test, Workflow.
2. `docs/touch/DESIGN.md` §3, §5.1, §5.5, §6 "Which map a touch belongs to". Check that the Status block says the changes after the security review are accepted. If it does not, stop and tell me.
3. `docs/touch/DECISIONS.md`: "A touch belongs to a window, and a source can report failure"; "Bridge rules that DESIGN.md §6 leaves open"; "A source that stops later".
4. `docs/touch/SECURITY_FINDINGS.md`: SEC-2 and SEC-3.
5. `touch/api/TouchSource.java`, `touch/integration/TouchSupport.java` and `TouchGestureBridge.postRelease`; in the tests, `FakeTouchSource`, `IntegrationHarness.Source` and `TouchSupportTest`.

**Work in a new git worktree** at `~/git/vassal-touch-phase5a0` on a branch `touch-phase5a0`, created from `touch-support`. Say the path at the start and in the report.

**Scope (exactly this):**
- `TouchSource`: `start(Consumer<Availability> onFailure)` and `attach(Object awtWindow, Consumer<TouchEvent> sink)`, with Javadoc for every row of §3 that changed. `TouchEvent`: Javadoc only.
- `TouchSupport`: the window comes from the sink. Remove the guess by latest press if nothing else needs it. Keep touch ids of different windows apart: a source may use the same id in two windows.
- Failure: `onFailure`, or an exception from `start` or `attach`, leads to the next lower available source, attached to the windows that show maps at that moment. Gestures in
  progress are cancelled. Events that the failed source posted earlier, or still sends, are ignored. Only its first failure counts. The plan says what happens if the next source fails while it is
  being attached.
- The three checks of §6, at DOWN and again when a synthetic event is due. "Menu open" and "blocked by a dialog" go into `Environment`, so that tests need no display.
- With touch off, still nothing: no listener, no service loaded.

**Order (roles):** the plan fixes the signatures; I approve it. Commit stubs with the two fakes moved to the new signatures, then `test-writer`, then the implementation, then `reviewer`.

**Tests** (test-writer, headless), at least:
- two windows that overlap, same screen point, same touch id: each gesture goes to the map of the window whose sink got it;
- a component above the map in the root pane, a menu open, a modal dialog: a finger is ignored until it lifts; a dialog that opens before a synthetic release is due drops it;
- failure by `onFailure`, by `start` and by `attach`: the next source runs, is attached to every current window, and receives no window twice; with none left, the mouse still works;
- late events and a second failure report from the failed source change nothing; a CANCEL alone is no failure;
- `startThrowingFallsBackWithoutTryingALowerSource` now expects the lower source. Cite the DECISIONS.md entry in the commit.
All other 4a, 4b and recognizer tests pass with no change but the new signatures.

**Do not:** change `touch/gesture`, `Map` or any other VASSAL file; write a real source; add a dependency. Conventions, Build and test, and the review loop are those of prompt 5a.

**Definition of done:** tests pass; `TouchArchitectureTest` unchanged; show that the tests can fail by removing the menu check, and separately the fallback (do not commit); SEC-2 marked fixed with
its commit in SECURITY_FINDINGS.md, and the failure half noted in SEC-3; `reviewer` run on `touch-support..touch-phase5a0`. Merge only when I say so.

**Finish with** (10 lines or fewer): worktree path, files changed, test counts, the command for the full suite, open questions for 5a.

---

## Prompt 5a: LinuxEmulatedPointerSource (Tier 1)

Implement the Linux Tier 1 touch source in VASSAL (repository `/home/hardwarebob/git/vassal`), as specified in
`docs/touch/DESIGN.md` §5.1, §5.2 (Tier 1) and §10 (Phase 5 row).

**Read first, and treat as established (do not re-explore):**
1. `CLAUDE.md`: Architecture hard rules, Conventions, Build and test, Workflow (the self-check list and the review loop).
2. `docs/touch/DESIGN.md` §2 (rules 3 to 8), §3 (`TouchSource`, the threading, time and lifecycle rows), §5.1, §5.2 Tier 1, §5.4, §7 (the
   Tier 1 mouse bullet), §9 rows U2, U4, N3, N4, §10 Phase 5 row. Check that its Status line says approved. If it does not, stop and tell me.
3. `docs/touch/DECISIONS.md`: "Linux touch input" (Phase 1) §1, §3 and §4; "Touch coordinates, time and the pointerEmulated flag";
   "Linux Tier 1 first"; "Threat model for the layer rules" item 4 (rules 5 and 7: this phase reviews them); "N1 result"; "Drag seam";
   "Bridge rules that DESIGN.md §6 leaves open" (rules 2, 3, 8, 16 rely on how Tier 1 behaves; 6, 7 and 15 were replaced);
   "A touch source sees only VASSAL's windows"; "A touch belongs to a window". In DESIGN.md also §5.5.
4. `docs/touch/FOLLOWUPS.md`: "Phase 4b", the list "For Phase 5", and the 4b review list.
Read the `touch.api` signatures and Javadoc. In `touch.integration`, read only `TouchSupport.route`, `enter`, `leave` and `loadSources`: they
are the caller of this source. Do not change them. Do not explore the map, drag or zoom code.

**Facts already checked (JDK 21.0.2 source; the plan may build on them, and must say where it does):**
- §5.2 says that the source adds a `MouseListener` "to each attached window's map views". It cannot: `attach` gives it only a window, and rule 3
  stops it from knowing which component is a map view. Adding a mouse listener to every component is no way out: a component without one
  lets its parent get the event, so that would change mouse behaviour. The likely answer is one `AWTEventListener`
  (`Toolkit.addAWTEventListener`, mouse and mouse-motion masks) that keeps only events whose component is inside an attached window.
  `Component.dispatchEventImpl` calls these listeners *before* the component's own (Component.java:4902).
  "Bridge rules" 2 and 7 say that the source hears a release as a listener on the view, after the real one is handled. With an
  `AWTEventListener` the order still holds, but for another reason: integration re-posts with `invokeLater`, so the gesture runs after the whole AWT
  event. Integration ignores a finger that lands on no map view (DESIGN.md §6), so events from toolbars do no harm.
- Swing drag-and-drop has no "drag started" notification for a `DragSource`: there are only `DragSourceListener` (`dragEnter` to
  `dragDropEnd`) and `DragSourceMotionListener`. During a drag the X11 drag loop takes the motion and the release (`XDragSourceContextPeer.doProcessEvent`).
  VASSAL uses `DragSource.getDefaultDragSource()` (Map.java:980). `dragDropEnd` also comes for a finger on XWayland (`success=false`,
  "N1 result"); a drag motion event probably does not.
- `MouseEvent` has a private `causedByTouchEvent` flag, but no class in `sun.awt.X11` sets it. So N3 most likely ends in "no field differs".

**Work in a new git worktree** at `~/git/vassal-touch-phase5a` on a branch `touch-phase5a`, created from `touch-support`.
Say the worktree path at the start and in the final report.

**Scope (exactly this):**
- `vassal-app/src/main/java/VASSAL/touch/platform/linux/LinuxEmulatedPointerSource.java`: id `linux-emulated`, priority 100.
  - `probe()`: available only if the toolkit class is `sun.awt.X11.XToolkit`. Otherwise `UNSUPPORTED_TOOLKIT`, with the class name in the detail;
    for `sun.awt.wl.WLToolkit` the detail of §5.4. No side effects, never throws, also headless (CI) and on Windows or macOS.
  - Button-1 PRESSED, DRAGGED and RELEASED become DOWN, MOVE and UP for touch id 0, `pointerEmulated = true`, position from `getXOnScreen/getYOnScreen`.
    Everything else (other buttons, MOVED, WHEEL, CLICKED, events in windows that are not attached) gives no event.
  - It never consumes or changes a mouse event, and never posts one.
  - Each event goes to the sink of the attached window that its component is in. It listens for mouse and mouse-motion events only, never key events (§5.5; SEC-8).
  - `start`, `attach`, `detach`, `stop` as in the `TouchSource` Javadoc: listeners exist only between `start` and `stop`; `stop` is idempotent
    and sends CANCEL if the finger is down. `detach` of the window the finger is in must also not leave a finger down.
- `platform/awt/`: only if a helper is really shared (for example the toolkit check, which 5c needs too). No empty package, and no class
  directly in `VASSAL.touch.platform` (accepted residual of rules 5 and 7).
- `vassal-app/src/main/resources/META-INF/services/VASSAL.touch.api.TouchSource`: one line. No licence header is needed; follow the other resources.
- **Finger state (the plan must cover each case and say which event the source sends):**
  - a drag-and-drop starts: AWT sends no RELEASED afterwards, so the finger would stay down, and a later tap near that spot could end as a long
    press and open a menu (FOLLOWUPS). Send CANCEL. Say which notification you use, and why the time between the start of the drag and
    that notification is harmless (the recognizer's long press acts only on END; "Bridge rules" 3);
  - PRESSED while the finger is already down (a release was lost): CANCEL, then DOWN;
  - RELEASED or DRAGGED with no finger down (for example after a CANCEL): no event;
  - button 3 pressed or released while button 1 is down; RELEASED outside the window; the window closes with the finger down.
- **Time:** `timeNanos` is on the `System.nanoTime()` base. Stamping on receipt is allowed (§3). The plan says what happens when the event
  thread was busy between press and release (can a tap turn into a long press?), and whether mapping `MouseEvent.getWhen()` is worth it.
- **Test seam**, so tests need no display, toolkit or window. `Toolkit`, `DragSource.getDefaultDragSource()` and `JFrame` are not usable headless,
  and `ServiceLoader` needs a public no-argument constructor that does no work. A package-private constructor takes the rest (for
  example the toolkit class name, how listeners are added and removed, component to window, the clock).
- `docs/touch/DESIGN.md` §5.2: amend the "adds a MouseListener" sentence through a DECISIONS.md entry, which I approve with the plan.
  Update the first sentence of "Bridge rules" 2 if its reason changes.
- `docs/touch/FOLLOWUPS.md`: delete the items this phase does; tick "Tier 1 must send CANCEL" only after the hardware check.

**Order (roles):** the plan fixes the signatures and the seam, and I approve it. Commit stubs (bodies throw `UnsupportedOperationException`).
Then run the `test-writer` subagent with: the worktree path, the spec (DESIGN.md §3 `TouchSource` and the lifecycle, time and threading
rows, §5.1, §5.2 Tier 1 as amended, §5.4, and the new DECISIONS entry), the stub files, the test class names, and the harness files
`T/touch/api/FakeTouchSource.java` and `T/touch/integration/IntegrationHarness.java`. Check its tests against the spec, not
against your plan, and commit them on their own. Then implement until they pass. Change one of its tests only with a spec reason in the
commit message. Report its spec gaps to me before you implement around them.

**Tests** under `vassal-app/src/test/java/VASSAL/touch/platform/linux/` (test-writer), headless:
- one test per line of the scope and per finger-state case above, with real `MouseEvent`s on a `JPanel`, or mocks where the screen position is needed;
- `probe()` for XToolkit, WLToolkit, the headless toolkit and WToolkit;
- nothing is registered before `start` or after `stop`; `stop` twice sends one CANCEL at most; no mouse event is ever consumed;
- property check: for any sequence of mouse events, the emitted `TouchEvent`s are valid (never two DOWNs without an UP or CANCEL between them, no MOVE or UP
  without a finger down);
- `ServiceLoader.load(TouchSource.class)` finds `linux-emulated` exactly once, and its `probe()` does not throw headless.
Then one integration test that you write, in `VASSAL/touch/integration/`: source events in the order PRESSED, DRAGGED, CANCEL (as in a piece drag) followed by a
tap at the same place must open no menu. Integration tests may not import `platform`, so use the harness `Source`.

**Do not:** edit anything in `touch/api`, `touch/gesture` or `touch/integration` under `src/main`, or any other existing VASSAL file; add JNA or any dependency;
write XI2 code; build mode B or the drag seam; add preference UI, labels or messages (Phase 6); register a Windows source.
Do not use `sun.*` classes, `--add-exports` or reflection to read private fields. The toolkit class name is enough.
If DESIGN.md is wrong, ambiguous or incomplete, stop on that point, write a DECISIONS.md entry headed `## <date>: <title> (Phase 5)` with
`**Phase:** 5` and `**Depends on:**`, and tell me before you go on.

**Conventions:** Java 17; LGPL header copied from `vassal-app/src/main/java/VASSAL/build/module/map/Zoomer.java:1-12`; tabs are a Checkstyle
error; Javadoc on every public type and method. Log text has no contractions. Every guarantee you write states its preconditions.

**Build and test (narrowest first, output to a scratch file, grep for `FAIL|ERROR|BUILD|Exception in thread`):**
1. `./mvnw test -pl vassal-app -am -q -Dsurefire.failIfNoSpecifiedTests=false -Dcheckstyle.skip=true -Dspotbugs.skip=true -Dclirr.skip=true -Dtest='VASSAL.touch.**.*Test'`
   (`-am` because this is a new worktree; CLAUDE.md, Build and test).
2. `./mvnw -q -pl vassal-app -am compile` with Checkstyle and PMD on. Maven Checkstyle does not check test sources: run it directly on the new
   test files with the command in TEST_BASELINE "Findings about the test set-up".
3. The services file is in the jar: build with the fast command in CLAUDE.md, then `unzip -l` the vassal-app jar and grep for `TouchSource`.
4. Do not run the full suite yourself. After the last commit, ask me to run `./mvnw test` and paste only the failures. Say how many tests you expect.

**Definition of done:**
- Every new test passes headless; `TouchArchitectureTest`, `TouchArchitectureRulesCanFailTest` and the 4a and 4b tests pass unchanged.
- The tests can fail: remove the CANCEL on drag, and separately the window filter; show each failing test name, then revert (do not commit).
- Small commits: stubs, tests (test-writer), source and services file, integration test, docs. End every commit message with the attribution line
  from the system reminder.
- Run the `reviewer` subagent on `touch-support..touch-phase5a`. Fix blockers and should-fixes; nits go to `docs/touch/FOLLOWUPS.md`.
  If fixing a should-fix changes the state handling, run the reviewer once more on those commits.
- **Then stop for hardware.** Give me the checklist below as steps I can follow. Merge into `touch-support` only when I say so.

**Hardware checklist (I run it on the touch laptop, Xorg and XWayland, with touch on; you write the exact steps and what to paste back):**

| # | Check | Expected |
|---|---|---|
| 1 | Start the Player with a map; read the log | `Touch input uses linux-emulated`. This also proves the `Map.addTo` hook (FOLLOWUPS, 4b review) |
| 2 | Tap, double-tap a stack, long-press a piece, long-press empty space | select; expand; menu on lift, once; map centres if it has a `MapCenterer` (N4) |
| 3 | Long press three times with a relaxed finger, on several pieces | how often finger jitter (up to 16 px in Phase 1, VASSAL's threshold is 10) makes it a drag instead (N4) |
| 4 | Drag a piece with a finger, then tap where the finger started, and hold there | no stray menu. Xorg: the piece moves. XWayland: it does not (known, "Drag seam") |
| 5 | Double-tap a piece whose Action Button opens a menu | whether the menu shows twice (FOLLOWUPS) |
| 6 | The same steps with the mouse | as with touch off, except the two additions in DESIGN.md §7 |
| 7 | Step 2 with touch off | today's behaviour, and no touch line in the log |
| 8 | N3: `TouchSpike` log of one press, drag and release with the mouse, then with a finger | any field that differs, apart from position and time |
| 9 | U2: Xorg, spike steps 1 and 3 without `capture-x11.sh` (start `TouchSpike` directly) | the delay from libinput `TOUCH_DOWN` to AWT PRESSED, against the 150 ms of Phase 1 |
| 10 | Menu open: long-press a piece so that its menu opens over the map. Press a menu item, hold for a second, lift. Open the menu again and tap the map beside it. Then long-press a piece | the item acts once and no second menu opens; the tap closes the menu, as a click does; the last long press opens a menu, so touch is not stuck |
| 11 | Modal dialog open, with part of the map still visible: tap, double-tap and long-press that part. Close the dialog, then long-press a piece | nothing happens on the map, also not after the dialog closes; the last long press opens a menu, so touch is not stuck |

Steps 10 and 11 check what 5a-0 could not test without a display: how `TouchSupport` reads "a menu is open" and "a modal dialog blocks the window"
(DESIGN.md §6, "Which map a touch belongs to"; DECISIONS "Fallback and hit-test details"). Name a dialog that is modal in the steps you give me.

When I paste the results, record them in DECISIONS.md (one entry, "Tier 1 on hardware"), update DESIGN.md §9 rows U2, N3 and N4, and
fix what is broken before the merge. A result that asks for a design change goes to me first.

**Finish with** (15 lines or fewer): worktree path, files changed, test counts, mutation results, new DECISIONS entries, the checklist,
the command I should run for the full suite, and open questions for 5b.

---

## Prompt 5b: XI2 probe on hardware (U1, N2, event order)

(Updated 2027-01-02 with the 5a hardware results and a second look at the Phase 1 logs.)

Write a small JNA probe that shows whether, and how, Java can receive XI2 touch events beside AWT, hand it to me to run, and turn my logs into a
decision. This is a spike: no VASSAL code, no change under `vassal-app/`.

**Read first, and treat as established:**
1. `docs/touch/DESIGN.md` §5.2 (Tier 2), §5.5, §6 (the two modes, the drag-and-drop risk with N2), §9 rows U1, U4, N2, N10.
2. `docs/touch/DECISIONS.md`: "Linux touch input" (Phase 1) §2, §3 and "Still unknown"; "N1 result"; "Drag seam"; "Bridge rules" 2; "A touch source sees only VASSAL's
   windows"; "Tier 2 ships only if fingers keep working outside the map"; "Tier 1 on hardware" (the delay, the stuck touch, the lost release, the finger signature).
3. `~/IdeaProjects/touch-spike/`: `PROTOCOL.md`, `TouchSpike.java`, `MenuSpike.java` (the lost release, for Q10), `run-step.sh`, `capture-x11.sh`. Extend these; do not start again. Do not read the raw logs whole.
4. JogAmp NEWT, a working XI2 touch client for Java (C, mostly BSD 2-clause; DECISIONS.md, "Build or reuse"). Read only these two parts, under
   `https://github.com/sgothel/jogl/blob/81433daefcba76fe56d19fa008c675e9d2cc44b4/src/newt/native/`:
   `X11Window.c:1016-1062` (finds the touch device, builds the mask, calls `XISelectEvents`) and `X11Display.c:560-636` (decodes begin, update and end).
   Use it to check the JNA structs and the call order, and copy no code. It proves less than it seems to:
   - it selects on a window that NEWT created, so it says nothing about a window that AWT owns. U1 stays open;
   - it takes the first device with a touch class, which can be a touchpad. The probe must check for a direct touch device;
   - it never looks at the `emulating` flag, which Q2 and Q5 need.
Read the XI2 protocol text on touch (delivery, ownership, pointer emulation, who may select `TouchBegin` on a window) and the JNA documentation
for `Native.getWindowID` before you design the probe. Cite what you rely on. Put no names, paths or other project details into searches.

**Evidence that already narrows this:** the Phase 1 captures came from `xinput test-xi2 --root`. That client selected `TouchBegin/Update/End` and
`RawTouch*` on the **root** window, and Java still got the emulated pointer stream in the same takes, on Xorg and on XWayland. So selecting on
the root can coexist with emulation (mode A). Whether selecting on the *Java window* does is U1, open. Two more facts from those logs (read again 2027-01-02):
- **Every touch event came from the touchscreen itself** (the slave device), none from the master pointer: 8166 of 8166 `TouchBegin/Update/End`. The emulated motion events
  carry the master, id 2. This may be why both streams arrived: the server may choose the receiver for each device separately, and AWT listens to the master.
  That reason is a guess, **UNVERIFIED**. So the device of the selection may decide between mode A and mode B, and W is tested both ways (below).
- **XI2 comes first.** `TouchBegin` came before PRESSED and `TouchEnd` before RELEASED in all 24 single-finger touches of steps 1 to 3. On Xorg, 9 of 10 taps were over (`TouchEnd`) 2 to 4 ms
  **before** AWT's PRESSED; the tenth lasted 156 ms. On XWayland `TouchBegin` leads PRESSED by about 1 to 2 ms. The times come from two processes, so they are approximate.
The Xorg delay of about 155 ms is real and not caused by the capture (U2, answered in 5a).
**Only W can ship** (DESIGN.md §5.5, SEC-1): a source may see nothing but VASSAL's own windows. **R** and **RAW** are in the probe for measuring only, to explain what W does.
Do not propose them as the variant for 5c. If W does not work, or only without emulation, stop and give me the three choices of the DECISIONS.md entry "A touch source sees only VASSAL's windows".

**Probe** (in `~/IdeaProjects/touch-spike/`, its own `XiProbe.java`; JNA jar by version, not copied into the VASSAL repository):
- It opens its **own** X display connection on its own thread. It never touches AWT's connection. An X error handler logs `BadAccess` and the like and never exits.
  Note that `XSetErrorHandler` is global to the process and AWT installs its own: say how the probe avoids breaking it, because Tier 2 will need the same answer.
  Tier 2 may not replace the handler at all (§5.5), so also test the way without one: `XISelectEvents`, `XSync`, then `XIGetSelectedEvents` shows whether the selection was granted.
  Find out too how the process survives a lost connection, because Xlib ends the process by default.
- Variants, chosen by argument: **W-touchscreen** and **W-master**, `XI_Touch*` on the Java window, selected for the touchscreen's own device or for the master pointer (log the
  window id from `Native.getWindowID`, its child windows, and on which of them events arrive); **R** `XI_Touch*` on the root; **RAW** `XI_RawTouch*` on the root (note
  which coordinates it carries); **none** as the baseline. Below, **W** means both W variants.
- It finds the touchscreen by its touch class with mode direct, never by a fixed id or name: the id was 10 in Phase 1 and 9 on 2027-01-02. It logs the device and source id of every event.
- One log with one clock: every XI2 touch event (id, root x and y, `emulating` flag, server time, `nanoTime` on receipt) and every AWT mouse event.
- N2 mode: the panel also starts a real Swing drag (as `Map` does, with the default `DragSource`) and logs when the drag is recognised and `dragDropEnd`.
- Menu mode: a menu opens by itself, as in `MenuSpike`, and the log also has the XI2 events.
- The window shows the current step and how often to do it (for example "hold for a second, 3 times") and writes a step marker to the log, so that no result depends on
  my notes. In 5a some answers were ambiguous, and one comparison rested on a single mouse press.
- Clean stop: closing the window ends the thread and the connection.

**Questions, each answered per variant on Xorg and XWayland at 100%:**

| # | Question | Decides |
|---|---|---|
| Q1 | Does the selection succeed? Do all fingers arrive? | whether Tier 2 is possible |
| Q2 | Do AWT PRESSED, DRAGGED and RELEASED still come, once each? | mode A or mode B (U1) |
| Q3 | With W, is the order the same as in the Phase 1 logs (XI2 first), and by how much? Taps under and over 150 ms. How long before the drag is recognised is the finger known? | "Bridge rules" 2 (SEC-7): how 5c waits for the real release; whether the drag seam can know the finger in time |
| Q4 | Second finger at about 0, 100 and 300 ms, during a DnD: does the drag go on, end or hang? | N2 |
| Q5 | Is a mouse press told apart (no XI2 touch event before it)? About 20 mouse presses on XWayland, some while the mouse moves. The same log checks the finger signature of Tier 1 ("Tier 1 on hardware", 3) | the XWayland drag seam, in Tier 2 or already in Tier 1 |
| Q6 | At 150%, and once with `-Dsun.java2d.uiScale=2`: XI2 root against `getXOnScreen` | the coordinate conversion (U4) |
| Q7 | Does the variant add delay to PRESSED on Xorg against **none** (about 155 ms)? Does `TouchBegin` itself come without that delay? | which variant is usable |
| Q8 | With **W**, do a button, a menu item, a text field and a scroll bar beside the map still react to a finger? | the exit condition for Tier 2 (N10, SEC-3) |
| Q9 | Does `XIGetSelectedEvents` show a refused selection without an error handler? | the native-code rules (§5.5, SEC-4) |
| Q10 | A finger press beside an open menu closes it, and AWT loses the RELEASED. Does `TouchEnd` still arrive? | whether Tier 2 can open the next menu (FOLLOWUPS); what 5c does if the real release never comes |
| Q11 | On XWayland a finger drag of a piece leaves touch stuck in AWT. Do XI2 events still arrive then? | whether Tier 2 or the drag seam can end that state |

**Steps:** plan first (the probe design and the run list); I approve. Write the probe and a run script like `run-step.sh`. Check yourself only that it compiles, starts,
selects and stops without an X error; there is no finger in this session. `Robot` and Xephyr are no evidence for a finger: in 5a they did not show the lost release.
Then **stop and hand me a numbered run list** with the exact commands. I run it and tell you when the logs are there. Read them with a script that prints one
summary line per run, not by hand. The list has two parts:
1. **Gate, about 5 minutes, in the session I am in:** none, W-touchscreen and W-master, each with three taps, three holds of a second and one drag. Read these logs first. If no W variant gives
   touch events together with emulated mouse events, stop here and give me the three choices above.
2. **The rest, under 30 minutes, grouped by session so that I log out once.** Only the W variant that won, against none, gets every question. R and RAW get tap and hold only, and are left
   out if W needs no explaining. The other session starts with the gate runs again. 150% and uiScale are for Q6 only.
After every finger drag on XWayland the list says "click once with the mouse", because touch stays stuck until then and would spoil the next run. Q11 is
checked before that click.

**Output:**
- A DECISIONS.md entry `## <date>: XI2 beside AWT: which selection, which mode (Phase 5)` with the evidence table, whether W works, mode A or B, the event order, the
  N2 result, the device to select on, the preconditions, and what stays unknown. If no variant works, it says that Tier 2 is dropped and why.
- DESIGN.md §9 rows U1, U4, N2, N10 and §5.2 Tier 2, §5.5, amended where the evidence says so (I approve). TouchSpike logs stay outside the repository.
- This file: update prompt 5c to match, above all the lines marked **[5b]**. Commit the docs on a branch `touch-phase5b` in a worktree `~/git/vassal-touch-phase5b`.

**Do not:** add JNA to VASSAL's poms; guess hardware behaviour; pick mode B as "probably fine" (it means building synthetic tap and drag in integration, a
phase step of its own that I decide on).

**Finish with** (20 lines or fewer): answers to Q1 to Q11 in one line each, the decision, what changed in 5c, and open questions.

---

## Prompt 5c: LinuxXi2Source (Tier 2)

Implement the Linux Tier 2 touch source in VASSAL (repository `/home/hardwarebob/git/vassal`): XI2.2 touch events through JNA, for two-finger pan and pinch, as
specified in `docs/touch/DESIGN.md` §5.1 and §5.2 (Tier 2) and in the 5b DECISIONS.md entry, "XI2 beside AWT: which selection, which mode" (called "the 5b entry" below). If it is missing, stop and tell me.

**Read first, and treat as established:** the reading list of prompt 5a (points 1 to 4), plus the `(Phase 5)` entries in DECISIONS.md, "JNA deferred to Linux Tier 2
and Windows", "Replay test of the Phase 1 captures", DESIGN.md §8 and §9 rows U4, N2, N8, and `LinuxEmulatedPointerSource` with its tests. The probe
`~/IdeaProjects/touch-spike/XiProbe.java` is evidence, not code to copy.

**Work in a new git worktree** at `~/git/vassal-touch-phase5c` on a branch `touch-phase5c`, created from `touch-support`.

**Scope:**
- `VASSAL.touch.platform.linux.LinuxXi2Source`: id `linux-xi2`, priority 200, one more line in the services file. Split it so that nearly everything is testable without X:
  a thin JNA binding (package-private interface, one native implementation) and a pure translator from XI2 events to `TouchEvent`.
  - `probe()`: XToolkit, JNA loads, XI 2.2 or later, a direct touch device exists. A missing library is `NATIVE_LIBRARY_MISSING`, no device is `NO_TOUCH_DEVICE`. It leaves
    no connection, thread or selection behind, and catches `LinkageError` itself.
  - A touch selection on the attached windows only (the window of `Native.getWindowID`), for the **touchscreen's own slave device**, never the master pointer, the root window or raw
    events (5b entry; §5.5), on its own display connection and one daemon thread. The thread ends on `stop`, also while it waits for an event: wait with `poll` and a time limit, and call `XNextEvent` only when
    `XPending` says so. Read the selection back; if it is refused, the source fails.
  - Each `TouchEvent` carries every finger that is down; the `emulating` touch has `pointerEmulated = true` (mode A, confirmed in 5b; mode B is not in this prompt).
    The position is the XI2 root coordinate divided by the scale of the screen's `defaultTransform`; say what happens with screens of different scales. Touches outside the
    attached windows give no event. Server time is mapped onto the `nanoTime` base; say how, and what happens when the 32-bit server time wraps.
  - An X error, a lost connection or a lost window ends in CANCEL and a clean stop. It never ends the JVM, and never replaces AWT's X error handler (§5.5).
    `XSetIOErrorExitHandler` on the own connection does this. Look it up at run time: it needs libX11 1.7, and the plan says what `probe()` answers without it (recommended: not available).
  - On XWayland, XI2 ends every touch when a Swing drag starts, though the fingers are still down, and sends nothing until a mouse click (5b entry, 5). The source reports what XI2 says; a test covers it.
  - Every callback given to JNA is held by a strong reference until it is unhooked, and no exception leaves it.
- **JNA** (`net.java.dev.jna:jna`) in `vassal-app/pom.xml`, runtime scope as DESIGN.md §8 says or compile scope if the code needs it. Look up the current version; do not
  take one from memory (5b ran with 5.19.1, which asks for Java 6). The DECISIONS.md entry records the version, licence, the `libjnidispatch` platforms and the size it adds to the release, that it is loaded only when touch is
  on, what it means for the `jdeps`/`jlink` step (Makefile:123-125), and what newer JDKs do (from JDK 24 on, native access without `--enable-native-access` prints a warning).
- **Integration changes this source needs** (the fallback to Tier 1 and the failure signal are done in 5a-0). Each is a DECISIONS.md entry that I approve with the plan, before any code:
  - order of XI2 events and AWT releases ("Bridge rules" 2; SEC-7). **Wait** for the matching real release, with a time limit. 5b: XI2 came first in 104 of 104 comparisons. On Xorg a tap under 150 ms is over
    before AWT's PRESSED, which follows within 1 ms of TouchEnd; RELEASED follows TouchEnd within about 2 ms in both sessions, on an idle event thread. So "drop while a real button is down" finds no button
    down. Two cases never end by themselves: a press that closed a menu loses its RELEASED (12 of 12), and on Xorg a touch that GNOME keeps (seen with three fingers) gives AWT no PRESSED at all.
    The plan proposes the limit and what happens after it, and I decide. Do not rely on XI2 being first: nothing guarantees it;
  - the open-menu check when the source delivers the DOWN, not when the re-posted event runs (FOLLOWUPS, Phase 5a). TouchBegin is only about 1 ms ahead of the PRESSED
    that closes the menu, so the plan must say how the check gets there in time, or what it does when it is late. TouchEnd does arrive, so a hold beside an open menu could open the next one: propose it or not;
  - the two "Before 5c" items of FOLLOWUPS: a failed `stop()` is logged as a warning, and which `Error`s count as a failure of a source;
  - a second finger during a piece drag or band-select. Keep the §6 rule under N2 (pan and pinch start only if the second finger lands before the first passed the drag threshold). 5b: a drag that
    has begun goes on until the first finger lifts, and a second finger does not stop it;
  - **two fingers on a piece (new from 5b, Xorg):** the emulated mouse still starts a piece drag about 200 ms after both fingers land, so a pan or pinch that begins on a piece would also move it. Refusing the drag
    in the gate of `Map.addTo` is possible in time, but then `PieceMover`'s legacy path moves the piece at the release (MM/PieceMover.java:1367-1371). The plan must solve both halves, or say
    that pan and pinch do not start on a piece. Check the band-select on empty space for the same problem. I decide;
  - the drag seam for XWayland ("Drag seam", Design for later): **in this prompt**, because 5b's Q3 and Q5 allow it: the finger is known 75 ms or more before the drag is recognised, and no mouse press
    looked like a finger. The source's own thread sets the flag. It acts only while Tier 2 is the active source: Tier 1's signature is not reliable. It changes `Map.addTo`, so the 4a
    `PieceMoverMouseTest` must pass unchanged, and mouse drags must behave the same. Whether it also removes the stuck touch is for the checklist.
    These two share one gate, so plan them together.
- **Order (roles)** as in 5a: plan and signatures, stubs, `test-writer`, implementation, `reviewer`.
- **Tests**, headless and without `libX11`:
  - the translator: begin, update and end for 1 to 3 fingers, the `emulating` flag, id reuse, an update for an unknown id, a device change, loss of the window, time wrap,
    all fingers ending at once in the middle of a drag (XWayland);
  - it accepts the Phase 1 replay takes (`vassal-app/src/test/resources/VASSAL/touch/replay/*.csv`) and gives the same `TouchEvent`s as `GestureReplayTest` builds by hand;
  - lifecycle with a fake binding: failure at each native step leaves nothing open; `stop` during a blocked read ends the thread within a time limit;
  - selection: XI2 before Tier 1 when both are available, fallback to Tier 1 when XI2 fails;
  - with touch off, no JNA class is loaded. The services file names the class, so `ServiceLoader` must not run (4b guarantees that), and `probe` of another source must not load JNA.
- `TouchArchitectureTest` must pass unchanged (rule 8: JNA only in `platform`).

**Do not:** build mode B; change recognizer transitions; change a threshold without a DECISIONS.md entry that cites a hardware log; add preference UI (Phase 6); add
`jna-platform` unless the plan shows why `jna` is not enough. Otherwise the "Do not", Conventions, and Build and test sections of prompt 5a apply.

**Definition of done:** as in 5a, plus:
- the `security-reviewer` agent has run on `diff touch-phase5c`, its findings are in SECURITY_FINDINGS.md, and SEC-1, SEC-3, SEC-4 and SEC-6 are fixed or accepted by me;
- on a machine without `libXi` or without a touch device, VASSAL falls back to Tier 1 with one log line and no stack trace on the console (test with a fake binding);
- `make`-style packaging still works: ask me to run the release packaging for Linux once, and say which files to check for JNA.

**Hardware checklist (Xorg and XWayland, then once at 150%):** the 5a checklist again with `Touch input uses linux-xi2` in the log, plus:
- pan and pinch on a large map: the point under the fingers stays, no flicker (N8), also near a map edge and at high zoom;
- a quick two- and three-finger tap must not change the zoom visibly. If it does, decide the pinch threshold (FOLLOWUPS, pinch near scale 1.0; then update
  `GestureReplayTest.step7ThreeFingerTapGivesNoSingleFingerGesture`);
- second finger during a piece drag: no lost or moved piece (N2);
- a tap, double tap and long press act once each, never twice (U1); also very short taps on Xorg;
- two fingers put down on a piece, then pan: the piece stays where it is. The same on empty space: no selection box is left;
- three fingers on Xorg: nothing hangs, and the next tap works;
- a button in a dialog, the toolbar and the chat react to a finger (N10);
- a piece drag with the mouse on XWayland still works, and with a finger too; afterwards the next tap works without a mouse click;
- several map windows, one overlapping another; the PC suspended and resumed; an hour of play without a stuck finger;
- a replay comparison: the seven protocol gestures against the Phase 1 takes (FOLLOWUPS, replay test).

**Finish with** (15 lines or fewer): worktree path, files changed, test counts, new DECISIONS entries, the size JNA adds, the checklist, the command for the full suite, and
open questions for Phase 6.
