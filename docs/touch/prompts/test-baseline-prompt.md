# Phase 1: regression-test baseline for the touch work (Explore agent prompt)

Use this with the read-only **Explore** agent, thoroughness "very thorough". Explore cannot write files, so it returns
the report as its final message. The main session then saves it unchanged to `~/git/vassal/docs/touch/TEST_BASELINE.md`.
Run it from a session started in `~/git/vassal`, so that CLAUDE.md is loaded.

---

## Prompt

You are auditing the automated regression tests of the VASSAL repository at `/home/hardwarebob/git/vassal`
(Maven multi-module; production code in `vassal-app/src/main/java`, tests in `vassal-app/src/test/java`).
This is read-only work: do not edit files, do not run Maven or any build, and do not create files under `target/`.

**Start here:** read `CLAUDE.md` (Token discipline), then `docs/touch/CODEBASE_MAP.md`, especially section 8 (Tests) and the
class locations in the earlier sections. Treat it as already established. Confirm its test claims only where your report depends
on them, and spend your effort on what it does not cover: per-area coverage, gaps and seams. Do not repeat its content; refer to it
by section number instead.

**Why:** touch support is about to be added to the map UI. The plan (see `docs/touch/DECISIONS.md`, entry 2026-12-12) is a gesture layer
that turns touch into tap, double-tap, long press (as the context-menu trigger), one-finger drag, two-finger pan and pinch zoom.
It feeds the existing mouse-driven code, and later also takes input from a native XInput2 listener on Linux. To build it, the
mouse-input paths below will be refactored. Before any refactor we need to know exactly what the current tests protect,
and what they leave unprotected.

### Part 1: test infrastructure (short)

Report with file:line evidence:
- Test frameworks and versions (JUnit 4/5, vintage engine, Mockito, Hamcrest, AssertJ, any Swing/UI test library such as
  AssertJ-Swing or FEST), and the surefire/failsafe configuration in `vassal-app/pom.xml` and the root `pom.xml`
  (includes/excludes, `java.awt.headless`, forks, any tests that are skipped or tagged).
- Whether a coverage tool (JaCoCo or similar) is configured, and whether CI enforces any threshold.
- What CI runs (`.github/workflows/*.yml`): does it run the tests, on which OS and JDK, headless or with a display (xvfb)?
- The number of test classes and test methods, roughly, grouped by top-level package.
- Shared test fixtures and helpers (mock `GameModule`, test modules or `.vmod` resources, fake `Map`, and so on), and how tests
  deal with the `GameModule.getGameModule()` singleton and other static state.

### Part 2: coverage of the areas that will change (main part)

For each area below, first **find the real classes and methods**. The names given are starting points; confirm or correct
them, and add any closely related class you find. Then report:

1. **Production code:** main classes and the input-handling methods (listeners, `mousePressed/Released/Dragged/Clicked`,
   `MouseWheel`, DnD `DragGestureListener/DragSourceListener/DropTargetListener`, key-modifier checks), with file:line.
2. **Existing tests:** each test class and method that exercises this code, with file:line. Say whether it tests **behaviour
   through the input path** (synthesises a `MouseEvent` or calls the listener), **only the logic behind it** (calls a model
   method directly), or **only incidentally** (construction or serialisation only).
3. **Not covered:** the behaviours a refactor could break without any test failing.
4. **Testability:** what makes tests hard here (Swing components that need a display, `GameModule` or other singletons, static
   utilities, `final` or private methods, logic inside anonymous listeners, timing or `Timer`), and the most natural **seam** for a
   characterisation test (for example "extract X from `mouseReleased`", "headless test via `MouseEvent` on component Y").

Areas:

- **A. Map mouse dispatch:** `VASSAL.build.module.Map`: its own Mouse/MouseMotion/MouseWheel listeners, the
  `pushMouseListener`/`popMouseListener` stack, `addLocalMouseListener`, and the order in which registered listeners see an event.
- **B. Coordinate conversion and zoom state:** `Map.componentToMap`/`mapToComponent` (and the drawing-coordinate / OS-scale
  variants), `getZoom`, the OS HiDPI scale factor, and their use in hit-testing (`findPiece`, `PieceFinder`). Touch coordinates
  will flow through these.
- **C. Selection:** `KeyBufferer` (click-select, toggle-select with modifier, band/rubber-band select), `KeyBuffer`.
- **D. Piece drag and drop:** `PieceMover` (and its inner `DragHandler` variants, `DragBuffer`, the no-image/Mac handlers),
  move tracking and undo, snapping, drag thresholds.
- **E. Context menus:** `MenuDisplayer` and every place that checks `isPopupTrigger()`, `SwingUtils.isContextMouseButtonDown`,
  `isMainMouseButtonDown`, `isSelectionToggle` or similar helpers (find them all). Long press will become the context trigger,
  and the spike showed touch never sets `isPopupTrigger()`.
- **F. Double-click and click count:** every use of `getClickCount()` (stack expansion, piece actions, Deck, and so on). The spike
  showed touch never produces `clickCount=2`.
- **G. Zoom and scroll/pan:** `Zoomer` (zoom levels, zoom around a point, wheel zoom), map scrolling (scroll bars, wheel scroll,
  edge auto-scroll during drag, any middle-button or drag-to-pan), `GlobalMap` / overview window navigation.
- **H. Hover-dependent features:** `CounterDetailViewer` (mouse-over stack viewer) and anything else that depends on
  `mouseMoved` or hover delays. Touch has no hover.
- **I. Other map-level mouse tools:** LOS thread, Flare, map shading or drawing tools, `DrawPile`/`Deck` click handling, chart and
  private windows. Only list what exists, and keep it brief.

### Part 3: summary

- A table with one row per area: **Area | Key classes | Tests (count) | Type of coverage (input path / logic only / incidental /
  none) | Risk if refactored now (high/medium/low) | Suggested first characterisation test**.
- The 5 highest-risk gaps to close before refactoring, in order.
- Anything that would stop UI-level tests running in CI (headless constraints, no xvfb), plus the change needed.
- The exact command to run the existing test suite locally, and a short list of test classes worth running before and after
  each refactor step. Infer these from the configuration; do not run them.

### Rules

- Every claim needs file:line evidence. If you could not confirm something, say "not verified" rather than guess.
- Read actual test bodies before classifying coverage; a test class named after a component does not prove the input path
  is tested.
- Keep the final report under about 400 lines of Markdown, starting with `# Touch work: regression-test baseline (<date>)`, so it can
  be saved as is.
