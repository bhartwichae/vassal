# Phase 4: VASSAL integration against the fake source (two main-session prompts)

Phase 4 runs in **two sessions** (DECISIONS.md 2026-12-30 "Agent roles became session modes" and "Architect, Implementer
and Test writer from Phase 4"): 4a writes the characterisation tests on unchanged VASSAL code, and 4b writes the integration
code in a separate session. A session that writes code must not also write the tests that are meant to check that code
independently: in 4b the `test-writer` subagent writes the integration tests from the spec and stub signatures.

Run each prompt in a fresh session started in `~/git/vassal` (`/clear` first), so that CLAUDE.md is loaded. Use the main session,
not a subagent: it writes code and runs Maven. Start in plan mode (`/plan`) and review the class and test list before any code is
written. After you approve the plan, accept-edits mode (Shift+Tab) cuts down permission prompts. Use `/effort high` for 4b (state
and threading).

**Preconditions for both:** DESIGN.md says approved; Phase 3 and the replay test are merged into `touch-support`.
**Extra preconditions for 4b:** 4a is merged into `touch-support` (done), and N1 is answered (done 2026-12-30, DECISIONS.md
"N1 result": a finger drag works on Xorg, and on XWayland it starts but never drops).

---

## Prompt 4a: characterisation tests (TEST_BASELINE gaps 1 to 4, plus part of gap 5)

Implement Phase 4 step 1 (4a) of touch support in VASSAL (repository `/home/hardwarebob/git/vassal`), as specified in
`docs/touch/DESIGN.md` §10, "Phase 4, step 1".

**Read first, and treat as established (do not re-explore):**
1. `CLAUDE.md`: Conventions, Build and test, Workflow (the self-check list and the review loop).
2. `docs/touch/DESIGN.md` §6 (which VASSAL behaviour the integration relies on), §9 rows N4, N6, N9, §10 (Phase 4 row and the step 1 table).
   Check that its Status line says approved. If it does not, stop and tell me.
3. `docs/touch/TEST_BASELINE.md`: §0, Part 1.6 (fixtures and static state), Part 2 areas A, C, D, E, F, G (each has a "Testability"
   item that names the seam), §3.2, §3.4 and "Unverified items". They give the line numbers; read VASSAL source only in those ranges.
4. `docs/touch/CODEBASE_MAP.md` §1 to §5.
Copy the harness from `T/build/module/map/StackOffMapStateTest.java:77-114` (`mockStatic(GameModule)`, `mockStatic(GlobalOptions)`,
`TestMap`) and the `MouseEvent` style from `T/counters/FreeRotatorTest.java:225-268`. Do not open `touch/` code: 4a does not use it.

**Work in a new git worktree** at `~/git/vassal-touch-phase4a` on a branch `touch-phase4a`, created from `touch-support`.
Say the worktree path at the start and in the final report.

**Scope (exactly this; tests only, under `vassal-app/src/test/java/VASSAL/`):**
- Gap 1, `build/module/MapMouseDispatchTest`: headless `new Map()` plus a recording listener added with `addLocalMouseListener`.
  Fire `map.mousePressed`, `mouseReleased`, `mouseClicked`. Assert:
  - `translateEvent` copies `clickCount`, `button`, `isPopupTrigger`, `modifiersEx`, and scales the point by `1 / getZoom()`
    (zoom 1.0 without a `Zoomer`, and a zoomed case);
  - a pushed listener gets the event instead of the multicaster; `popMouseListener(l)` pops only when `l` is on top;
  - `addLocalMouseListenerFirst` order against `addLocalMouseListener`;
  - the `mouseReleased` bounds gate (a release outside the view bounds is not forwarded; give the view a size first);
  - `mouseMoved` and `mouseDragged` are not forwarded (they need `getDebugControls()` on the `GameModule` mock);
  - `mousePressed` removes the previous active map's pieces from `KeyBuffer` and sets `Map.activeMap`.
  Do not assume a listener order for a loaded module (TB "Unverified items", module build order).
- Gap 2, `build/module/map/KeyBuffererTest`: mocked `Map` whose `findPiece` returns a stub piece; real `MouseEvent`s into
  `mousePressed`/`mouseReleased`. Cover click-select, shift-add, ctrl-toggle, toggle-off of a selected piece, empty-space click clears,
  band-select over the drag threshold, and **a button-3 release and a `clickCount=2` button-1 release** (what they do to the
  selection today: N6).
- Gap 3, `build/module/map/MenuDisplayerTest`: `maybePopup` with `popupTrigger` true and false, on press and on release, alt and shift,
  breached threshold, lasso, no piece. Stop before `popup.show` (it needs a showing component): use a recording subclass if a
  protected hook exists. If no hook exists, see "Do not" below.
- Gap 4, `build/module/map/PieceMoverMouseTest`: press, drag, release into `PieceMover` with a stub `Map`; override `performDrop`
  (protected) to record. Cover `canHandleEvent` (consumed, shift, selection toggle, `clickCount != 1`, button), `isClick` and the drag
  threshold, `breachedThreshold`, and that a `clickCount=2` release does not drop.
- Gap 5 (part), `build/module/map/StackExpanderTest`: `mouseReleased` with `clickCount` 1 against 2 on a real `Stack`, main button only,
  consumed events ignored, the event consumed afterwards. `build/module/map/ZoomerTest`: `setZoomFactor`/`getZoomFactor`, `Map.getZoom()`
  with and without a `Zoomer`, and `centerAt` on a `setUpView()` map (register the scroll prefs; TB "Unverified items", `setUpView`).
  Leave the wheel listeners out (DESIGN.md §10).
- N9: one test that a `PrivateMap` that is not set up does not pass a mouse listener to its view (TB "Unverified items",
  `PrivateMap.View`). If `PrivateMap` cannot be built headless, record that in TEST_BASELINE.md instead and go on.
- `docs/touch/TEST_BASELINE.md`: a new section "Phase 4a characterisation tests" listing each class, its gap, its test count, and
  any behaviour that surprised you (cite file:line). Remove gaps 1 to 4 and the covered part of 5 from §3.2's "not covered" claims.

**Each test pins today's behaviour, even where it looks wrong.** Name such a test after what happens (for example
`buttonThreeReleaseClearsSelection`), put "Characterises current behaviour" and the file:line in its Javadoc, and list it in the
TEST_BASELINE section. Do not fix it.

