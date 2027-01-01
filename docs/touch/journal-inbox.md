# Journal inbox

## 2027-01-01 · Build-or-reuse check, security-reviewer agent, first security review and design changes · Phase 5
**Prompt** (verbatim, trimmed to the 1-2 prompts that mattered):
> since layer 1 and 2 are independent of vassal that makes them fairly generic - are there existing modules for those layers that I could have leveraged and adapted for layer 3?
> I want to perform a security review on the proposed design and create a new agent for this, so I can perform the review at any point that is independent. [...] Ensure the review can cover all main OS
**Outcome:** docs and one agent file only, no code; no build or test run, nothing tested on hardware, nothing pushed.
- `.claude/agents/security-reviewer.md` and `docs/touch/SECURITY_FINDINGS.md` (`fa0b2bdaf`): 8 findings, no blocker, 6 should-fix, 2 nits.
- "Build or reuse" decision, NEWT and FastTouch notes for 5b and the Windows spike (`c93838f6b`): no library replaces our layers.
- SEC-1 to SEC-4 design changes accepted by me (`96f7d1fe5`): a source sees only VASSAL's windows, one sink per window, a failure signal, native-code rules; new prompt 5a-0.
- Agent instructions clarified after its first run (`1203b3d6b`): gates explained, phase prompts checked before calling the design silent, downloads, report length. Updated version not run yet.
**Surprises:** the agent corrected itself several times after checking the source: wrong NEWT file named, an overstated long-press difference to libGDX, a Windows
probe tip that Microsoft documents as undefined, and a design table deleted by its own edit script (found in the diff, restored). The new agent type was not available in the session that
created it, so a general-purpose agent followed the same file. Touchscreen Macs exist since late 2026.
**Lesson:** look for existing work and do a security review before the design is fixed; both came late here, and the security review changed the api.
**Tip:** tell an independent reviewer only the target, not your opinion, and check its main claims before recording them.
**Watch out:** the SEC-1 rule may cost pan and pinch on Linux: the only evidence for mode A came from whole-screen capture, which is now banned (not verified, 5b measures it).
**Cost:** Estimated $5.67; API 13m 40s, wall 49m 53s; 129 lines added, 0 removed; claude-opus-5-6 $5.25 (5.6m cache read, 382.3k cache write, 80.2k output) (computed from the transcript); prompt cache 94% of input from cache; subagents: yes, $1.66 on claude-opus-5-6; plan limits 5h 8%, 7d 1% (status line); as of 12:46; model used: claude-opus-5-6; subagents used: yes, one general-purpose agent in the security-reviewer role.
**Open questions / TODO:** run 5a-0, then 5a; does a window-only XI2 selection work beside AWT (5b); ship all of JNA or a trimmed jar (SEC-6); add a macOS CI job before release;
when to run the security reviewer as routine; ~~work the agent's notes on unclear instructions into its file~~ closed 2027-01-01 (`1203b3d6b`).
**Sources:** DESIGN.md, DECISIONS.md, FOLLOWUPS.md, phase5-prompt.md, TouchSource and TouchSupport, XI2 protocol text, Microsoft Learn, the libGDX, JogAmp and FastTouch repositories.

## 2027-01-01 · 5a-0: one sink per window, and a failure signal for touch sources · Phase 5
**Prompt** (verbatim, trimmed):
> Change TouchSource and its use in TouchSupport [...] as DESIGN.md §3, §5.1 and §6 specify. No touch source exists in src/main yet, so this is the cheapest moment.
> yes, merge touch-phase5a0 into touch-support

