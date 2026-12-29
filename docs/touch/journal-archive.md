# Journal archive

## 2026-12-13 · Regression-test baseline, doc corrections, and a /journal command · Phase 1
**Prompt** (verbatim, trimmed):
> Run the Explore agent with docs/touch/prompts/test-baseline-prompt.md and save its report to docs/touch/TEST_BASELINE.md
> I have created a journal ... advise how I should structure the prompts as a task I can run after each session, to document key findings.
**Outcome:** Explore agent audited the tests (read-only) and its report was saved as `docs/touch/TEST_BASELINE.md`. `CODEBASE_MAP.md` sections 4 and 8 were corrected. Both were committed as `196b532db`. Created `.claude/commands/journal.md`, committed as `06a2a51ab`. `docs/touch/journal.md` was left uncommitted. Tested: I ran FootprintTest, ReportStateTest and MapWidgetTest (15 tests, 0 failures), normally and with `DISPLAY=` empty. Not tested: whether `setUpView()` works headless (not verified).
**Surprises:** CODEBASE_MAP §8 said a real `Map` cannot be built headless. The agent found `new Map()` works, and the test run confirmed it. Zoom is also not strictly discrete (`setZoomFactor` stores a custom factor). The `-q` test run printed only logback noise, which looked like a failure but was a silent success; the surefire reports proved it.
**Lesson:** A map doc written from reading can be wrong; verify its test claims by running the narrowest test, then correct the doc.
**Tip:** `-q` Maven prints nothing on success, so check `vassal-app/target/surefire-reports/*.txt` for "Tests run" instead of reading the console.
**Watch out:** Almost no tests cover the mouse input path (Map dispatch, KeyBufferer, MenuDisplayer, PieceMover mouse path), so refactoring before adding characterisation tests is risky.
**Cost:** $1.88 estimated; 7m 54s API time, 4h 55m wall; 301 lines added, 2 removed; sonnet-5-5 66.3k output, 5.4m cache read ($1.88); haiku-5-5 $0.0021; 96% of input from cache. Model: Sonnet 5.5. Subagent: yes, one Explore agent for the baseline.
**Open questions / TODO:** Write the headless Map dispatch characterisation test first. Decide on xvfb in CI for DnD tests. Verify `setUpView()` headless. Cut a seam for the Zoomer wheel lambda.
**Sources:** docs/touch/prompts/test-baseline-prompt.md, TEST_BASELINE.md, CODEBASE_MAP.md, journal.md, Agent Coding (journal).docx, vassal-app/target/surefire-reports

Next task: start with `/clear`.

## 2026-12-13 · Map how input reaches game behavior and record verified build rules · Phase: not verified (section 1 not available to me)
**Prompt** (verbatim, trimmed):
> Read explorer-prompt.md. Use the Explore subagent at medium thoroughness to answer its nine questions. Give the subagent the full question list and the output format, and tell it that it is read-only, so it should return the finished CODEBASE_MAP content as its report rather than writing a file. When it reports back, you write that content to docs/touch/CODEBASE_MAP.md, then update the "Build and test" section of CLAUDE.md with the verified commands from question 9.
**Outcome:** Created `docs/touch/CODEBASE_MAP.md` (nine sections, integration points, unknowns) and rewrote "Build and test" in `CLAUDE.md`. The subagent used 16 tool calls in about 96 s. No commits. No build or test was run, so every command is read from pom.xml, Makefile and the developer's guide, not verified by execution.
**Surprises:** CLAUDE.md guessed `mvn -q -DskipTests package`; the files show Checkstyle and PMD fail the build, so the guide's explicit skip-flag form is safer. Piece dragging uses Swing drag-and-drop, which a native touch drag will not trigger. No ArchUnit dependency exists yet. The Grep tool was unavailable, so I did not search myself.
**Lesson:** Delegating a wide read-only sweep to Explore and writing its report to a doc myself kept the main context small.
**Tip:** Ask the subagent to return the finished file content as its report, then write it yourself.
**Watch out:** Treat the map's "not found" items (empty-map popup, piece double-click) as unconfirmed, not as absent.
**Cost:** $0.60 estimated, API time 2m 57s, wall 4h 58m; sonnet-5-5 ($0.60) plus haiku-5-5 ($0.0008); subagents: yes, Explore (token usage 61.9k).
**Open questions / TODO:** Locate the empty-map popup and the piece double-click handler; check `PrivateMap.View`; confirm the build and test commands by running them; add ArchUnit with a DECISIONS.md entry; test touch-to-mouse emulation and drag-and-drop on real hardware.
**Sources:** explorer-prompt.md, CLAUDE.md, docs/touch/CODEBASE_MAP.md, pom.xml, Makefile, developers-guide.adoc (all via the subagent).

Next task: start with `/clear`.