**Do not:** edit any file under `src/main`; add a dependency; touch `VASSAL.touch..`; add a test that needs a display, `DragSource`
or `Map.addTo` (they throw headless; CI has no display, TB §1.4). If a gap cannot be tested without a production change (a seam),
stop on that point, write a DECISIONS.md entry headed `## <date>: <title> (Phase 4)` with `**Phase:** 4` and `**Depends on:**`,
and tell me before you go on. Reset every singleton you touch (`KeyBuffer`, `DragBuffer`, `Map.activeMap`) in `@AfterEach`.

**Conventions:** Java 17; LGPL header copied from `vassal-app/src/main/java/VASSAL/build/module/map/Zoomer.java:1-12`; tabs are a
Checkstyle error; follow the indentation of the harness file; JUnit 5 and Mockito as in the files above.

**Build and test (narrowest first, output to a scratch file, grep for `FAIL|ERROR|BUILD`):**
1. `./mvnw test -pl vassal-app -q -Dcheckstyle.skip=true -Dspotbugs.skip=true -Dclirr.skip=true -Dtest='MapMouseDispatchTest,KeyBuffererTest,MenuDisplayerTest,PieceMoverMouseTest,StackExpanderTest,ZoomerTest'`
2. The TB §3.4 "Always" set, to show nothing else changed.
3. `./mvnw -q -pl vassal-app test-compile` with Checkstyle on.
4. Run the new tests once with `DISPLAY=` empty, to prove they are headless.
5. Do not run the full suite yourself. At the end, ask me to run `./mvnw test` in my terminal and paste only the failures.

