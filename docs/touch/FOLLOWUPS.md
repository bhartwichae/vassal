# Follow-ups

Nits from reviews (see CLAUDE.md, Workflow, review loop). Each item names the review it came from. Delete an item when it
is done.

## Review of cf891cf0f..019896ec6 (2026-12-30, Phase 3)

- [ ] DECISIONS.md, accepted residuals ("rules 5 and 7" line): add rule 9. ArchUnit cannot see an integration class that
      loads a platform class by name (`Class.forName("VASSAL.touch.platform.linux...")`) or a `META-INF/services` file,
      so rule 9 has the same blind spots as rules 5 and 7.
- [ ] DECISIONS.md, the layer-rules / threat-model entry (Phase 3): add "What the recognizer guarantees when a handler
      throws" to its **Depends on**, because item 5 relies on it.
- [ ] `endMulti` reordering in cf891cf0f: no test can tell the old order from the new (a stale `kind` is only read in
      MULTI, and `enterMulti` resets it). The commit is already made; when this branch goes into a PR, say in the
      description that this change is for consistency and fixes no bug a user could see.

## Replay test of the Phase 1 captures (2026-12-30, after Phase 3)

- [ ] A quick two- or three-finger tap can become a small `Pinch` (xorg150 step 7: scale 1.05 after 40 ms). Left as it is
      in Phase 4b (DECISIONS "Bridge rules", 13); decide with hardware in Phase 5 whether integration ignores a pinch whose scale stays close to 1.0, or whether `pinchMinSpanChangePx`
      should grow. When it changes, `GestureReplayTest.step7ThreeFingerTapGivesNoSingleFingerGesture` must be updated.
- [ ] When the Linux Tier 2 (XI2) source exists, run it against the same takes on hardware and compare with the replay.

## Review of touch-support..touch-replay (2026-12-30, replay test)

- [ ] `GestureReplayTest` step 5: the wayland100 `Drag(BEGIN)`/`Drag(CANCEL)` before the Pan is stated in DECISIONS.md but
      not asserted; pin it, so the claim cannot silently become false.
- [ ] DECISIONS.md, replay entry, Result: "finds the intended gesture in every take" is too broad (xorg150 step 7 gives a
      Pinch; the wayland100 step 5 pan is only about 40 px). Reword to "in every take; two need comment:".
- [ ] DECISIONS.md, replay entry, Preconditions: also name wayland150, where XWayland reports 1280x800 for the 1920x1200
      panel, so the px thresholds are about 1.5x longer on the glass.
- [ ] DECISIONS.md, replay entry, **Depends on**: add "Gesture recognizer details left open by DESIGN.md §4 (Phase 3)"
      (rule 1, late timers: the replay never ticks between events; rule 4, third finger).
- [ ] `GestureReplayTest`: assert `Gesture.pointerEmulated()`, for example true for step 1 taps and step 5 pans (the OR
      rule), since the fixtures carry the flag and §6 relies on it.
- [ ] `GestureReplayTest` step 7 Javadoc and DECISIONS.md item 1: "slid 32 px in 40 ms, past the 20 px pinch threshold"
      mixes measures. The finger slid 32 px in 28 ms after the second DOWN; the threshold is on the span change, 23 px at BEGIN.
- [ ] `GestureReplayTest` step 5 Javadoc: one line is 150 characters; wrap at 120 like the rest of the file.

## Test-writer calibration (2026-12-30, Phase 4)

- [ ] `GestureRecognizerTest`: the 61 tests from Phase 3 cite no spec source each (0 of 61). Only the class Javadoc and
      the section comments name the sources, by group. Add a one-line Javadoc citing its DESIGN.md §4 row or
      DECISIONS.md item to each, as the 21 calibration tests do.

## Phase 4a characterisation tests (2026-12-30)

- [ ] `KeyBufferer.repaintSelectionRect` repaints the bottom edge at `selection.y + selection.width`
      (MM/KeyBufferer.java:609); probably `height`. Repaint only, not a touch issue; an upstream fix, not ours to make in 4a.
- [ ] Build: Checkstyle does not check test sources, and `-Dcheckstyle.includeTestSourceDirectory=true` has no effect
      (TEST_BASELINE "Phase 4a characterisation tests"). Decide whether the touch tests get a direct Checkstyle run (script
      or CI step), and correct CLAUDE.md "Build and test" if it implies tests are checked.

## Event-thread fix review (2026-12-30, branch `touch-phase4a-edt`)

- [x] (done on `touch-edt-hold`) `EdtGameModule.uninstall()` (T/build/module/EdtGameModule.java:85-93) restores `saved` even if `install()` never ran:
      a `setUp` that throws before `install` (for example `mockStatic(Op)`, ZoomerTest.java:88) would null `theModule` and break
      later `MockModuleTest` subclasses (static `initialized` flag, MockModuleTest.java:13-19). Add an `installed` flag.
- [x] (done on `touch-edt-hold`) MapMouseDispatchTest.java:141 and ZoomerTest.java:122: put `EdtGameModule.uninstall()` in try/finally, so the
      `staticGm`/`staticGo` mocks are closed even if it throws (InterruptedException from `invokeAndWait`).