## 2026-12-12 · Touch spike analysis (XToolkit + WLToolkit), test-baseline prompt, repo tidy-up · Phase 1
**Prompt** (verbatim, trimmed):
> Compare the Java logs against the libinput/xinput captures per cell of the results table. … Write the answer to DECISIONS.md in the VASSAL repo as one entry.
> as part of phase 1 - I want to confirm automated regression testing in the current system … create me a prompt for an explore agent
**Outcome:** Analysed 4 XToolkit configurations and 2 WLToolkit (JBR 25.0.4.1) configurations from logs. Result: Java gets single-finger mouse emulation only (no clickCount=2, no popup trigger, no wheel); XI2 shows real multi-touch on Xorg and XWayland; coordinates correct at 150%; WLToolkit delivered zero touch events (no `wl_touch` in `libawt_wlawt.so`). Written to docs/touch/DECISIONS.md (moved there from repo root; root version was in commit 5b3f8167c). Wrote docs/touch/prompts/test-baseline-prompt.md, created ~/.claude/CLAUDE.md, extended Token discipline in CLAUDE.md, created branch `touch-support`. Moves staged, not committed. No builds or tests run.
**Surprises:** The PROTOCOL.md results table was empty, so all cells were rebuilt from raw logs. The session ran from touch-spike, so the VASSAL CLAUDE.md was never loaded and DECISIONS.md first landed at the repo root instead of docs/touch/. Nothing was drawn under WLToolkit because JBR has no touch handling at all.
**Lesson:** Start each session in the folder whose CLAUDE.md and docs govern the work; otherwise the agent ignores your conventions.
**Tip:** Run long builds/tests in your own terminal and paste only the failures; `/clear` between tasks.
**Watch out:** The ~150 ms Xorg press delay may be caused by the root-window xinput capture itself (not verified).
**Cost:** $3.37 estimated, 5m 6s API, 9h 17m wall; claude-opus-5-5 (2.8k in, 23.7k out, 4.2m cache read, 254.8k cache write); subagents: no.
**Open questions / TODO:** Re-run Xorg steps 1 and 3 without capture-x11.sh; test -Dsun.java2d.uiScale on 150% sessions; does an XI2 touch selection coexist with XToolkit; track JBR wl_touch support; commit the staged moves and CLAUDE.md; run the test-baseline Explore prompt from ~/git/vassal.
**Sources:** touch-spike logs/, PROTOCOL.md, spike-prompt.md, TouchSpike.java, run-step.sh, JBR libawt_wlawt.so, ~/git/vassal CLAUDE.md, docs/touch/CODEBASE_MAP.md, docs/touch/DECISIONS.md.

Next task: start with `/clear` (new session in ~/git/vassal).

## 2026-12-12 · Compare touch-spike Java logs vs libinput/xinput captures, write DECISIONS.md · Phase not verified (journal section 1 not read)
**Prompt** (trimmed):
> Compare the Java logs (touch-spike-logs.tgz) against the libinput/xinput captures per cell of the results table. Answer only: which gestures Java delivers; is multi-touch visible; are coordinates correct under 150%; XToolkit or WLToolkit; recommendation per session type and what remains unknown. Write it to DECISIONS.md in the VASSAL repo as one entry.
**Outcome:** Extracted the tgz and counted events per step and config (Java, libinput, XI2) with two small scripts. Wrote /home/hardwarebob/git/vassal/DECISIONS.md and committed it as 5b3f8167c with a repo-local git identity. Findings: XToolkit gets first-finger mouse emulation only, no clickCount 2, no right-click, no wheel. XI2 sees multi-touch on Xorg and XWayland. Coordinates are correct at 150% (within 2 px). WLToolkit gets no touch at all; the JBR library has no wl_touch symbol (checked with strings). Not tested: the adapter itself, XI2 coexisting with XToolkit, HiDPI via uiScale, other hardware.
**Surprises:** DECISIONS-original.md already existed untracked in the repo with the same entry. I re-derived the numbers, found them matching, and copied it with one edit. log2/ held an older "wl" run that was really XToolkit (mislabelled), so it is not evidence for WLToolkit. Commit failed first: no git email configured.
**Lesson:** Check the target repo for an existing draft before analysing, and check that a log's toolkit line matches its label.
**Tip:** `git config user.email` without --global sets the identity for one repo only.
**Watch out:** Sessions left open overnight show 9h of wall time; only 2m 59s was API time.
**Cost:** Estimated $1.25, 2m 59s API, 0 lines changed per the /usage text; model sonnet-5-5 (plus a little haiku-5-5); subagents: no.
**Open questions / TODO:** XI2 touch selection alongside XToolkit; is the ~100-150 ms Xorg emulation delay real or from the root-window capture; JBR wl_touch timeline; uiScale effect on input; GNOME 3/4-finger swipes; KDE and other hardware. DECISIONS-original.md is still untracked: keep or delete.
**Sources:** touch-spike-logs.tgz, PROTOCOL.md, TouchSpike.java, run-step.sh, DECISIONS-original.md, JBR libawt_wlawt.so.
Next task: start with /clear.