**Definition of done:**
- Every new test passes on unchanged VASSAL code, also with `DISPLAY=` empty.
- Each test class can fail: for each gap, break the production behaviour once by hand (for example drop `clickCount` in
  `Map.translateEvent`, or remove the `clickCount == 1` check in `PieceMover.canHandleEvent`), show the failing test name, then
  revert (do not commit). Name each mutation in the commit message.
- Checkstyle passes on the test sources.
- Small commits, one per gap plus one for the docs. End every commit message with the attribution line from the system reminder.
- Run the `reviewer` subagent on `touch-support..touch-phase4a`. Fix blockers and should-fixes; nits go to `docs/touch/FOLLOWUPS.md`.
  Merge into `touch-support` only when I say so.

**Finish with** (15 lines or fewer): worktree path, files changed, test counts per class, behaviours pinned that look wrong,
the mutation results, the command I should run for the full suite, any new DECISIONS entries, and open questions for 4b.

---

## Prompt 4b: TouchSupport, TouchGestureBridge and the Map hook (mode A)

Implement Phase 4 step 2 (4b) of touch support in VASSAL (repository `/home/hardwarebob/git/vassal`), as specified in
`docs/touch/DESIGN.md` §6 and §10.

**Read first, and treat as established (do not re-explore):**
1. `CLAUDE.md`: Architecture hard rules, Conventions, Build and test, Workflow (the self-check list and the review loop).
2. `docs/touch/DESIGN.md` §2 (rules 6, 7, 9), §3 (threading and lifecycle rows), §5.1 (selection and fallback), §6 (every row of the
   table, the two modes, the drag-and-drop risk), §7 (the `touchEnabled` key, mouse-only users), §9 rows N1, N4, N6 to N9, §10 Phase 4 row.
3. `docs/touch/DECISIONS.md`: the `(Phase 3)` entries, above all "What the recognizer guarantees when a handler throws" (integration
   must not throw from the handler) and "Threat model for the layer rules"; and the `(Phase 4)` entries "N1 result" and
   "Pinch keeps the map point under the fingers".
4. `docs/touch/TEST_BASELINE.md` section "Phase 4a characterisation tests": the 4a tests, the behaviours they pin, and
   "Findings about the test set-up" (the event-thread hold, sized ancestors, `Op.load`, Mac legacy, Checkstyle on tests).
5. `docs/touch/FOLLOWUPS.md`: the items that name Phase 4.
Read VASSAL source only at the file:line references these documents give. Read the `touch.api` and `touch.gesture` signatures, not
their implementation, and `T/touch/api/FakeTouchSource.java`.
The plan must also say how 4b's code meets these 4a findings (TEST_BASELINE, "Behaviour pinned"): `PieceMover` drops on a
clickCount=1 main-button release even with no press (`releaseWithoutPressDrops`); `MenuDisplayer` opens the menu on any
`popupTrigger` release, even after the drag threshold was breached (`triggerIgnoresBreachedThresholdAndLasso`; the recognizer's
20 px slop is wider than VASSAL's drag threshold, so an emulated stream can breach it during a long press); a release during an
open band-select resolves it (`buttonThreeReleaseDuringBandSelectResolvesIt`), so state which order of real and synthetic releases
the bridge relies on and why it holds for Tier 1 (re-posted events run after the real release) but not necessarily for Tier 2.

**Work in a new git worktree** at `~/git/vassal-touch-phase4b` on a branch `touch-phase4b`, created from `touch-support`.
Say the worktree path at the start and in the final report.

**Scope (exactly this):**
- `vassal-app/src/main/java/VASSAL/touch/integration/`:
  - `TouchSupport`: reads `touchEnabled` from `Prefs.getGlobalPrefs()` (a missing value means off); when off, it does nothing at all
    (no listener, no service loading, no thread, no timer). When on: loads sources with `ServiceLoader<TouchSource>`, selects one by
    §5.1 (probe all, highest priority, tie to lower `id()`), falls back with a log line per source when none is available or
    `start` throws. It keeps one `GestureRecognizer` per window, re-posts every source event with `SwingUtilities.invokeLater`,
    and drives `onTick` from `nextDeadline()` with a Swing `Timer`. It attaches the source to a map's window when the view gets one
    (HierarchyListener) and detaches it when the view loses it.
  - `TouchGestureBridge implements GestureHandler`: finds the `Map.View` under the gesture's screen point, converts the point (§3,
    "Screen to map"), and does the mode A actions of the §6 table: nothing for Tap and Drag; a synthetic `MOUSE_RELEASED`
    `clickCount=2` for DoubleTap (skipped if the last real release already had `clickCount >= 2`); a synthetic `MOUSE_RELEASED`
    `popupTrigger=true`, button 3, at the press point on `LongPress(END)`; viewport move for Pan; coalesced `setZoomFactor` plus
    `centerAt` for Pinch (nothing if `getZoomer()` is null); drop pending synthetic events on CANCEL. Synthetic events go through
    `Map` dispatch only (`map.mouseReleased`), never straight to a listener. The bridge catches and logs any exception, so the
    recognizer's handler never throws.
  - Registration on a map only through `Map.addLocalMouseListener` and the view's `add*Listener` methods (so `PrivateMap` keeps its
    gating, N9).
  - A test seam, so tests use `FakeTouchSource` without a `META-INF/services` file, without sleeping, without a window and without
    the Swing event thread (for example a package-private constructor). It replaces: the source list (`Supplier<List<TouchSource>>`),
    the timer (a scheduler), `SwingUtilities.invokeLater` (an executor; tests run it inline, because `EdtGameModule.drainAndHold()`
    parks the event thread during a test body), the window lookup (a function from component to window key; a headless test
    has no `JFrame`), and the `touchEnabled` read (a `BooleanSupplier` or a static `Prefs` mock).
