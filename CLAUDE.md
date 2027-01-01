# CLAUDE.md: Touch support for VASSAL

## Goal
Add touch-screen support to VASSAL (Java/Swing, Maven, LGPLv2) with a decoupled,
modular design. Initial platforms: Windows and Linux. Adding another OS later
must mean adding one adapter module and touching nothing else.

## Token discipline (read first)
- Read `docs/touch/CODEBASE_MAP.md` and `docs/touch/DECISIONS.md` BEFORE exploring. Also read `docs/touch/DESIGN.md`
  once it exists (it is the Phase 2 deliverable and does not exist before the human approves it).
  If they answer the question, do not re-explore.
- Never read whole large files. Use Grep to locate, then Read with offset/limit.
- Never read: `.git/`, `target/`, generated files, translations/bundles,
  docs/reference manual, images, or third-party code.
- Prefer one targeted search over browsing directories.
- Delegate wide searches to the Explore subagent; ask it for a conclusion
  and file:line references, not file dumps.
- One task per session. Run /clear between tasks. Do not carry context over.
- Keep final reports short: what changed, what was tested, open questions.
- Builds and tests: always run the narrowest command (`-pl vassal-app -Dtest=ClassName`, `-q`),
  write the output to a file and grep it for `FAIL|ERROR|BUILD|Exception in thread` (the last catches Swing event-thread exceptions, which print but fail no test). Never stream a full Maven log
  into the conversation. For a full `./mvnw test`, offer to let the human run it in their terminal or
  IntelliJ and paste only the failures.
- Test coverage questions: read `docs/touch/CODEBASE_MAP.md` section 8 and
  `docs/touch/TEST_BASELINE.md` (once it exists) before searching the test tree.
- Hardware work (touch captures) happens in `~/IdeaProjects/touch-spike/`. Read only its
  conclusions in `docs/touch/DECISIONS.md`; open raw logs only when a question needs them.

## Phases
1. Spike and exploration: input-logging prototype and codebase map. Done for Linux; Windows spike not run.
2. Design doc and interfaces (`DESIGN.md`): the approval gate. Do not start Phase 3 before the human approves it.
3. Gesture recognizer plus a fake `TouchSource`, fully tested.
4. VASSAL integration against the fake source.
5. Windows adapter, then Linux adapter.
6. Preferences and UX polish.
Prompts for each phase live in `docs/touch/prompts/`.

**Java gate, before every phase** (human, 2027-01-01): check whether the phase's plan needs anything above JDK 17, to compile, to run, or through a
new dependency. The plan states the result, also when it is "no". If it needs more, stop and ask the human before any code is written, and list:
what needs it, which version, why, and what the alternative on 17 is. Results per phase: DESIGN.md §10.

## Architecture (hard rules)
Three layers. Dependencies point downward only.

1. `integration`: maps gestures to VASSAL actions. Only layer allowed to
   import VASSAL internals.
2. `gesture`: pure Java gesture recognizer (tap, double-tap, long-press,
   drag, two-finger pan, pinch). NO imports of java.awt, javax.swing,
   VASSAL.*, JNA, or any OS API. Input is `TouchEvent`, output is `Gesture`.
3. `platform`: one adapter per OS, each implementing `TouchSource`. Registered
   via `ServiceLoader`. NO imports of VASSAL.* and no gesture logic.

Shared types (`TouchPoint`, `TouchEvent`, `Gesture`, `TouchSource`,
`GestureHandler`) live in a small `api` package with no dependencies.

An ArchUnit (or equivalent) test must enforce these rules. A change that
breaks it is wrong, not the test.

## Conventions
- Java 17 language level and APIs (`version.java.release`, pom.xml:47). More than that only through the Java gate (Phases).
- Follow existing VASSAL code style, Checkstyle config, and license headers.
  Check pom.xml and CONTRIBUTING / developer's guide for exact rules; do not
  guess.
- User-facing messages: no contractions (VASSAL convention in recent releases).
- No new third-party dependency without a note in `docs/touch/DECISIONS.md`
  (maintainers care about dependencies, especially native ones).
- Touch support must be opt-in via preferences and must not change behavior
  for mouse-only users.

## Build and test
Verified from pom.xml, Makefile, and developers-guide/developers-guide.adoc
(read from files; not yet confirmed by running). Details in
`docs/touch/CODEBASE_MAP.md` section 9.
- Java level: 17 (`version.java.release`, pom.xml:47).
- Build (fast, no checks): `./mvnw clean package -DskipTests=true -Dcheckstyle.skip=true -Dspotbugs.skip=true -Dmaven.javadoc.skip=true -Dasciidoctor.skip=true -Dclirr.skip=true`
- Compile with Checkstyle on: `./mvnw -q compile` (Checkstyle runs in validate and fails the build; PMD also fails on violations).
- Test: `./mvnw test` (or `make test`). Single class: `./mvnw test -pl vassal-app -Dtest=ClassName`.
  In a new worktree add `-am -Dsurefire.failIfNoSpecifiedTests=false`: the sibling module `vassal-deprecation` is not
  built there yet, so `-pl vassal-app` alone fails to resolve it.
- Style: tabs are an error; no source license-header check, but copy the LGPL header from existing files (e.g. `Zoomer.java:1-12`).
- Always run the build and relevant tests before reporting a task done.

## Workflow
- Work in a git worktree per task. Small, reviewable commits.
- Roles (DECISIONS.md, "Architect, Implementer and Test writer from Phase 4"): Architect = plan mode in the main session,
  approved by the human; Implementer = the main session; Test writer = the `test-writer` subagent, from the spec and stub
  signatures only, before the code; Reviewer = the `reviewer` subagent. The implementer changes a test-writer test only
  with a spec reason in the commit message.
- Design decisions go in `docs/touch/DECISIONS.md` (one short entry each). Each entry's heading ends with the phase it
  comes from, for example `## 2026-12-12: Title (Phase 1)`, and it lists `**Phase:**` and, if relevant, `**Depends on:**`.
- Anything needing real touch hardware: stop, write what to test and what
  logs to capture, and hand back to the human. Do not guess hardware behavior.
- Unsure about a VASSAL internal? Say so and cite file:line. Do not invent APIs.
- Before committing a fix or a rule, self-check (reviews kept finding these):
  1. Fix the class, not the instance: grep every similar site and name them in the commit message.
  2. For each enforcement rule, list the ways an honest contributor might break it by accident or convenience (the threat
     model in DESIGN.md §2; deliberate bypasses are for code review). Every ban gets a fixture that proves it can fail.
     Known routes left open go in the accepted-residuals list in DECISIONS.md.
  3. Every guarantee in DESIGN.md or DECISIONS.md states its preconditions (for example "if the handler does not throw").
  4. Use high effort (`/effort high`) for rules and state machines; routine edits do not need it.
- Review loop: merge when a review has no blocker or should-fix; nits go to the follow-up list `docs/touch/FOLLOWUPS.md`, not another round.
  Severities: **blocker** breaks the build, a test or a hard rule; **should-fix** is a real bug, a rule an honest contributor
  could break by accident, or a false claim in DESIGN.md or DECISIONS.md; **nit** is everything else, including routes already
  on the accepted-residuals list or reachable only by a deliberate bypass.

## Known risk areas
- Swing is mouse-event based; OSes may already synthesize mouse events from
  single touches. Multi-touch needs the native adapter layer.
- Piece dragging uses Swing drag-and-drop, not plain mouse events. Investigate
  before designing the drag integration.
- Wayland: Java usually runs under XWayland. Treat Wayland support as a
  separate, later adapter.