## 2026-12-13 · Linux touch input spike: Swing event logger, capture scripts, test protocol · Phase not verified
**Prompt** (verbatim, trimmed):
> Read spike-prompt.md. Do only the section titled "Task for the agent". Ignore the analysis prompt at the bottom; that is for later.
**Outcome:** Created in ~/IdeaProjects/touch-spike/ (not a git repo, no commits): TouchSpike.java (logs Mouse/MouseMotion/MouseWheel events and every AWT event with nanoTime and epoch timestamps, prints the environment, scale and toolkit at startup, draws dots on a labelled grid), capture-libinput.sh (auto-detects the touchscreen), capture-x11.sh, run-step.sh (an addition: runs both captures and the Java logger for one step, closing the window stops all three), PROTOCOL.md (7 gestures x 4 configurations, 28-row results table). Tested: compiles with javac --release 17 on JDK 21.0.2; bash -n passes on the scripts; each capture script ran for 2 s and wrote its file. Not tested: the Java window was never opened, run-step.sh was never run, no touch gestures were captured.
**Surprises:** No sudo or apt needed: libinput-tools and xinput were already installed and the user was already in the input group. No CLAUDE.md was found in the VASSAL checkouts searched, so no repo conventions were applied. The machine has JDK 21, not 17, so the build uses --release 17. run-step.sh was edited outside the session afterwards (JAVA/JAVA_OPTS for a WLToolkit run).
**Lesson:** Check the machine first (tool versions, group membership, `libinput list-devices`); it settled the sudo and device questions before any script was written.
**Tip:** `libinput list-devices` names the touchscreen and its /dev/input node (here "Wacom HID 53FC Finger", event8).
**Watch out:** The spike only says something once the human runs the protocol; nothing in it has run against real touch input yet.
**Cost:** $0.66 estimated (API 2m 24s, wall 17h 22m; 310 lines added); claude-opus-5-5 (claude-haiku-5-5 $0.0001); subagents: no.
**Open questions / TODO:** Run PROTOCOL.md in all 4 configurations; check whether 150% scaling is offered on Xorg; optional WLToolkit run if a JetBrains Runtime is available; then run the analysis prompt in a fresh session and write the result to DECISIONS.md.
**Sources:** ~/IdeaProjects/touch-spike/spike-prompt.md, libinput list-devices, xinput list output.

## 2026-12-13 · Verify the "Unverified items" in TEST_BASELINE.md · Phase 1
**Prompt** (verbatim, trimmed):
> help me verify the items within "unverified items" in TEST_BASELINE.md that are still not verified
> yes, write the throwaway setUpView test and read the report yourself
**Outcome:** Four items settled by reading code (module build order, `PrivateMap.View`, `CounterDetailViewer` `Visitor`, the two Movement/ApplyOnMove tests). `setUpView()` and `centerAt` confirmed to work headless by running a throwaway test (since deleted; not committed). `TEST_BASELINE.md` and `CODEBASE_MAP.md` §8 updated and committed as `daea9bf70`. Not verified: `scrollAtEdge` (NPE at `Map.java:2263`, a pref missing in my test setup), tests passing on CI, tests running inside `mvn deploy`, Clirr network need, IDE run without the Mockito `-javaagent`.
**Surprises:** My earlier claim that `setUpView` throws `HeadlessException` was wrong; `new Map()` already calls it. The throwing call is `Map.addTo` (`DragSource`, `Map.java:979`). With `-q`, a passing run prints only logback INFO/WARN lines, so the surefire report was the proof.
**Lesson:** Check a doubtful claim by running a tiny test before writing it into the docs.
**Tip:** With `-q`, read `vassal-app/target/surefire-reports/*.txt` for `Tests run:`; or drop `-q` and grep `Tests run:`.
**Watch out:** Forking the repo to get CI publishes the branch, identity and journal files, and `package.yml` runs heavy installer jobs.
**Cost:** $0.55 estimated (API 2m 4s, wall 1h 4m 58s, 0 code lines changed by the tool's count); claude-sonnet-5-5 ($0.55), claude-haiku-5-5 ($0.0002); subagents: no.
**Open questions / TODO:** Next prompt to run: "Go with option A, show me the CI log steps" (read upstream CI logs at github.com/vassalengine/vassal/actions, no fork). Then settle the two CI items and Clirr. Register the scroll pref and test `scrollAtEdge`. `gh` is not installed. Journal files are still uncommitted.
**Sources:** docs/touch/TEST_BASELINE.md, docs/touch/CODEBASE_MAP.md, Map.java, PrivateMap.java, Builder.java, CounterDetailViewer.java, .github/workflows/package.yml.

Next task: start with `/clear`.