- `Map.addTo`: one call to `TouchSupport` next to the DnD set-up (DESIGN.md §6 gives the lines). It is the only change to an existing
  VASSAL file, apart from the drag seam below.
- Drag seam (DESIGN.md §6, drag-and-drop risk): N1 failed on XWayland. During planning, write the seam's design as a DECISIONS.md
  entry and wait for my approval; it must meet the "Constraint for the seam" in DECISIONS "N1 result" (a mouse drag works on
  XWayland, Tier 1 may not tell a finger from a mouse, N3) and may conclude that the seam waits for Tier 2 or a preference. Change no
  drag code until I approve; the rest of 4b does not wait for it.
- `T/build/module/EdtGameModule.java` (4b tests reuse it), before the test writer runs: fix the FOLLOWUPS items "drainAndHold ignores
  the result of `parked.await`" (throw on false) and "a second `drainAndHold()` without `uninstall()`" (guard it). Leave the other
  hold nits; do not change the 4a test classes.
- Pinch near 1.0 (FOLLOWUPS, replay test): decide whether the bridge ignores a pinch whose scale stays within a band around 1.0.
  Record the decision in DECISIONS.md; if it changes recognizer output, update `GestureReplayTest.step7ThreeFingerTapGivesNoSingleFingerGesture`.
  If you are unsure, leave it and keep the follow-up.
- **Order (roles):** the plan fixes the public signatures of `TouchSupport`, `TouchGestureBridge` and the test seams, and I
  approve it. Commit stubs (bodies throw `UnsupportedOperationException`). Then run the `test-writer` subagent with: the worktree
  path, the spec (the sections above), the stub files, the test class names, and the harness files 4a used. The harness files to
  give it: `T/build/module/EdtGameModule.java`, `MapMouseDispatchTest`, `map/ZoomerTest` (sized ancestors, `Op.load` stub,
  suppression flag), `map/KeyBuffererTest` (`SwingUtils.setMacLegacy(false)`), `map/PieceMoverMouseTest`, `PrivateMapListenerGateTest`.
  Check its tests against the spec (not against your plan) and commit them as its own commit. Then implement until they pass. Change one of its
  tests only with a spec reason in the commit message. Report its spec gaps to me before you implement around them.
