# Phase 3: gesture recognizer and fake TouchSource (main-session prompt)

Run this in a fresh session started in `~/git/vassal` (`/clear` first), so that CLAUDE.md is loaded. Use the main session, not a
subagent: it writes code and runs Maven. Start in plan mode (`/plan`) and review the class and test list before any code is written.
After you approve the plan, accept-edits mode (Shift+Tab) cuts down permission prompts.
**Precondition:** DESIGN.md is approved by the human (its Status line says "approved"). If it still says "draft", stop.
Output: the `VASSAL.touch.api` and `VASSAL.touch.gesture` packages, their tests, `FakeTouchSource`, `TouchArchitectureTest`,
and the ArchUnit test dependency. Commits on a Phase 3 branch in a git worktree.

---

## Prompt

Implement Phase 3 of touch support in VASSAL (repository `/home/hardwarebob/git/vassal`), as specified in `docs/touch/DESIGN.md`.

**Read first, and treat as established (do not re-explore):**
1. `CLAUDE.md`: Architecture hard rules, Conventions, Build and test, Workflow.
2. `docs/touch/DESIGN.md` §2 (layers and ArchUnit rules), §3 (api types), §4 (recognizer and thresholds), §10 (Phase 3 row).
   Check that its Status line says approved. If it does not, stop and tell me.
3. The `(Phase 2)` entries in `docs/touch/DECISIONS.md`, dated 2026-12-29.
Read VASSAL source only to copy conventions: the LGPL header from `vassal-app/src/main/java/VASSAL/build/module/map/Zoomer.java:1-12`,
and the JUnit 5 and Mockito style from one existing test. Do not explore the map, drag or zoom code: Phase 3 does not touch it.

**Work in a new git worktree** on a branch `touch-phase3`, created from `touch-support`.

**Scope (exactly this):**
- `vassal-app/src/main/java/VASSAL/touch/api/`: `TouchPoint`, `TouchEvent`, `Gesture` (a sealed interface with nested records),
  `GestureHandler`, `TouchSource` (with `Reason` and `Availability`), with the signatures in DESIGN.md §3.
  The compact constructors validate their arguments and copy lists.
- `vassal-app/src/main/java/VASSAL/touch/gesture/`: `GestureRecognizer`, `GestureConfig` (with `defaults()`),
  and the state table of DESIGN.md §4. It reads no clock and starts no thread.
- `vassal-app/src/test/java/VASSAL/touch/api/FakeTouchSource.java`: implements `TouchSource`, with a script builder for
  timed DOWN/MOVE/UP/CANCEL events, as in DESIGN.md §4.
- `vassal-app/src/test/java/VASSAL/touch/gesture/GestureRecognizerTest.java`: one test per row of the §4 state table. Also cover:
  - a second finger in Down, Dragging and LongPressed;
  - a third finger ignored;
  - the last finger not starting a drag after Multi;
  - CANCEL and `reset()` in every state;
  - Tap then DoubleTap ordering;
  - a far second tap that is not a double tap;
  - the pan or pinch decision and lock;
  - `nextDeadline()` values.
  Add property checks: no event sequence throws, and every BEGIN ends in END or CANCEL.
- `vassal-app/src/test/java/VASSAL/touch/TouchArchitectureTest.java`: rules 1 to 8 from DESIGN.md §2, one ArchUnit rule per line,
  each with a `because(...)` text that points to DESIGN.md §2. Rules about packages that do not exist yet must not fail for being
  empty (use `allowEmptyShould(true)` where needed), so they protect Phases 4 and 5.
- `vassal-app/pom.xml`: add `com.tngtech.archunit:archunit-junit5`, test scope, with its version. Update the DECISIONS.md entry
  "ArchUnit as a test dependency" with the version chosen.

**Do not:** create `platform` or `integration` code; edit any other existing VASSAL file; add any other dependency; change a
threshold default or a state transition without a new DECISIONS.md entry.
If DESIGN.md is wrong, ambiguous or incomplete (for example a missing transition), stop on that point. Write a DECISIONS.md
entry headed `## <date>: <title> (Phase 3)` with `**Phase:** 3` and `**Depends on:**`, and tell me before you go on.
Do not silently change the design.

**Conventions:** Java 17; LGPL header; tabs are a Checkstyle error; follow the existing indentation; Javadoc on every public type
and method in `api`. User-facing text does not exist in this phase.

**Build and test (narrowest first, output to a scratch file, grep for `FAIL|ERROR|BUILD`):**
1. `./mvnw test -pl vassal-app -q -Dcheckstyle.skip=true -Dspotbugs.skip=true -Dclirr.skip=true -Dtest='GestureRecognizerTest,TouchArchitectureTest'`
2. `./mvnw -q -pl vassal-app compile` with Checkstyle and PMD on.
3. Do not run the full suite yourself. At the end, ask me to run `./mvnw test` in my terminal and paste only the failures.

**Definition of done:**
- Both test classes pass.
- Checkstyle and PMD pass.
- `TouchArchitectureTest` fails when a deliberate violation is added, for example a `java.awt` import in `gesture`. Show the failing message, then remove the violation (do not commit it).
- Small commits: api, recognizer, tests, ArchUnit. End every commit message with the attribution line from the system reminder.

**Finish with** (15 lines or fewer): files changed, test counts, the command I should run for the full suite, any new DECISIONS
entries, and open questions for Phase 4.