**Outcome:** `TouchSource` has `start(onFailure)` and `attach(window, sink)`; `TouchSupport` keeps windows apart, runs the three checks of §6 and falls back to the next lower source (`bd3e87b5b`).
Stubs `43e8eebd4`, tests `5dee9fc69`, docs `e0c7c53ed`, review nits `0da3d7651`, merged into `touch-support` as `179c092fc` (not pushed). SEC-2 is fixed, and so is the failure half of SEC-3.
Tested: 288 touch tests pass (225 before), also after the merge; I ran the full suite on the branch: BUILD SUCCESS. Removing the menu check fails 5 tests, removing the fallback 28.
Not tested: the production readers for "menu open" and "modal dialog", which need a display.
**Surprises:** my prompt said that all other 4b tests pass with only new signatures. Three could not: they pinned "Bridge rules" 7 and 15, which the new decision replaced, so the plan removed them.
One test-writer test was wrong: a pinch has scale 1 at its BEGIN, so a single move cannot zoom. The first run of the code showed it, and §3 settled it.
**Lesson:** when a decision replaces a rule, look for the tests that pin the old rule before promising that existing tests stay the same.
**Tip:** try "can this test fail?" changes in throwaway copies of the worktree: three ran at the same time in 47 s and the real one stayed clean.
**Watch out:** two branches that both add to the end of `FOLLOWUPS.md` conflict at the merge; commit such notes before merging.
**Cost:** Estimated $5.75; API 13m 32s, wall 34m 27s; 103 lines added, 0 removed; claude-opus-5-6 $4.68 (5.3m cache read, 325.5k cache write, 67.3k output), claude-sonnet-5-6 $0.67 (628.0k cache read, 106.6k cache write, 34.2k output) (computed from the transcript); prompt cache 93% of input from cache; subagents: yes, $1.55 on claude-opus-5-6, claude-sonnet-5-6; plan limits 5h 18%, 7d 2% (status line); as of 16:01; model used: claude-opus-5-6; subagents used: yes (`test-writer`, `reviewer`).
**Open questions / TODO:** 5a: add two steps to the hardware checklist, touching the map with a menu open and with a modal dialog open. Before 5b: should any other `Error` from a source
also trigger the fallback, and should a failed `stop()` be logged as a warning? The worktree `~/git/vassal-touch-phase5a0` can be removed.
**Sources:** CLAUDE.md, DESIGN.md, DECISIONS.md, SECURITY_FINDINGS.md, FOLLOWUPS.md, prompts/phase5-prompt.md, the `touch/api` and `touch/integration` code and tests, JDK 21 source (Swing hit-testing, popups)

Start the next task (prompt 5a) with `/clear`: yes.

## 2027-01-01 · Stop GNOME's on-screen keyboard appearing when touching a VASSAL map · Phase 5
**Prompt** (verbatim):
> I'm on ubuntu xorg testing vassal and when I interact on a map, the on screen keyboard keeps appearing when I use the touch screen; how do I disable it?
**Outcome:** GNOME Shell 46, X11: accessibility keyboard already off; the shell's own touch-mode auto-show (read in its keyboard.js) explains the pop-up.
Local extension `~/.local/share/gnome-shell/extensions/no-touch-osk@local/` (metadata.json, extension.js); user confirmed it works.
- On (block the pop-up): after creating the files, Alt+F2, `r`, Enter, then `gnome-extensions enable no-touch-osk@local`.
- Off (restore it): `gnome-extensions disable no-touch-osk@local` (not verified).
Note with file contents added to `docs/touch/FOLLOWUPS.md` in worktree vassal-touch-phase5a (not committed). No build or tests run.
**Surprises:** the pasted commands left an empty folder ("does not exist"); the agent then wrote the files itself. Pasting as the cause is not verified.
**Lesson:** The accessibility switch does not control GNOME's automatic touch keyboard.
**Watch out:** The extension affects every app and lists only GNOME 46.
**Cost:** Estimated $0.20; API 0m 39s, wall 9m 35s; 0 lines added, 0 removed; claude-sonnet-5-6 $0.18 (277.5k cache read, 27.4k cache write, 4.3k output) (computed from the transcript); prompt cache 91% of input from cache; subagents: none; plan limits 5h 1%, 7d 4% (status line); as of 19:25; model: Sonnet 5.6; subagents: no.
**Open questions / TODO:** Does the pop-up also occur with VASSAL touch support off? Can VASSAL prevent it?
**Sources:** GNOME Shell keyboard.js, docs/touch/FOLLOWUPS.md

