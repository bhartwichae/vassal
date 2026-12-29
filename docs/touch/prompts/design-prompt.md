# Phase 2: design doc and interfaces (main-session prompt)

Run this in a fresh session started in `~/git/vassal` (`/clear` first), so that CLAUDE.md is loaded. Use the main session, not
Explore: it writes files. Plan mode (`/plan`) is a good fit: review the outline before the text is written.
Output: `docs/touch/DESIGN.md`, plus decision entries in `docs/touch/DECISIONS.md` tagged `Phase 2`.
This phase is the approval gate. Write no production code and no `api` classes yet; only sketch signatures inside the document.
Stop when DESIGN.md is written and hand it back to the human for approval.

---

## Prompt

Write `docs/touch/DESIGN.md` for touch support in VASSAL (repository `/home/hardwarebob/git/vassal`).

**Read first, in this order, and treat as established (do not re-explore):**
1. `CLAUDE.md` (Architecture hard rules, Conventions, Known risk areas).
2. `docs/touch/DECISIONS.md`, entry 2026-12-12 (Phase 1 spike). It holds the Linux evidence and recommendation.
3. `docs/touch/CODEBASE_MAP.md` (where mouse input, drag-and-drop and zoom live) and `docs/touch/TEST_BASELINE.md`
   (what the current tests protect).
Only search the source for a specific class you must cite, using Grep then a ranged Read. Cite file:line. Do not invent APIs.

**Required sections:**
1. **Goals and non-goals.** Opt-in via preferences; no change for mouse-only users; Windows and Linux first.
2. **Layers and package layout.** `api`, `gesture`, `platform`, `integration`, exactly as in CLAUDE.md. Give package names and the
   allowed dependency direction. Say how the ArchUnit test enforces it (rules listed, not code), and in which module it lives.
3. **The `api` types.** Signatures for `TouchPoint`, `TouchEvent`, `Gesture`, `TouchSource`, `GestureHandler`. Decide and justify:
   immutable records or classes; coordinate space and unit (the spike found X pixels with scale factor 1.0, but HiDPI is unresolved);
   timestamps; touch ids; threading (which thread calls the handler; the integration layer must hop to the EDT);
   lifecycle (start/stop, attach to which window); how a source reports "unavailable".
4. **Gesture recognizer.** State machine for tap, double-tap, long press, drag, two-finger pan, pinch. Thresholds as named,
   configurable values with defaults (spike: about 20 px tolerance, long press about 1.2 s; justify or adjust). Rules for a second
   finger arriving mid-drag, and for cancelling a gesture. How tests drive it with a fake `TouchSource` (Phase 3).
5. **Platform adapters.** `ServiceLoader` registration, selection and fallback order, and what "no adapter available" does.
   Linux: the two tiers from the Phase 1 recommendation. State which tier is first, and what the adapter must emit, so that
   emulated mouse events do not count twice. Windows: mark every claim as **unverified** (no Windows spike was run).
   Say what a hardware test must show before the Windows adapter is designed in detail.
6. **Integration with VASSAL.** Per gesture, the VASSAL action it triggers and the class it calls (file:line from CODEBASE_MAP).
   Address the drag-and-drop risk explicitly: piece dragging uses Swing DnD, so say how a touch drag becomes a piece drag
   or a map scroll, and what needs investigation. Include the context menu for long press, and zoom for pinch.
7. **Preferences and UX.** Preference keys, defaults, where they appear, and the no-contractions rule for messages.
8. **Dependencies.** Any new library (for example JNA or ArchUnit) with the reason, its licence, and whether it is native.
   Each needs a `DECISIONS.md` entry.
9. **Risks and open questions.** Carry over the "Still unknown" list from the Phase 1 entry; add new ones. For each, say which
   phase must resolve it and whether it needs hardware (then it is a hand-back to the human, with what to capture).
10. **Phase plan.** For Phases 3 to 6, the deliverables and the test that proves each is done. Phase 4 must start with a
    step "characterisation tests for TEST_BASELINE.md gaps 1 to 4" (`Map` dispatch, `KeyBufferer`, `MenuDisplayer.maybePopup`,
    `PieceMover` legacy mouse path), headless, before any VASSAL code is changed. Gap 5 (`StackExpander`, `Zoomer` and
    `ScrollPane` wheel) is added only if the design touches those paths, together with the extraction it needs. For each
    test group, name the first test from TEST_BASELINE.md §3.1 and the Phase 4 change it protects. Mark Phases 3 and 6
    as needing no baseline tests, and say why.

**Rules:**
- Keep it short and decision-oriented: tables and signatures over prose. Aim for 300 lines or fewer.
- Where you must choose, give one recommendation with a one-line reason, not a survey.
- Do not guess hardware behaviour. Mark unverified claims `UNVERIFIED`.
- For each design decision that is not obvious, add one entry to `docs/touch/DECISIONS.md` headed
  `## <date>: <title> (Phase 2)` and listing `**Phase:** 2 (Design)` and `**Depends on:** <earlier entries>`.
- Finish with: files changed, the 3 to 5 decisions the human must approve, and the open hardware questions. 15 lines or fewer.
