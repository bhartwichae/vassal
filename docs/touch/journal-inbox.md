# Journal inbox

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