- Tests under `vassal-app/src/test/java/VASSAL/touch/integration/` (written by `test-writer`), headless `new Map()` plus `FakeTouchSource`:
  - one test per §6 table row, asserting what reaches a recording local listener and the `Zoomer`/viewport;
  - no synthetic event the bridge sends reaches `PieceMover.performDrop` (use the 4a `PieceMoverMouseTest` recording override);
  - pinch keeps the map point under the fingers (DECISIONS "Pinch keeps the map point under the fingers"): off the view centre,
    over several steps, and near a map edge (clamped); use the `ZoomerTest` set-up;
  - the double-tap skip after a real `clickCount=2` release; CANCEL dropping pending events;
  - long press: the synthetic release does not change the selection (N4, N6), using the behaviour 4a pinned;
  - selection and fallback: two fake sources with different priorities, a tie, none available, `start` throwing, a later CANCEL and stop;
  - two `Map` instances with separate windows or views (N7);
  - a `PrivateMap` that is not set up gets no touch action (N9; 4a found it constructible headless);
  - **touch off:** `TouchSupport` registers no listener, loads no service, starts no timer; and every 4a test still passes unchanged.
- `TouchArchitectureTest` must pass unchanged. Integration may import VASSAL, AWT, Swing, api and gesture, and no `platform` class (rule 9).
- `docs/touch/FOLLOWUPS.md`: delete the items this phase does.

**Do not:** create `platform` code or a `META-INF/services` file; build mode B; add preference UI, labels or user-visible messages
(Phase 6: until then, log only); change a gesture threshold default or a recognizer transition; edit any other existing VASSAL file;
add a dependency. If DESIGN.md is wrong, ambiguous or incomplete, stop on that point, write a DECISIONS.md entry headed
`## <date>: <title> (Phase 4)` with `**Phase:** 4` and `**Depends on:**`, and tell me before you go on.

**Conventions:** Java 17; LGPL header; tabs are a Checkstyle error; follow the existing indentation; Javadoc on every public type and
method. Log text has no contractions. Every guarantee you write in DESIGN.md or DECISIONS.md states its preconditions.

**Build and test (narrowest first, output to a scratch file, grep for `FAIL|ERROR|BUILD|Exception in thread`):**
1. `./mvnw test -pl vassal-app -q -Dcheckstyle.skip=true -Dspotbugs.skip=true -Dclirr.skip=true -Dtest='VASSAL.touch.**.*Test'`
2. The 4a classes (`MapMouseDispatchTest,KeyBuffererTest,MenuDisplayerTest,PieceMoverMouseTest,StackExpanderTest,ZoomerTest,PrivateMapListenerGateTest`)
   and the TB §3.4 "Always" set, to show mouse behaviour is unchanged. Then run `-Dtest='VASSAL.build.**.*Test'` twice: the
   event-thread fault showed in 2 of 4 runs of that set and never in a single class.
3. `./mvnw -q -pl vassal-app compile` with Checkstyle and PMD on. Maven Checkstyle does not check test sources: run Checkstyle
   directly on the new test files with the command in TEST_BASELINE "Findings about the test set-up".
4. Do not run the full suite yourself. At the end, ask me to run `./mvnw test` in my terminal and paste only the failures.

**Definition of done:**
- Every new test passes headless; the 4a tests and `TouchArchitectureTest` pass unchanged.
- Checkstyle and PMD pass.
- The "touch off" test can fail: make `TouchSupport` add its listener while off, show the failing test, revert (do not commit).
- Small commits: stubs, tests (test-writer), TouchSupport and selection, bridge, Map hook, docs. End every commit message with the attribution line from
  the system reminder.
- Run the `reviewer` subagent on `touch-support..touch-phase4b`. Fix blockers and should-fixes; nits go to `docs/touch/FOLLOWUPS.md`.
  Merge into `touch-support` only when I say so.
- Write the hardware hand-back for N4 and N8 (what to try on the touch laptop, what to capture) in the final report. Phase 5 needs
  a real source first, so these run then.

**Finish with** (15 lines or fewer): worktree path, files changed, test counts, the one `Map.java` change, any new DECISIONS entries,
the N4/N8 hand-back, the command I should run for the full suite, and open questions for Phase 5.
