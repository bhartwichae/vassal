# Test-writer calibration on the Phase 3 recognizer (main-session prompt)

Run this in a fresh session started in `~/git/vassal` (`/clear` first), so that CLAUDE.md is loaded. Use the main session: it calls
the `test-writer` subagent, reconciles its output and runs Maven. Run it before Phase 4b (it does not touch what 4a tests, so before
or after 4a is fine). Plan mode is not needed; accept-edits mode (Shift+Tab) cuts down permission prompts.
**Precondition:** `.claude/agents/test-writer.md` exists, and DECISIONS.md has the entry "Architect, Implementer and Test writer
from Phase 4".
Output: a reconciliation entry in DECISIONS.md, spec gaps written down, kept spec tests moved into `GestureRecognizerTest`, and
`test-writer.md` steering fixes. Commits on a branch in a git worktree.

---

## Prompt

Calibrate the `test-writer` subagent on code we already trust: the Phase 3 gesture recognizer (repository `/home/hardwarebob/git/vassal`).
The goals, in order:
1. Find **spec gaps**: behaviour that DESIGN.md §4 and the Phase 3 DECISIONS entries do not decide, so only the code decides it.
   Phase 4b's bridge relies on this behaviour.
2. Find **test gaps**: spec rows that the existing `GestureRecognizerTest` and `GestureReplayTest` do not test.
3. Learn whether the agent's steering (`.claude/agents/test-writer.md`) and the Sonnet model are good enough for Phase 4b.
The existing tests are not under suspicion: they passed four reviews. Do not rewrite them.

**Read first, and treat as established (do not re-explore):**
1. `CLAUDE.md`: Workflow (roles, self-check, review loop).
2. `.claude/agents/test-writer.md`.
3. `docs/touch/DECISIONS.md`: "Architect, Implementer and Test writer from Phase 4" and its **Open** line.
Do not read `GestureRecognizer.java` or the existing tests before the subagent has reported: you would steer its prompt with what
you saw.

**Work in a new git worktree** at `~/git/vassal-touch-calibration` on a branch `touch-calibration`, created from `touch-support`.
Say the worktree path at the start and in the final report.

**Step 1: run the subagent.** Call the `test-writer` agent with `model: "sonnet"` and a self-contained prompt that gives:
- the worktree path;
- the spec: DESIGN.md §3 (`Gesture`, `TouchEvent`, `TouchPoint`) and §4 (all of it), and every DECISIONS.md entry headed `(Phase 3)`
  that is about the recognizer, the api types or `FakeTouchSource` (not the ArchUnit, threat-model or agent-role entries);
- the classes under test: `vassal-app/src/main/java/VASSAL/touch/gesture/GestureRecognizer.java` and `GestureConfig.java`. Say
  plainly that these are **finished code, not stubs**: the agent reads only their public declarations (grep), never the method
  bodies, and that rule is the only thing keeping the test independent;
- the harness: `vassal-app/src/test/java/VASSAL/touch/api/FakeTouchSource.java` (the script builder) and its Javadoc;
- what it must **not** read: `GestureRecognizerTest.java`, `GestureReplayTest.java`, the `archfixture` packages, and anything in
  `docs/touch/` other than DESIGN.md and DECISIONS.md;
- the output: one class, `vassal-app/src/test/java/VASSAL/touch/gesture/GestureRecognizerSpecTest.java`, one test per §4 table row,
  threshold and stated property, each citing its source;
- that against finished code, "every test fails against the stubs" does not apply. Instead it runs the class once and reports each
  failing test with its spec source. It must not change a test to make it pass.
Record the agent's reported tokens and duration. Do not answer its spec-gap questions during the run.

**Step 2: reconcile.** Now read the existing tests and, only where a bucket needs it, the recognizer code. Put each spec test in one
bucket and write the result as a table (scratch file first):

| Bucket | Meaning | Action |
|---|---|---|
| A. Fails on the code | A bug, or a spec gap the code settled on its own | Decide which. A bug: stop and tell me before you fix it. A spec gap: a DECISIONS entry (below). |
| B. Duplicates an existing test | Same spec row, same assertion | Drop it. |
| C. New coverage | A spec row or case no existing test checks | Move it into `GestureRecognizerTest`, keeping its spec citation. |
| D. Agent error | It misread the spec or the api | Drop it. If the spec text invited the misreading, it is a spec gap too. If the steering invited it, fix `test-writer.md`. |

Then the reverse check: list existing tests that cite no spec source and test behaviour the spec does not state. Each is a spec gap
(bucket E): the behaviour is decided only by code and a test. Also list the agent's own reported spec gaps.
Rule compliance of the existing tests: count how many cite their spec row. Do not add citations now; missing ones go to
`docs/touch/FOLLOWUPS.md` as one nit.

**Step 3: coverage.** Measure branch coverage of `GestureRecognizer` for `GestureRecognizerTest` alone, then with the bucket C tests
added. Try the IntelliJ coverage tools (`coverage_run_configuration`, `coverage_get_stats`) first; IntelliJ has `~/git/vassal` open,
not the worktree, so if they cannot reach the worktree, ask me to open it and paste the two percentages. Do not add JaCoCo to the pom.
List the uncovered branches that remain, and whether a spec row says what they should do.

**Step 4: steering.** Edit `.claude/agents/test-writer.md` for each bucket D cause and for anything in its prompt you had to explain by
hand. Keep it to rules that would apply in Phase 4b.

**Do not:** change `GestureRecognizer`, `GestureConfig`, the api types or `FakeTouchSource` (stop and tell me if bucket A finds a bug);
edit DESIGN.md (spec gaps go to DECISIONS.md first; I decide whether DESIGN.md changes); keep `GestureRecognizerSpecTest` as a
separate class after reconciling (bucket C tests move into `GestureRecognizerTest`; delete the rest); add a dependency.

**Docs:** one DECISIONS.md entry, `## <date>: Test-writer calibration on the Phase 3 recognizer (Phase 4)`, with `**Phase:** 4` and
`**Depends on:**` the roles entry. It gives the bucket counts, each spec gap with the decision the code made (cite file:line), the
coverage before and after, the steering changes, the agent's tokens and duration, and a verdict on the **Open** line of the roles
entry: is Sonnet enough for the test writer in Phase 4b? Each spec gap that needs a design decision is listed as a question for me,
not decided.

**Build and test (narrowest first, output to a scratch file, grep for `FAIL|ERROR|BUILD`):**
1. `./mvnw test -pl vassal-app -q -Dcheckstyle.skip=true -Dspotbugs.skip=true -Dclirr.skip=true -Dtest='GestureRecognizerSpecTest'` (step 1)
2. The same with `-Dtest='GestureRecognizerTest,GestureReplayTest,TouchArchitectureTest,TouchArchitectureRulesCanFailTest'` after step 2.
3. `./mvnw -q -pl vassal-app test-compile` with Checkstyle on.

**Definition of done:**
- All touch tests pass; `GestureRecognizerSpecTest` is gone; every kept test cites its spec source.
- The DECISIONS entry and the FOLLOWUPS nit are written; `test-writer.md` is updated if needed.
- Small commits: kept tests, steering, docs. End every commit message with the attribution line from the system reminder.
- No reviewer run is needed unless bucket A led to a code fix. Merge into `touch-support` only when I say so.

**Finish with** (15 lines or fewer): worktree path, bucket counts (A to E), spec gaps that need my decision, coverage before and
after, steering changes, the agent's tokens and duration, and the Sonnet verdict.