- [x] (done on `touch-edt-hold`) EdtGameModule.java:35-36 Javadoc: "no queued listener runs during a test body" overstates; `invokeAndWait` drains only
      events already queued. Say that.
- [ ] TEST_BASELINE.md §3.4 heading still says "inferred from configuration, not run"; its commands have since been run.

## Event-thread hold review (2026-12-30, branch `touch-edt-hold`)

- [ ] `uninstall()` drains one level only (EdtGameModule.java:134-139); work queued by the drained events runs after the field
      is restored. Not seen (0 traces); draining twice would make it less likely.
- [ ] ZoomerTest.java:122-131 and MapMouseDispatchTest.java:137-148: the static-mock `close()` calls in `finally` are not
      null-guarded; a `setUp` that throws between `mockStatic(GlobalOptions)` and `mockStatic(GameModule)` leaks a mock.
- [ ] Javadoc (ZoomerTest.java:66-72, EdtGameModule.java:41-45): state the preconditions of "no queued layout changes the
      viewport": the hold started, and the test body takes under 10 s.
- [ ] ZoomerTest.java:71 says "failed once in a full suite run"; also give the 2-of-4 reproduction, or point to TEST_BASELINE.

## Phase 4b, TouchSupport and bridge (2026-12-31)

For Phase 5:

- [ ] Tier 1 must send CANCEL when a drag-and-drop starts. Built and tested in 5a (DECISIONS "Tier 1 listens through the toolkit", 4); tick it
      after the hardware check (5a checklist, step 4): that `dragMouseMoved` or `dragDropEnd` really comes for a finger.
- [ ] Tier 2: a synthetic release is dropped while a real button is down (DECISIONS "Bridge rules", 2). If XI2 events often overtake the
      AWT release, menus and double taps get lost; decide whether to wait for the release instead.
- [ ] The drag seam (DECISIONS "Drag seam") and N2, a started drag when the second finger lands, are not handled.

Other:

- [ ] While an LOS thread or a rotation is on the map's listener stack, a synthetic release goes to it. An LOS thread takes a button-1 release
      as its end (MM/LOS_Thread.java:600). Check whether a double tap can hit that.
- [ ] The log line per source (DESIGN.md §5.1) has no test. It was checked once with a throwaway program (2026-12-31).
- [ ] A private map that the player may see but not access gets no touch pan, though its scroll bars work with the mouse.

## Review of touch-support..touch-phase4b (2026-12-31, Phase 4b)

- [ ] Nothing fails if `TouchSupport.register(this)` is removed from `Map.addTo`, or if the production preference reader always says off:
      `Map.addTo` needs a display. A Phase 5 or 6 run with a real source covers both.
- [ ] The hook added two lines to Map.java, so `Map.java:NNN` references written before 2026-12-31 are off by 1 (up to line 983) or 2 (after it).
- [ ] A map that leaves a window which still shows another map keeps its pending release, zoom step and pan or pinch target
      (`TouchSupport.leave`). The reviewer found only harmless effects.
- [ ] A double tap on a piece whose Action Button opens a menu shows that menu once more, because `MenuDisplayer` also acts on button-1
      releases (MM/MenuDisplayer.java:258-300). Look at it on hardware together with N4.
- [ ] `TouchSupport.loadSources` would loop forever if reading the services files kept failing with an `IOException`. Very unlikely.

## Documentation, once the design is implemented (2027-01-01, human request)

- [ ] `journal.md`, Overview: update the architecture to describe the implemented design once completed, including an
      ASCII-based diagram.

## Review of touch-support..touch-phase5a0 (2027-01-01, Phase 5a-0)

"Details" is DECISIONS.md, "Fallback and hit-test details".

- [ ] Before 5c (5b changes no VASSAL code): `TouchSupport.release` logs a failed `stop()` at debug only, but a failed `detach` is a warning. A native source that could not undo
      its hooks (DESIGN.md §5.5, native code rule 4) would go unseen. Make it a warning.
- [ ] Before 5c: only `RuntimeException` and `LinkageError` count as a failure of a source. Another `Error` from `start` or `attach` skips the fallback and
      leaves `TouchSupport.register`. Decide whether that is right for native code, and say it in the preconditions of Details.
- [ ] No test makes `stop()` throw during a fallback, or `detach` throw (Details, 6). `IntegrationHarness.Source` needs a switch for each.
- [ ] No test shows that a pan or pinch is not checked again once it has begun (Details, 3).
- [ ] `TouchWindowTest` and `TouchFailureTest` cite "Plan a/b/c" and "will be DECISIONS"; these are now items 1, 3 and 2 of Details.
- [ ] DESIGN.md §5.1 and §6: add a pointer to Details, as earlier phases did for their entries.

## Phase 5a, Linux Tier 1 (2027-01-01)

Both need a change in `touch/integration`, which 5a did not touch:

- [ ] A stall of more than 600 ms on the event thread can turn a tap into a long press. The gesture timer ticks the recognizer before the release that is
      already in the queue gets through (`TouchSupport.WindowTouch.onTimer`). Let the queued input go first, for example by posting the tick once with
      `invokeLater`. Only then is it worth stamping Tier 1's events from `MouseEvent.getWhen()` (DECISIONS "Tier 1 listens through the toolkit", 5).
- [ ] A press that closes an open menu can count as on the map (DECISIONS "With Tier 1, a press that closes a menu can count as on the map"). A fix would
      check for an open menu when the source delivers the DOWN, not when the re-posted event runs. 5b: TouchBegin came 0.8 to 1.6 ms before the PRESSED that closes the menu (12 of 12), which is too
      close to rely on once the check has to go through the event thread. Decide with the 5c plan.

## Review of touch-support..touch-phase5a (2027-01-01, Phase 5a)

- [ ] `LinuxEmulatedPointerSource.DesktopAwt` has no test, because it needs a display. If its `addDragSourceMotionListener` call were missing, `dragDropEnd` would
      hide that, also on hardware.
- [ ] No test shows that a source that was stopped and started again still delivers events. The property test restarts it, but checks only that what it sends is valid.
- [ ] `LinuxEmulatedPointerSourceTest` and `LinuxEmulatedPointerSourcePropertyTest` call some rules "not in the spec". Item 7 of DECISIONS "Tier 1 listens through the
      toolkit" now has them.

## GNOME on-screen keyboard on touch (2027-01-01, Phase 5a hardware testing)

- [ ] On Ubuntu with GNOME Shell 46 on Xorg, the on-screen keyboard appears when a VASSAL map is touched, although the accessibility screen keyboard is off.
      GNOME shows it in "touch mode" when the last input device is the touchscreen. Check whether it also happens with touch support off, and whether
      VASSAL can prevent it (not investigated).
      Workaround for one machine, a local extension in `~/.local/share/gnome-shell/extensions/no-touch-osk@local/`:
      - `metadata.json`: `{"uuid": "no-touch-osk@local", "name": "No touch on-screen keyboard", "description": "Stops the keyboard appearing automatically on touch", "shell-version": ["46"]}`
      - `extension.js`: a default-exported class that imports `Main` from `resource:///org/gnome/shell/ui/main.js`. `enable()` sets
        `Main.keyboard._lastDeviceIsTouchscreen = () => false`; `disable()` deletes that property; both then call `Main.keyboard._syncEnabled()`.
      - Block the automatic keyboard: restart GNOME Shell once after creating the files (Alt+F2, `r`, Enter), then `gnome-extensions enable no-touch-osk@local`.
      - Restore it: `gnome-extensions disable no-touch-osk@local` (not tested).

## Phase 5a hardware results (2027-01-01)

- [ ] XWayland: touch is stuck after a finger drags a piece, also with touch off (same entry, 1). Check whether the drag seam removes it. 5b: XI2 gets nothing in that state either.
- [x] Drag seam: log about 20 ordinary mouse presses on XWayland, some while moving, to test the finger signature (same entry, 3). Done in 5b: 2 of 40 look like a finger, so
      Tier 1 cannot drive the seam; XI2 can (DECISIONS "XI2 beside AWT", 6).
- [ ] Dragging a window by its title bar with a finger did nothing, in both sessions. Check with touch off; the title bar belongs to the window manager.
- [ ] Hover (the stack viewer) does not work with a finger. The human's idea: show it during a long press, hide it on lift when the menu opens. A design change, for Phase 6.
- [ ] A hold while a menu is open only closes it, because the release is lost (DECISIONS "Tier 1 on hardware", 4). Could the touch layer open the next menu without that release?
      5b: with Tier 2 yes in principle, because TouchEnd still arrives (6 of 6 in both sessions). Decide with the 5c plan.
- [ ] After a finger closed a menu, a real right-click on a piece still meets the old selection box (`KeyBufferer.mousePressed` drops it for button 1 only).
- [ ] `KeyBuffererTest.buttonThreePressDuringBandSelectKeepsItOpen` checks `contains(inside)`; the exact selection would be stricter.

## Requested by the human (2027-01-02)

- [ ] Explain what "W-touchscreen" and "W-master" mean (`prompts/phase5-prompt.md`, the 5b variants).
- [ ] Explain clearly Tier 1 and Tier 2, mode A and mode B, and how they relate. Tier is where the touch data comes from: Tier 1 the emulated mouse
      events, Tier 2 XI2 (DECISIONS "Linux touch input", Recommendation). Mode is who makes the tap and drag mouse events: in A the emulated ones still
      arrive, in B integration synthesises them (DESIGN.md §6, "Two modes"). The human believed these are the same; they are not: Tier 1 is always
      mode A, Tier 2 can be either (DESIGN.md §5.2).

## Phase 5b, XI2 probe (2027-01-02)

- [ ] Dialogs were not among the controls that were tried with a touch selection (N10). Tap a button in a dialog in the 5c checklist.
- [ ] A second finger during a band-select was not tried. Add it to the 5c checklist.
