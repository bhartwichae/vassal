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

## 2026-12-29 · Run and confirm the pending TEST_BASELINE items (full suite, deploy, Clirr, IDE, CI) · Phase 1
**Prompt** (trimmed):
> I want to focus on baselining the current automated tests and run them and confirm the pending items in TEST_BASELINE.md
> let's fork and pull. I want to ensure the baseline is accurate.
**Outcome:** Full suite 938 tests, 0 failures, 3 skipped (reason not verified); SpotBugs baseline 55 bugs, does not fail the build. Local `mvn deploy` (scratch repo) runs the same tests. Offline Clirr passes with 3.8.0 cached in ~/.m2. FootprintTest and ApplyOnMoveRecursionTest pass in IntelliJ with the default JUnit template (-ea only). CI on my fork (PR from an empty commit on upstream main): 4 test jobs, 952 tests, 0 failures, headless. Windows x86_32 failed at "get tags", before any build (cause not verified). Committed docs/touch/TEST_BASELINE.md as c9ccde9a1. Only DragSource.isDragImageSupported() headless remains unverified.
**Surprises:** My first command's tail -40 showed only SpotBugs lines, not test results. The gh token (PAT) could not fork, push or open a PR, so I did those in the browser/terminal. The journal docx is committed on touch-support, so I pushed a clean empty-commit branch instead. A PR opened before Actions was enabled never ran; close and reopen fixed it. CI runs 952 vs 938 local because upstream main is newer.
**Lesson:** Check the test summary line (Tests run:) separately from tool noise; filtered output can hide the result you need.
**Tip:** Gear icon on a GitHub Actions run, then "Download log archive", lets the agent grep logs locally instead of pasting them.
**Watch out:** Never push touch-support to a public fork while the journal docx and usage.csv are committed on it.
**Cost:** Session about $1.06, 4m 5s API, 3h 25m wall, 4% of session limit; claude-sonnet-5-5 plus small haiku use; subagents: no.
**Open questions / TODO:** Rebase touch-support on current upstream main. Untrack journal files or keep them private. Close the "CI check" PR and delete the ci-baseline-check branches (local and fork). Why 3 tests are skipped. Windows x86_32 tags failure (probably fork has no tags). Give the gh token fork/push/PR rights, or keep doing those by hand.
**Sources:** TEST_BASELINE.md, Makefile, .github/workflows/package.yml, vassal-app/pom.xml, test-full.log, CI log archive.

Next task: start with /clear.

## 2026-12-29 · Close out Phase 1 and prepare the Phase 2 design prompt · Phase 2
**Prompt** (verbatim, trimmed):
> I'm currently in phase 1, phase 2 is not documented in the docx journal ... I can't find a Design.md - that I believe will come in phase 2.
> write the DESIGN.md prompt and fix the CLAUDE.md pointer; also make sure that decisions denote which phases they come from
**Outcome:** DESIGN.md does not exist and never did; it is the Phase 2 deliverable. Added `docs/touch/prompts/design-prompt.md`, a Phases section and a corrected pointer in `CLAUDE.md`, and phase tags in `docs/touch/DECISIONS.md` (commit ca2df1352). Then added a Phase 4 step "characterisation tests for TEST_BASELINE gaps 1-4" to the prompt (commit fa33a6b22). No code, build or tests run. Journal files stayed uncommitted.
**Surprises:** I first said the spike conclusions were missing because my grep for "phase|design" found nothing. They were in DECISIONS.md (2026-12-12 entry, Linux only). The phase list was in journal section 1, not in the repo.
**Lesson:** Keep the phase list in the repo (now in CLAUDE.md), so sessions do not depend on the docx.
**Tip:** Grep for the topic (for example "spike", "Wayland"), not only the process word, when checking whether a conclusion is recorded.
**Watch out:** CLAUDE.md pointed at a file that did not exist, which would send each new session searching for it.
**Cost:** Estimated cost $0.4514, 32m wall, 5% of the session limit, 2% of the week (usage text provided); model Sonnet 5.5; subagents: no.
**Open questions / TODO:** Windows spike not run (hardware, yours). Linux unknowns 1, 2, 4, 5 in DECISIONS.md. Write characterisation tests for baseline gaps 1-4 at the start of Phase 4. Run Phase 2 from the design prompt. Commit the journal files.
**Sources:** CLAUDE.md, docs/touch/DECISIONS.md, docs/touch/TEST_BASELINE.md, ~/IdeaProjects/touch-spike/ (PROTOCOL.md, spike-prompt.md), journal section 1 (pasted)