## 2027-01-01 · Commit the GNOME on-screen keyboard follow-up note (continues the entry on stopping the pop-up) · Phase 5
**Prompt** (verbatim):
> commit the follow-up note
**Outcome:** committed `docs/touch/FOLLOWUPS.md` alone as `f9737693e` on `touch-phase5a` (worktree vassal-touch-phase5a). This replaces "not committed"
in the earlier entry. `docs/phase5a-hardware-results.md` stays staged and uncommitted. No build or tests run.
**Tip:** `git commit -m "..." -- <file>` commits one file and leaves other staged files out.
**Cost:** Estimated $0.09; API 0m 25s, wall 3h 2m; 0 lines added, 0 removed; claude-sonnet-5-6 $0.07 (195.2k cache read, 5.6k cache write, 2.8k output) (computed from the transcript); prompt cache 97% of input from cache; subagents: none; plan limits 5h 1%, 7d 4% (status line); since the last /journal at 19:25; as of 22:28; model: Sonnet 5.6; subagents: no.
**Sources:** docs/touch/FOLLOWUPS.md

## 2027-01-02 · Finish Phase 5a: process the hardware results, fix the lost-release bug, merge · Phase 5
**Prompt** (verbatim, trimmed):
> is there anything remaining for phase5a?
> 10b with the mouse: [...] RESULT: this works, it is the 'reorganized' command, which is specific to the WIF module.
**Outcome:** 5a merged into `touch-support` (`dc0e13cf9`, not pushed). Results file `5be26bd4e`; fix and 7 tests `05962d8c6` (`KeyBufferer.java`, `KeyBuffererTest.java`);
docs `7c0f55923` and `92c8d2296` (DECISIONS "Tier 1 on hardware", DESIGN §9, FOLLOWUPS). Full suite (run by me): 1407 tests, 0 failures. Finger retest passed on Xorg and Wayland.
Bug: when a finger's press closes a menu, its release never arrives. VASSAL kept the old selection box open, so the next menu command did nothing or could change another unit.
Not tested: Action Button menus (the module has none); the changed mouse case (box dragged off the map) was found by reading only.
**Surprises:**
- The agent's first 80 simulated runs all passed, because a simulated mouse loses no release. My mouse comparison showed it was a touch bug; a small logger (`MenuSpike`) proved the cause.
- The agent first said nothing tells a finger from a mouse. The events just before the press do, on Xorg and Wayland (only one mouse press per session compared).
- The agent wrongly claimed its simulated fix would break a right-click during a box selection; a test that refused to fail exposed that.
- The stuck touch after a finger drag on Wayland also happens with touch off, so our code does not cause it.
- The reviewer found that the fix changes one rare case for mouse-only users. I accepted it.
**Lesson:** When a simulation passes but the hardware fails, look for what the simulation cannot do, then log exactly that on the hardware.
**Tip:** Repeat a failing touch step with the mouse: one minute of testing shows whether touch is to blame.
**Watch out:** A fix for touch in a core VASSAL file can also change mouse behaviour; have the review check for that.
**Cost:** Estimated $7.35; API 15m 22s, wall 1h 43m; 0 lines added, 0 removed; claude-opus-5-6 $6.25 (10.0m cache read, 354.2k cache write, 89.3k output), claude-sonnet-5-6 $0.49 (625.5k cache read, 89.8k cache write, 12.4k output) (computed from the transcript); prompt cache 96% of input from cache; subagents: yes, $1.28 on claude-opus-5-6, claude-sonnet-5-6; plan limits 5h 9%, 7d 5% (status line); since the last /journal at 22:28; as of 00:12; models: Opus 5.6, earlier Sonnet 5.6; subagents: yes (test-writer, reviewer).
**Open questions / TODO:** Can the finger signature fix dragging on Wayland (needs about 20 more mouse presses)? Can a hold open a menu while another is open? Show the hover view during a long press (Phase 6)?
**Sources:** phase5a-hardware-results.md, phase5-prompt.md, DECISIONS.md, DESIGN.md, FOLLOWUPS.md, KeyBufferer.java, MenuDisplayer.java, touch-spike logs
Start the next task (5b) with `/clear`: yes.
