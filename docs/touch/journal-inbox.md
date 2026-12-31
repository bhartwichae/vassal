# Journal inbox

## 2026-12-31 · Phase 4b: connect touch gestures to VASSAL (TouchSupport, bridge, Map.addTo hook) · Phase 4
**Prompt** (verbatim, trimmed):
> Implement Phase 4 step 2 (4b) of touch support in VASSAL [...] The plan fixes the public signatures [...] and I approve it. Commit stubs. Then run the test-writer subagent [...] Report its spec gaps to me before you implement around them.

**Outcome:** new package `VASSAL.touch.integration` (`TouchSupport`, `TouchGestureBridge`, `RealMouse`), one call in `Map.addTo`, a fix in `EdtGameModule`, 71 new tests, three DECISIONS entries dated 2026-12-31. Merged into `touch-support` as `f8655114d` (branch head `727a213ef`), not pushed. Full suite run by me: 1278 tests, 0 failures, 3 skipped. I checked the hook by hand with touch off and on. Not verified: anything with a real finger (N4, N8), because no touch source exists before Phase 5; the fixes made after the review had no second review.
**Surprises:** DESIGN.md said a right-click on empty map space does nothing; the reviewer found that it centres the map. The pinch entry promised a 1 px rounding error, which is false above zoom 1. The reviewer found 5 should-fixes that 62 passing tests had missed. My first full-suite run tested the code from before the review fixes; the log time and the test count (1269, not 1278) showed it.
**Lesson:** A test writer who sees only the spec finds gaps in the spec, and a reviewer who reads the code finds false claims in it, so both are needed.
**Tip:** Compile once and run test groups in parallel JVMs: about 14 s for four groups, without Maven's start-up.
**Watch out:** Start the full suite only after the last commit, and compare the test count with the expected number.
**Cost:** Estimated $8.13; API 24m 6s, wall 1h 35m; 3024 lines added, 11 removed (git, whole branch; the status line counts only Write and Edit calls: 150); claude-opus-5-6 $6.84 (7.7m cache read, 426.8k cache write, 119.1k output), claude-sonnet-5-6 $0.96 (668.2k cache read, 136.0k cache write, 55.6k output) (computed from the transcript); prompt cache 94% of input from cache; subagents: yes, $2.50 on claude-opus-5-6, claude-sonnet-5-6; plan limits 5h 17%, 7d 15% (status line); as of 16:04. Model: Opus 5.6. Subagents: yes, `test-writer` (Sonnet) and `reviewer`.
**Open questions / TODO:** Tier 1 must send CANCEL when a piece drag starts, or a later tap may open a stray menu. Tier 2: event order, fallback to Tier 1, a stop signal for sources. Finger drag on XWayland waits for a source that can tell a finger from a mouse. Does finger jitter (about 16 px) turn a long press into a drag (N4)? Pinches near scale 1.0.
**Sources:** CLAUDE.md, DESIGN.md, DECISIONS.md, TEST_BASELINE.md, FOLLOWUPS.md, Map.java, PieceMover.java, KeyBufferer.java, MenuDisplayer.java, MapCenterer.java, Zoomer.java, PrivateMap.java, Prefs.java

## 2026-12-31 · Write the Phase 5 prompts (Linux touch sources) · Phase 5
**Prompt** (verbatim, trimmed):
> help me generate a prompt for phase 5, just as you did for phase3-prompt.md and phase4-prompt.md

**Outcome:** new file `docs/touch/prompts/phase5-prompt.md` (269 lines) with three prompts: 5a Tier 1 source (ready), 5b XI2 probe on hardware (ready), 5c Tier 2 source with JNA (draft until 5b's result). Committed as `20ba9e3d0` on `touch-support` and pushed to `fork`. No code changed and no tests run; the prompts themselves have not been tried yet.
**Surprises:** DESIGN.md §5.2 cannot be built as written: it puts mouse listeners on the map views, but the layer rules stop the platform layer from knowing which component is a map view. FOLLOWUPS asks for a CANCEL when a drag starts, but the JDK source shows that Java has no "drag started" notification for a drag source. The Phase 1 captures already show that listening for touches on the root window works beside Java's mouse events, which narrows down the 5b probe.
**Lesson:** Check a prompt's claims against the source and the old logs while writing it, because that finds design errors before a coding session pays for them.
**Tip:** The JDK's `lib/src.zip` answers many AWT questions without a hardware run.
**Watch out:** Prompt 5c is a draft; running it before 5b has updated the **[5b]** lines would build on guesses.
**Cost:** Estimated $1.92; API 3m 59s, wall 11m 20s; 269 lines added, 0 removed; claude-opus-5-6 $1.89 (1.4m cache read, 132.6k cache write, 27.3k output) (computed from the transcript); prompt cache 91% of input from cache; subagents: none; plan limits 5h 22%, 7d 16% (status line); as of 16:19. Model: Opus 5.6. Subagents: no.
**Open questions / TODO:** Approve the §5.2 change with the 5a plan. Is a Windows 11 touch machine available for the Windows spike? Tier 1 probably cannot tell a finger from a mouse (JDK source; not verified on hardware), so finger drags on XWayland probably wait for Tier 2. Does listening on the Java window itself stop the mouse events (U1, 5b)?
**Sources:** phase3-prompt.md, phase4-prompt.md, DESIGN.md, DECISIONS.md, FOLLOWUPS.md, TEST_BASELINE.md (headings and part of the 4a section), TouchSupport.java, TouchSource.java, RealMouse.java, TouchArchitectureTest.java, Map.java, Prefs.java, JDK 21 source, touch-spike scripts and one Phase 1 log