Next task (Phase 2 design): start with `/clear`.

## 2026-12-29 · Validate the Phase 2 design prompt and fix it · Phase 2 (prep)
**Prompt** (verbatim, trimmed):
> validate the Phase 2 prompt from docs/touch/prompts/design-prompt.md. will this be thorough enough for my needs?
> yes, make fixes 1 to 4 in the prompt; then also confirm that I need to manually update the model prior to the prompt for phase 2 and also the plan mode? which model do you suggest? for the 300 line limit ... what is a reasonable limit that won't be restrictive, but also not too much?
**Outcome:** `docs/touch/prompts/design-prompt.md` edited, not committed. Cross-checked its cited sections against TEST_BASELINE.md (§3.1, §3.2 gaps 1-5) and DECISIONS.md ("Still unknown" list); they matched. Added: Phase 5 in the "no baseline tests" list, a line limit of 350 target and 450 maximum, a file:line self-check, a Wayland/WLToolkit "unavailable" behaviour, concrete ArchUnit rules and test location, how the opt-in setting reaches `integration`, mouse/pen coexistence, a "do not open raw spike logs" line, and an outline-first step for plan mode. No build or tests run (the prompt is not code).
**Surprises:** The first edit batch included one stray edit with a wrong old_text. It failed harmlessly and the real edits then succeeded. The 300-line limit was too tight for 10 required sections (my estimate of 30-45 lines each, not measured).
**Lesson:** Check a prompt's limits and gates against its own required sections before running it, or the agent drops detail silently.
**Tip:** A prompt file cannot switch the model or enter plan mode: run `/clear`, `/model`, then Shift+Tab (or `/plan`) before pasting.
**Watch out:** Plan mode must be exited (or its exit approved) before Claude can write DESIGN.md; the choice of Opus 5.5 for Phase 2 is my recommendation, not tested.
**Cost:** Estimated cost $0.2123, 12m 40s wall (42s API), 5% of the session limit, 2% of the week (usage text provided); model Sonnet 5.5 (small Haiku 5.5 use); subagents: no.
**Open questions / TODO:** Run Phase 2 on Opus 5.5 in plan mode and review the outline. Commit the prompt edits. Whether 450 lines is enough is not verified.
**Sources:** docs/touch/prompts/design-prompt.md, docs/touch/TEST_BASELINE.md, docs/touch/DECISIONS.md, docs/touch/CODEBASE_MAP.md (headings only)

Next task (Phase 2 design run): start with `/clear`.

