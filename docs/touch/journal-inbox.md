# Journal inbox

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
**Open questions / TODO:** run full ./mvnw test after the upstream merge (not verified); remove worktree /home/hardwarebob/git/vassal-touch-phase3; decide whether to keep fork branch ci-baseline-check.
**Sources:** CLAUDE.md, git log/rev-list output, surefire reports for VASSAL.touch tests.