## 2026-12-29 · Write the touch design doc (DESIGN.md), the approval gate · Phase 2
**Prompt** (verbatim, trimmed):
> Write docs/touch/DESIGN.md for touch support in VASSAL ... Plan mode: first show the outline (section headings with one line each) and wait for my approval before writing DESIGN.md.
> Keep it short and decision-oriented: tables and signatures over prose. Target 350 lines; 450 is the hard maximum.
**Outcome:** Plan mode produced the outline, and I approved it. The agent then wrote `docs/touch/DESIGN.md` (324 lines, 10 sections) and added six Phase 2 entries to `docs/touch/DECISIONS.md`. Commit `53e694985` on `touch-support`, not pushed. It checked every file:line it cited with sed/grep before writing. Docs only: nothing was built or tested.
**Surprises:** reading `PieceMover` showed a legacy, non-DnD drag path (`mouseReleased` -> `performDrop`). It became the fallback for touch drag. The agent changed the order in CLAUDE.md ("Windows adapter, then Linux") to Linux Tier 1 first, because there is no Windows evidence, and flagged that change for my approval instead of following the order without comment. It read the spike's 1.2 s long press as hold time, not a threshold, and lowered the default to 600 ms (feel on hardware not verified).
**Lesson:** a `pointerEmulated` flag on each touch point turned the "do not count events twice" risk into one simple rule: act only where the mouse stream lacks something.
**Tip:** ask for the outline in plan mode first. Approving it cost one step and fixed the structure before about 400 lines were written.
**Watch out:** the whole Tier 1 drag story depends on whether Swing DnD works with a finger in today's VASSAL (N1). That is a cheap hardware check to do before Phase 4.
**Cost:** Estimated cost $1.88; API time 6m 31s, wall time 44m 27s; 404 lines added; opus-5-5 $1.88, haiku-5-5 $0.0004; cache: 93% of input from cache, no misses; session 2% used, week 2% used. Model: Opus 5.5. Subagents: no.
**Open questions / TODO:** approve the 5 decisions in DESIGN.md (packages instead of modules, Linux before Windows, pointerEmulated, 600 ms long press, Tier 1 side effect for the mouse). Hardware: N1 (finger DnD in today's VASSAL), U1 (XI2 beside XToolkit, and whether it stops emulation), N2 (stopping a started drag when a second finger lands), and N5 (the Windows spike).
**Sources:** CLAUDE.md, docs/touch/DECISIONS.md, docs/touch/CODEBASE_MAP.md, docs/touch/TEST_BASELINE.md (§0, §3), ranged reads of PieceMover.java, Map.java, MenuDisplayer.java, StackExpander.java, Zoomer.java, Prefs.java, KeyBufferer.java, SwingUtils.java, PrivateMap.java.

## 2026-12-29 · After the design: Phase 3 prompt, DESIGN.md approval, first push to the fork · Phase 2
(Continues the entry above, from the same session.)
**Prompt** (verbatim, trimmed):
> guide me on how to best prompt to start phase 3; will this create an agent that will design, build & test the phase independently?
> yes, push touch-support to my fork
**Outcome:** the agent explained that a prompt runs in the normal session, not as a separate agent; how independent it can work depends on plan mode, the permission mode and a worktree. It drafted `docs/touch/prompts/phase3-prompt.md`, which has a precondition check, an exact scope, a definition of done (including a deliberate ArchUnit violation) and a rule to stop on design gaps. I approved DESIGN.md. Commits: `bb7ea5b5d` (journal inbox), `9b72b9bc4` (Phase 3 prompt), `79e027a7d` (DESIGN.md marked approved). The agent added the git remote `fork` for `bhartwichae/vassal`. Its push failed with a 403; I fixed the token and pushed myself. The agent then confirmed the fork's `touch-support` is at the same commit as my local branch, `79e027a7d`. Whether the push started CI on the fork: not verified.
**Surprises:** the clone had only `origin` = upstream `vassalengine/vassal`, so "push" would have gone upstream; the agent checked the remotes first and refused to push there. `gh` was logged in, but the fine-grained token had no write access to the fork; the agent recognised the `github_pat_` token and said which permissions to change.
**Lesson:** a "push" request needs a check of the remotes first: in a clone from upstream, `origin` is not my fork.
**Tip:** type `! git push -u fork touch-support` in the prompt to push yourself; the output lands in the conversation.
**Watch out:** a fine-grained GitHub token needs Contents write, and Workflows write if the branch changes `.github/workflows/`, or pushes fail with 403.
**Cost:** session totals so far: Estimated cost $2.90; API time 8m 45s, wall time 1h 8m 4s; 475 lines added; opus-5-5 $2.90, haiku-5-5 $0.0004; cache: 97% of input from cache, no misses; session 3% used, week 3% used. This part is about $1.02 (difference from the $1.88 in the entry above). Model: Opus 5.5. Subagents: no.
**Open questions / TODO:** share DESIGN.md with the VASSAL maintainers as a discussion before Phase 4, since it adds dependencies and the first VASSAL code change. Check whether a push to the fork starts CI.
**Sources:** docs/touch/prompts/design-prompt.md (first 15 lines), docs/touch/DESIGN.md (git diff only), git remote and gh output.

## 2026-12-30 · Gesture recognizer, api types, fake source and ArchUnit rules · Phase 3
**Prompt** (verbatim, trimmed):
> Implement Phase 3 of touch support in VASSAL ... If DESIGN.md is wrong, ambiguous or incomplete (for example a missing transition), stop on that point ... Do not silently change the design.
**Outcome:** Planned in plan mode. Asked 4 questions on gaps in the DESIGN.md §4 table (timer firing late, what Pan/Pinch BEGIN carry and who wins a tie, double-tap rules, CANCEL target state) and took every recommended answer. Worktree `/home/hardwarebob/git/vassal-touch-phase3`, branch `touch-phase3`, 5 commits: 194bfb846 (DECISIONS entry), 017d554be (api), 53d44762c (recognizer), 0562b8b50 (FakeTouchSource + GestureRecognizerTest), 08e2b6e18 (ArchUnit 1.5.1 + TouchArchitectureTest). Tests: 66 recognizer tests (including 2000 random sequences) and 8 ArchUnit rules pass. Checkstyle and PMD report 0 violations. The deliberate `java.awt.Point` violation failed rule 2, and I reverted it. The human ran the full `./mvnw test`: build success. Not merged into touch-support, not pushed.
**Surprises:** My own decision text contradicted itself: "fire overdue deadlines <= t" against "second tap <= deadline". The fix: a tap exactly at the deadline is late, recorded in the same entry. I added a helper to TouchEvent that §3 does not list, and caught it before the commit. PMD's `check` runs in `verify`, not `compile`, so "compile with PMD on" needed an explicit `pmd:check`. Two risks I expected did not happen: ArchUnit's JUnit 5 engine works with JUnit 6.1.3, and Java records did not trip rule 1. The human could not find the files because the work was in the new worktree folder, not the main one.
**Lesson:** Asking about every design gap in one question round at the start was cheaper than stopping halfway, and it kept the "stop and tell me" rule.
**Tip:** `./mvnw -pl vassal-app validate checkstyle:check pmd:check` shows "0 Checkstyle violations" and BUILD SUCCESS, which `-q` hides.
**Watch out:** A per-task worktree is a separate folder; open it in IntelliJ or fast-forward the base branch, or the work looks missing.
**Cost:** Estimated $3.26; API 10m 45s, wall 37m 43s; 2059 lines added, 14 removed; claude-opus-5-5 $3.26 (4.0m cache read, 118.9k cache write, 75.0k output), claude-haiku-5-5 $0.0004; prompt cache 97% of input. Model Opus 5.5; subagents: no.
**Open questions / TODO:** Phase 4: should a helper own the Swing timer that re-reads `nextDeadline()`? The first Linux adapter marks every point as `pointerEmulated` true; does integration then act only on long press and double tap (§6)? N1 (dragging a piece with a finger in today's VASSAL) still needs hardware. Merge `touch-phase3` into touch-support and remove the worktree.
**Sources:** CLAUDE.md, docs/touch/DESIGN.md (§2, §3, §4, §8, §10), docs/touch/DECISIONS.md (Phase 2 entries), Zoomer.java header, FallbackImageTypeConverterTest.java (test style), vassal-app/pom.xml, src/test/resources/pmd.xml.

Next task: start with `/clear`.

## 2026-12-30 · Reviewer-agent review of touch-phase3 and fixing its findings · Phase 3
**Prompt** (verbatim, trimmed):
> Use the reviewer agent to review touch-phase3 against touch-support.
> lets review the other five items to fix
**Outcome:** Two reviewer runs (read-only subagent), followed by three fix commits on `touch-phase3` in the worktree `/home/hardwarebob/git/vassal-touch-phase3`. `7a6159153`: a finger lifted beyond the tap slop is handled as a last MOVE (gives a Drag, or a cancelled long press, instead of a Tap); FakeTouchSource can set pointerEmulated and position on MOVE/UP. `b441e83a2`: TouchArchitectureRulesCanFailTest plus test-only fixtures proving rules 1-7 can fail; reflection ban in rule 2; deadlines compared by subtraction and capped at 1 h; boundary tests; ArchUnit version moved to its own Phase 3 DECISIONS entry. `c9555575c`: all of onEvent in try/finally so a throwing handler cannot leave the recognizer inconsistent; wider reflection ban. Tested: only GestureRecognizerTest and the TouchArchitecture tests (81 + 7 + 8 pass). I checked that the new robustness tests fail on the old code by temporarily restoring it. Not run: full `./mvnw test`. Not verified: the fixes after `b441e83a2` have had no third review.
**Surprises:** The `-Dtest=A+B` syntax I gave the reviewer does not work in Surefire; a comma does. My first throwing-handler fix (finally around the UP only) was incomplete; the second review found two paths that still left a finger down or a gesture open. My first "rules can fail" helper could pass on ArchUnit's "checked no classes" error; the rule 7 control test exposed it.
**Lesson:** A fresh-context reviewer after each fix round catches gaps in the fixes themselves, not only in the original code.
**Tip:** To prove a new test exercises a fix, restore the old file with `git show HEAD:<path> > <path>`, run only that test class, then put the new file back.
**Watch out:** Each "fix" round edited the approved DESIGN.md (§4 row, §2 rule 2), so the gate document changes without an explicit sign-off unless I review those lines.
**Cost:** Estimated $4.61 (session); API 12m 47s, wall 1h 11m 46s; opus-5-5 $4.61, haiku-5-5 $0.0022; model Opus 5.5; subagents: yes, reviewer (2 runs, 9% of 24 h usage).
**Open questions / TODO:** Sign off the DESIGN.md edits (§4 UP-beyond-slop row, §2 rule 2 reflection ban). Run a third review of `c9555575c` in a fresh session. Run the full `./mvnw test` myself before merging into touch-support. Rule 8 (JNA) has no failing fixture until JNA is on the classpath.
**Sources:** CLAUDE.md, docs/touch/DESIGN.md, docs/touch/DECISIONS.md, GestureRecognizer.java, GestureConfig.java, FakeTouchSource.java, GestureRecognizerTest.java, TouchArchitectureTest.java, two reviewer reports.

Next task: start with `/clear`.

## 2026-12-30 · Phase 3 review loop: three reviewer passes, fixes, and steering for the loop itself · Phase 3
**Prompt** (verbatim, trimmed):
> before you do this, confirm how you can try to catch more of these fix items revealed in the reviews. Is that worthwhile/possible or is this fix and review cycle the most efficient and effective way forward?
> does the new approach mean we should reduce the current long ban list? I want to ensure the code is as clean as possible
**Outcome:** reviewer agent ran 3 times on touch-phase3 (worktree vassal-touch-phase3). Fixes: CANCEL after state change on second DOWN (a2e4a66bc); pan/pinch END tests (aa5665b93); rule 2 narrowed, then extended, then trimmed by a threat model, plus rule 9 integration-names-no-platform (d092d0e75, 664413655, 0e720e7ef); all state set before every emit, incl. Pan BEGIN/UPDATE and FakeTouchSource.stop (cf891cf0f). Steering: CLAUDE.md pre-commit self-check, stopping rule, severities (157ac4ba5, 019896ec6); reviewer.md reads Workflow (55fbf6071). Final narrow run: 105 touch tests pass; each new bug test failed on the old code first. Not run: full ./mvnw test, PMD separately. Not pushed, not merged; review of cf891cf0f..019896ec6 not yet done.
**Surprises:** most findings were mine to catch: instance-only fixes (review 4 found Pan BEGIN after I claimed a full sweep; my re-sweep then found Pan UPDATE), and an ever-growing JDK ban list, since "list the ways around it" had no threat model. Reviewer's own steering read only Architecture/Conventions, so new checklist reached it only via the prompt. DESIGN.md layer table had silently gone stale (said java.base).
**Lesson:** a review loop needs an exit criterion (threat model + severity definitions + accepted-residuals list), or every pass finds one more route and blocks the merge.
**Tip:** ask for "fix the class, not the instance" and have the commit message name every site checked; it turns a sweep into something a reviewer can verify.
**Watch out:** reviewer subagents were 16% of usage per /usage ("check which model reviewer subagents use"); prefer delta reviews over full passes.
**Cost:** $5.67 est. session; 18m 10s API / 53m wall; 18% of session limit, 6% of week; model Opus 5.5 (Haiku 5.5 $0.0035); subagents: yes, reviewer x3 (2nd and 3rd review, then a full pass).
**Open questions / TODO:** delta review of cf891cf0f..019896ec6 in a fresh session (tests whether updated reviewer.md works unprompted); confirm reviewer subagent model; merge touch-phase3 into touch-support; follow-ups from residuals (rule 5 direct-package gap, service files/string class names) to FOLLOWUPS.md (not verified to exist).
**Sources:** CLAUDE.md, .claude/agents/reviewer.md, docs/touch/DESIGN.md, docs/touch/DECISIONS.md, GestureRecognizer.java, GestureRecognizerTest.java, TouchArchitectureTest.java, TouchArchitectureRulesCanFailTest.java, GestureFixtures.java, FakeTouchSource.java

## 2026-12-30 · Reviewer agent on the last three Phase 3 commits, then docs fixes · Phase 3
**Prompt** (verbatim, trimmed):
> run the reviewer agent on the last three commits
> approved, fix the cancelActive wording
**Outcome:** Reviewer on cf891cf0f..019896ec6: 2 should-fix, 3 nits, code passed; its run of GestureRecognizerTest (88), TouchArchitectureTest (9) and TouchArchitectureRulesCanFailTest (8) was green (I did not rerun them). Fixed the false "every emit site sets all state first" claim in DECISIONS.md, which now states the cancelActive / onEvent-finally precondition (70a9a33f5). Nits recorded in new docs/touch/FOLLOWUPS.md (e7881c403); CLAUDE.md review-loop line now points to it (ac9c2e922). Docs only, so no build run. All on touch-phase3, worktree ~/git/vassal-touch-phase3.
**Surprises:** The reviewer flagged DESIGN.md's "the human accepted these amendments" as possibly false; it was true, which only I could confirm. CLAUDE.md mentioned a "follow-up list" that did not exist.
**Lesson:** A blanket guarantee ("every site does X") invites a should-fix; write the exception and its precondition into the claim.
**Tip:** Give the reviewer a commit range plus the CLAUDE.md self-check items to check, and ask for severity and a verdict, so its report maps straight onto the merge rule.
**Watch out:** The reviewer subagent was 16% of the last 24h of usage; check which model it runs on (not verified).
**Cost:** $1.00 estimated, 9m 24s wall, 2m 46s API; 18% of the session limit and 6% of the week (2x promo). Model: claude-opus-5-5 (plus a little claude-haiku-5-5). Subagents: yes, reviewer.
**Open questions / TODO:** The 3 nits in FOLLOWUPS.md; merge touch-phase3 into touch-support once you are ready.
**Sources:** CLAUDE.md, docs/touch/DECISIONS.md, the reviewer's report.

## 2026-12-30 · Merge Phase 3, sync fork with upstream, set touch-support as integration branch · Phase 3 (wrap-up)
**Prompt** (verbatim, trimmed):
> merge touch-phase3 into main
> check out touch-support in the main folder and then mirror my forks main to mirror upstream via the force push. before proceeding, confirm this won't lose any of my changes, such as uncommitted updates etc....
**Outcome:** touch-phase3 fast-forwarded into main; push to fork rejected (fork/main had 163 upstream commits). Merged fork/main (fc8d2c9dc) and the 2 journal commits from touch-support (e690fd623), no conflicts. Touch tests passed: GestureRecognizerTest 88, TouchArchitectureTest 9, TouchArchitectureRulesCanFailTest 8; 58 SpotBugs [ERROR] lines, none in VASSAL.touch, build exit 0. Full ./mvnw test not run. Then: touch-support recreated at e690fd623 and pushed; main folder now on touch-support; local and fork main reset to upstream 0cc6f72d2 (force-with-lease). Local branch touch-phase3 deleted.
**Surprises:** fork/main tracks upstream, so "merge into main" was the wrong model for a fork; the agent first offered to delete fork/touch-support as tidy-up, the user pushed back and the integration-branch setup came out of that.
**Lesson:** In a fork meant for an upstream PR, keep main as a pure upstream mirror and do feature work on an integration branch.
**Tip:** git push --force-with-lease=main:<expected-sha> refuses the force push if the remote moved since you checked.
**Watch out:** "Cleanup" suggestions (deleting remote branches) can contradict your workflow; ask what the branch is for first.
**Cost:** /usage showed session 18% of the 5h window, week 6% (the "Session" block read $0.0000 / 0 tokens, not verified as this session); model Opus 5.5; subagents: none this session (reviewer 16% in last 24h is from other sessions).
**Open questions / TODO:** run full ./mvnw test after the upstream merge (not verified); decide whether to keep fork branch ci-baseline-check.
**Sources:** CLAUDE.md, git log/rev-list output, surefire reports for VASSAL.touch tests.
