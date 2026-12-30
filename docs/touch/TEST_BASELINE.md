# Touch work: regression-test baseline (2026-12-13)

Read-only audit. Nothing was built or run. Every statement was read from files, so "passes on CI" is inferred, not observed.

Abbreviations: M = `vassal-app/src/main/java/VASSAL`, T = `vassal-app/src/test/java/VASSAL`, MM = `M/build/module/map`. CODEBASE_MAP is `docs/touch/CODEBASE_MAP.md`, cited as "CM §n".

## 0. Headline findings

1. The suite has about 594 test methods in 147 classes. Only one class uses a synthesised `MouseEvent` against production listener code that matters here: `T/tools/swing/SwingUtilsTestIsMouseButton.java`, which tests only `SwingUtils` button classification.
2. No test sends an event through `Map`'s own `mousePressed`/`mouseReleased`/`mouseDragged`/`mouseWheel` dispatch, `KeyBufferer`, `MenuDisplayer`, `StackExpander`, `MapCenterer`, `CounterDetailViewer`, `GlobalMap`, `LOS_Thread`, `Flare`, the scroll panes or `Zoomer`'s wheel listener. The grep of T for these class names (see Part 2) found no input-path test. *(2026-12-13 state. Phase 4a, 2026-12-30, added input-path tests for `Map` press/release/click dispatch, `KeyBufferer`, `MenuDisplayer`, `StackExpander` and `PieceMover`'s legacy path: see "Phase 4a characterisation tests".)*
3. `PieceMover` is covered only through `movePieces(Map, Point)`, called directly with the mouse path and DnD removed (`T/counters/FootprintTest.java:150-153`).
4. CM §8 says a real `Map` with listeners cannot be built headless. That needs a correction. `new Map()` works in existing tests (`T/counters/FootprintTest.java:136`, `T/counters/ReportStateTest.java:102`, and the `TestMap extends Map` subclass in `T/build/module/map/StackOffMapStateTest.java:67`). The constructor creates the view and registers `Map` as mouse listener (`M/build/module/Map.java:315-319`). Only `Map.addTo` (`DragSource.getDefaultDragSource()`, `Map.java:979`) and `build(null)` (adds a `CounterDetailViewer`) throw `HeadlessException` (`T/build/widget/MapWidgetTest.java:105-112`). Two caveats on that:
   - `new PieceMover().addTo(map)` also runs in headless tests (`FootprintTest.java:150-151`). It calls `map.addLocalMouseListener(this)` and `map.getView().addMouseMotionListener(this)` (`MM/PieceMover.java:181-185`).
   - I did not verify what `DragSource.isDragImageSupported()` returns headless (`MM/PieceMover.java:1472`). The tests exist and are not disabled, but "passes on CI" is not verified.
5. This means a headless characterisation harness for Map dispatch is feasible today. Construct `new Map()`, add listeners with `addLocalMouseListener`, then call `map.mousePressed(new MouseEvent(map.getView(), ...))`. Nobody has done this yet.
6. Two correction notes for CM §4. Zoom is not strictly discrete: `Zoomer.setZoomFactor(double)` stores a custom factor (`MM/Zoomer.java:649`, `State.setZoom` custom branch at `MM/Zoomer.java:157-182`), and `Map.getZoom()` returns it (`Map.java:853`). Zoom-in/out also keeps `map.getPreferredCenter()`, not a chosen point (`MM/Zoomer.java:644-664`). Pinch-around-a-point therefore has no existing API.

## Part 1: test infrastructure

### 1.1 Frameworks and versions (`vassal-app/pom.xml`)
- JUnit BOM `org.junit:junit-bom:6.1.3` (`vassal-app/pom.xml:28-30`). Jupiter api/engine/params, `junit-platform-launcher` and `junit-vintage-engine` are test dependencies (`:151-175`).
- Vintage is used by 1 class that imports `org.junit.Test`: `T/tools/qtree/QuadTreeTest.java:3`. Two helper classes import `org.junit.Ignore` (`T/tools/io/ProcessCallableTestEchoer.java:24`, `ProcessCallableTestBlocker.java:21`). All other classes use Jupiter (about 165 `org.junit.jupiter.api` imports).
- Hamcrest 3.0 (`pom.xml:176-180`), used via `assertThat` in many classes, e.g. `SwingUtilsTestIsMouseButton.java:13-14`.
- Mockito 5.24.0 (`:194-198`) with byte-buddy 1.18.17 (`:189-193`). Surefire loads Mockito as a java agent: `<argLine>@{argLine} -javaagent:${org.mockito:mockito-core:jar}</argLine>` (`:279`), and `<argLine/>` is a property (`:21`). `mockStatic` is used heavily (see 1.6).
- Other test libraries: `bsh-core` 2.0b4 (`:183-187`), `system-rules` 1.19.0 (`:199-203`). No `@ExtendWith`, `MockitoExtension` or JUnit4 `@Rule` use in T (grep found none).
- AssertJ, AssertJ-Swing, FEST, ArchUnit: none in `pom.xml` or `vassal-app/pom.xml` (grep for `assertj|fest|archunit`, no hits). This confirms CM §8.

### 1.2 Surefire / failsafe
- The root `pom.xml:77-78` only pins `maven-surefire-plugin` 3.6.1 in pluginManagement.
- `vassal-app/pom.xml:270-281` sets `enableAssertions=true`, `testFailureIgnore=false`, `trimStackTrace=false`, `reportNameSuffix=MVN`, and excludes `**/AllTests.java`.
- No failsafe plugin, no forks setting, no includes, no `java.awt.headless` property, no tag groups (grep). Headless therefore depends on the host having no display (Java auto-selects headless without `DISPLAY`; inferred, not verified).
- Skipped tests, by annotation:
  - `@EnabledOnOs`/`@DisabledOnOs`: `T/tools/swing/SwingUtilsTestIsMouseButton.java:23,31` (Mac only) and `:39,47` (non-Mac only); `T/tools/lang/MemoryUtilsTest.java:33,55,62`.
  - `@Disabled` or `@Ignore`: `T/depreport/DepreportRunner.java:21`, `T/tools/image/AssertImage.java:33`, `T/build/MockModuleTest.java:11`, `T/chat/CompressorTest.java:21`, plus the two `@Ignore`d helpers above.
- Consequence: on Linux/Windows CI only the "non-Mac" `SwingUtils` cases run. `INPUT_CLASSIFIER` is chosen once at class load by `SystemUtils.IS_OS_MAC` (`M/tools/swing/SwingUtils.java:332-334`), which is also the classifier touch will hit.
- Other plugins bound to the `test` phase: SpotBugs `check` (`vassal-app/pom.xml:400-403`, `failOnError=false`) and Clirr `check-no-fork` (`:417-419`). So `mvn test` also runs those. Checkstyle runs in `validate` (`:296-298`, CM §9).

### 1.3 Coverage tool
None. A grep for `jacoco|coverage|cobertura` in `pom.xml`, `vassal-app/pom.xml`, `Makefile`, `.github` and the developers guide found no hits. No threshold is enforced. IntelliJ coverage works on the touch code; see the 2026-12-30 gesture-coverage entry under "Unverified items" for numbers and how to rerun.

### 1.4 CI (`.github/workflows/`: `package.yml`, `release.yml`)
- `package.yml:3-7` triggers on push or PR to `main` and `release-3.9`. One job, `runs-on: ubuntu-26.04` (`:15`), Temurin JDK `26.0.2+101` (`:9`, `:41-45`).
- The only build step is `run: make release` (`package.yml:75`). `release` depends on `release-other`, `release-linux`, `release-windows`, `release-macos` (`Makefile:322`).
- That reaches `$(MVN) deploy -DgitVersion=... $(SKIPS)` (`Makefile:119-120`). `SKIPS` for `jar` is `-Dasciidoctor.skip -Dspotbugs.skip -Dlicense.skipDownloadLicenses` (`Makefile:96`) and contains no `skipTests`. By Maven lifecycle (inferred, not verified from a log) tests run inside `deploy`.
- No `xvfb`, `DISPLAY` or `Xvfb` anywhere in `.github` (grep). So tests run on a headless Linux runner with no display. `release.yml` jobs also use `ubuntu-26.04` (`release.yml:18,104,158,211,258,351,390`) with Temurin 26 or Liberica or JDK 21 (`:36,121,175`).
- There is no Windows or macOS test runner, so the Mac-only `SwingUtils` cases never run in CI.
- Language level is 17 (CM §9), while CI uses JDK 26.

### 1.5 Size
Counts come from `@Test`, `@ParameterizedTest` and `@RepeatedTest` annotations. A parameterised method counts once.

| Package (under T) | Test methods | Classes with tests |
|---|---|---|
| tools (io 64, image 35, concurrent 31, swing 25, qtree 13, filechooser 11, plus loose files) | 230 | 36 |
| counters | 162 | 53 |
| build (module 68, widget 11, `AbstractBuildableTest` 10, `BuilderTest` 8) | 97 | 22 |
| script | 42 | 9 |
| configure | 14 | 9 |
| launch | 10 | 3 |
| chat / preferences / search | 7 / 7 / 7 | 3 / 2 / 1 |
| command | 6 | 3 |
| property, i18n, others | 11 | about 6 |
| Total | 594 | 147 |

160 Java files in T in total, including helpers.

### 1.6 Fixtures, singletons and static state
- There is no shared fixture class or test `.vmod`. `T/test/AllTests.java` is only a launcher main (`:30-56`). Resources are `vassal-app/src/test/resources/test.zip`, `test-images/`, `TailerTest.txt`, plus the Checkstyle, PMD and SpotBugs configs.
- Each test class builds its own mock harness. The `GameModule` singleton is handled with `Mockito.mockStatic(GameModule.class)` and `staticGm.when(GameModule::getGameModule).thenReturn(gm)`, closed in `@AfterEach` or try-with-resources. Examples:
  - `T/build/module/map/StackOffMapStateTest.java:77-114` (also `GlobalOptions` static mock, `Prefs` mock returning 1, `GameState` and `IndexManager` mocks).
  - `T/build/module/map/StackMergeUndoTest.java:58-102` (same harness).
  - `T/counters/FootprintTest.java:88-122` (real `Prefs(new PrefsEditor(), "")`, real `GameState`, `DeckManager`, `IndexManager`; `GlobalOptions.getInstance()` is the real singleton).
  - `T/build/widget/MapWidgetTest.java:78-103` (`RETURNS_DEEP_STUBS` `GameModule`, mocked `Op`).
  - `T/counters/FreeRotatorTest.java:225-228`.
- A `Map` is mocked or subclassed, never built by a shared helper. `TestMap` is duplicated in `StackMergeUndoTest.java:42` and `StackOffMapStateTest.java:67` (exposes protected `idMgr`).
- Other static state:
  - `KeyBuffer.getBuffer()` and `DragBuffer.getBuffer()` are singletons that tests reset by hand (`T/command/MovePieceTest.java:30,38-40`; `FootprintTest.java:152`).
  - `Map.SCROLL_ZONE` and `EDGE_SCROLL_RATE` are public static mutable fields (`M/build/module/Map.java:2208-2214`).
  - `PieceMover.AbstractDragHandler.theDragHandler` is initialised in a static initialiser (`MM/PieceMover.java:1455`).
  - `GlobalOptions.getDragThreshold()` is read from the singleton (`M/build/module/GlobalOptions.java:889`).
- Tests that create a `MouseEvent` pass a mock `Component` or a real component. `FreeRotatorTest.java:236-239` uses a mock `Component` with `getLocationOnScreen` stubbed.

## Part 2: coverage by area

The "Existing tests" and "Not covered" items below describe the state of 2026-12-13. For areas A, C, D, E, F and G, see "Phase 4a characterisation tests" (after Part 3) for what is covered now.

Test classification terms: **input path** = synthesises a `MouseEvent` and calls the listener; **logic only** = calls a model method directly; **incidental** = construction or serialisation only.

### A. Map mouse dispatch

1. Production:
   - `Map extends AbstractToolbarItem implements ..., MouseListener, MouseMotionListener, DropTargetListener` (`M/build/module/Map.java:221`).
   - The constructor calls `getView()` and registers on the view (`:315-319`).
   - Local-listener chain: `multicaster` (`:257`), `mouseListenerStack` (`:258`), `addLocalMouseListener` (`:1820`), `addLocalMouseListenerFirst` (`:1833`), `removeLocalMouseListener` (`:1846`), `pushMouseListener` (`:1855`), `popMouseListener()` (`:1863`) and `popMouseListener(l)` (`:1871`, pops only if `l` is on top).
   - `translateEvent` (`:1901-1910`) builds a new `MouseEvent` and copies `clickCount`, `isPopupTrigger` and `button`. It converts only the point with `componentToMap`. It does not preserve `isConsumed` (a new event is created per call), and `Map.mousePressed` creates a separate event per call.
   - `mouseClicked` (`:1923`), `mousePressed` (`:1964`), `mouseReleased` (`:2003`). Each forwards to the top of the stack if non-empty, else to `multicaster`. `mouseMoved` (`:2167`) and `mouseDragged` (`:2180`) are not forwarded.
   - `mouseReleased` forwards only if the point lies inside `theMap.getBounds()` after adding the view origin (`:2009-2011`). It also stops the edge scroller (`:2004`), sets `clearFirst`, repaints, sets `activeMap` (`:2022-2025`). Note this test uses `p.translate(theMap.getX(), theMap.getY())` and is relative to the view.
   - Listener order is `AWTEventMulticaster` insertion order, with `KeyBufferer` registered first (`MM/KeyBufferer.java:108`). The others register in `addTo` order: `PieceMover` (`MM/PieceMover.java:181`), `MenuDisplayer` (`MM/MenuDisplayer.java:68`), `StackExpander` (`MM/StackExpander.java:40`), `MapCenterer` (`MM/MapCenterer.java:45`), `HighlightLastMoved` (`:126`), `Flare` (`:380`), `ActionButton`'s `MapMouseListener` (`M/counters/ActionButton.java:654`). Order therefore depends on module build order (not verified in detail).
   - Motion listeners are registered directly on the raw view in component coordinates: `KeyBufferer` (`:109`), `PieceMover` (`:185`), `CounterDetailViewer` (`:316-317`), `LOS_Thread` (`:223`), `FreeRotator` (`:656`).
   - `Map.mousePressed` first clears the key buffer of the previously active map (`:1966-1982`).
   - `PrivateMap.View` overrides `addMouseListener`/`addMouseMotionListener` and keeps its own lists (`M/build/module/PrivateMap.java:295-353`). Not examined further.
2. Existing tests:
   - `T/build/widget/MapWidgetTest.java` (6 tests, lines 135-211): constructs `WidgetMap` through `Builder`, so the `Map()` constructor registers listeners. This is incidental. It tests widget removal only.
   - `FootprintTest` and `ReportStateTest` call `new Map()` (incidental).
   - No test calls `pushMouseListener`, `popMouseListener`, `addLocalMouseListener`, `translateEvent` or any `Map.mouse*` method (grep over T for these names; the only hit for `addLocalMouseListener`-style is none).
   - Type: incidental only.
3. Not covered: listener order and `AWTEventMulticaster` semantics; stack-over-multicaster precedence; `translateEvent` field copying (a refactor that drops `clickCount`, `button` or `isPopupTrigger` breaks double-click and context menus silently); `mouseReleased` bounds gate; `activeMap` handoff and key-buffer clearing in `mousePressed`; no-forwarding of motion events; `pop` of a listener that is not on top.
4. Testability: `new Map()` is constructible headless (finding 4). `getView()` works headless. `mousePressed` also needs `KeyBuffer.getBuffer()` (static) and `setActiveMap`. `mouseReleased` needs `theMap.getBounds()` and calls `theMap.requestFocus()`. `mouseDragged`/`mouseMoved` call `GameModule.getGameModule().getDebugControls()` (`:2169`, `:2181`), which needs a `GameModule` mock with `getDebugControls()`. Edge-scroll `scrollAtEdge` needs `scroll.getViewport()` (`:2230`), i.e. `setUpView()`, which constructs `AdjustableSpeedScrollPane`; whether that works headless is not verified. Best seam: headless `new Map()` plus recording `MouseListener` registered with `addLocalMouseListener`, firing real `MouseEvent`s at `map.mousePressed(...)`. Assert received point (zoom 1.0), order, `clickCount`, `popupTrigger`. This needs the `mockStatic(GameModule)` harness from `StackOffMapStateTest.java:83-108`.

### B. Coordinate conversion and zoom state

1. Production:
   - `Map.getZoom()` returns 1.0 without a Zoomer (`M/build/module/Map.java:853`).
   - `scale(int/Point/Rectangle, zoom)` truncates with `(int)` casts (`:1376-1400`).
   - `mapToComponent` (`:1473`, `:1488`, `:1503`), `componentToMap` (`:1575`, `:1590`, `:1605`).
   - Drawing variants take an `os_scale` parameter from the caller: `mapToDrawing` (`:1420`, `:1439`, `:1458`), `componentToDrawing` (`:1522`...), `drawingToMap` (`:1622`...), `drawingToComponent` (`:1670`...).
   - The OS HiDPI scale is not stored in `Map`. It is passed in by drawing code (`Map.java:1415-1417`, from `Graphics2D.getDeviceConfiguration().getDefaultTransform().getScaleX()`). Input conversions (`componentToMap`) ignore it, so a touch point in device pixels versus logical pixels is a design issue (CM Unknowns; DECISIONS.md also notes HiDPI as untested).
   - Hit-testing: `findPiece` (`:3127-3136`) iterates `pieces.getPieces()` from the end. `findAnyPiece` (`:3145`). `PieceFinder` interface, with `STACK_ONLY` (`M/counters/PieceFinder.java:35`), `PIECE_IN_STACK` (`:41`), `DECK_OR_PIECE_IN_STACK` (`:48`), `MatOnly`, `StackOnly`, `PieceInStack`, `Movable` (`:60-117`).
2. Existing tests:
   - None for `componentToMap`/`mapToComponent`/`scale` on a real `Map` (grep of T for `componentToMap|mapToComponent`: only `FreeRotatorTest.java:233`, which stubs it on a mock `Map` as identity). Incidental (it hides the zoom).
   - `T/build/module/map/StackOffMapStateTest.java:165-186` (`everyPieceTheMapHoldsCanBeLocatedBug12033`) calls `map.positionOf` and `map.getPieces()`, not `findPiece` with a point. Logic only, different method.
   - `PieceFinder`: no test (grep).
   - `ZoomerStateTest` covers `Zoomer.State.setZoom` guards only (5 tests, `ZoomerStateTest.java:40-86`): infinite, NaN, level range, keeps existing zoom, valid zoom stored. Logic only.
3. Not covered: round trips at zoom != 1 (truncation direction for negative values); zoom with no Zoomer (the `1.0` fallback, which touch integration must null-check, CM §4); `findPiece` z-order, stack and deck finders, hidden/Invisible pieces; HiDPI scaled variants.
4. Testability: very good. `Map.getZoom()` depends on `zoom` set by `setZoomer`; a test can use a mock `Zoomer` (class is not final, `MM/Zoomer.java:82`) or `new Map()` with no zoomer for 1.0. `scale` is `protected`, so a `TestMap` subclass can reach it. Seam: pure arithmetic test on `new Map()` with a stubbed zoomer, plus `findPiece` with a `PieceFinder` lambda and pieces added through `map.addPiece` (`TestMap` harness in `StackOffMapStateTest`).

### C. Selection (`KeyBufferer`, `KeyBuffer`)

1. Production:
   - `KeyBufferer extends MouseAdapter implements Buildable, MouseMotionListener, Drawable` (`MM/KeyBufferer.java:81`). `addTo` (`:106-113`), `mousePressed` (`:198-380`), `mouseReleased` (`:386-445`), `mouseDragged` (`:618-646`), `mouseMoved` (`:649`), `createDragSelector` (`:451`), `KBDeckVisitor` (`:464`).
   - Modifier logic: `isShiftDown`/`isSelectionToggle`/`isContextMouseButtonDown`/`isMainMouseButtonDown` at `:232, 260, 267-268, 277, 300, 305, 348, 404, 414, 427, 620`. Double-click on a mat uses `getClickCount() > 1` (`:316`).
   - Band-select gets its anchor in map coordinates on press (`:372-376`, `map.mapToComponent(e.getPoint())`) and updates the selection rectangle from component-coordinate `mouseDragged` events (`:626-633`).
   - `KeyBuffer.getBuffer()` singleton (`M/counters/KeyBuffer.java`).
2. Existing tests:
   - No test touches `KeyBufferer` (grep: none).
   - `T/command/MovePieceTest.java:43-51` (2 tests): uses `KeyBuffer` (add/clear/contains) around `MovePiece.execute`. Logic only, about `MovePiece`'s deselect behaviour.
   - `T/counters/DeckTest.java:491` uses `KeyBuffer` once, incidentally.
3. Not covered: click-select, shift-add, ctrl-toggle, selected-piece toggle off (RFE 1659481, `:300-303`), stack select-all versus single, expanded stack, mat cargo and double-click-mat paths, empty-space click clears, band-select rectangle and threshold (`:407-408`, `:638`), `maybeClickPiece` (click versus drag release, `:386-395`), `Immobilized` filters (`filter.rejectEvent(e)`, `:241`), `dragStarted()` reset (`:117`).
4. Testability: `mousePressed` needs `map.findPiece`, `GameModule.getGameModule().getPrefs().getValue(Map.MOVING_STACKS_PICKUP_UNITS)` (`:252`, cast to `Boolean`), `GameModule.isMatSupport()` (`:277`), `map.getPieceCollection().moveToFront` (`:372`), `map.getHighlighter()`. All reachable with the `mockStatic` harness and a mocked `Map`. `mouseReleased` band-select needs `GlobalOptions.getInstance().getDragThreshold()` (`:407`). Seam: mocked `Map` whose `findPiece` returns a stub piece; fire real `MouseEvent`s into `kb.mousePressed`/`mouseReleased` and assert `KeyBuffer` contents. High value, low cost. Existing pattern: `FreeRotatorTest.java:225-268`.

### D. Piece drag and drop (`PieceMover`, `DragBuffer`)

1. Production (`MM/PieceMover.java`):
   - Legacy mouse path: `mousePressed` (`:1278`) calls `canHandleEvent` (`:1315-1323`: not consumed, no shift, no selection toggle, `clickCount == 1`, button NOBUTTON or main) then `selectMovablePieces` (`:1285-1308`) which fills `DragBuffer` and sets `dragBegin`. `isClick` (`:1334-1359`, uses `GlobalOptions.getDragThreshold()` and grid snap). `mouseReleased` (`:1367`) calls `performDrop` (`:1397`) if not a click. `mouseDragged` sets `breachedThreshold` (`:1387-1395`).
   - DnD path: `AbstractDragHandler` (`:1451`) and its factory (`:1469-1480`) choose `DragHandlerNoImage` (`:2160`), `DragHandlerMacOSX` (`:2132`) or `DragHandler` (`:2094`). `dragGestureRecognized` (`:1840`, `:2096`, `:2168`), `dragGestureRecognizedPrep` (`:1859`), `dragMouseMoved` (`:2016`), `dragDropEnd` (`:1989`), drop-target `drop` (`:2055`, `:2336`), `dragOver` (`:2073`), `dragEnter` (`:2038`, `:2321`).
   - Move logic: `movePieces(Map, Point)` (`:887`), with `StandardDropTargetSelector` (`:278`), `LoadedCargoDropTargetSelector` (`:424`), `MatDropTargetSelector` (`:461`), and the `MatMover` (`:2342`).
   - `Map` gates the recogniser on empty listener stack and `SwingUtils.isDragTrigger(dge)` (`M/build/module/Map.java:971-976`). `isDragTrigger` accepts any non-mouse trigger event (`M/tools/swing/SwingUtils.java:444-449`).
   - `DragBuffer` (`M/counters/DragBuffer.java`) also has its own palette drag listeners at `:79-120` and `:192-206`.
2. Existing tests (`T/counters/FootprintTest.java`):
   - `dragToSamePointExpectNoTrail` (`:134`), `moveWithinSameLocationExpectEmptyTrail` (`:163`), `moveOnceAndRepositionExpectOnePoint` (`:197`), `moveCircularPathThroughStartExpectKeepAllPoints` (`:235`), `expectToKeepOffboardMovement` (`:282`). Each builds `new Map()` and `new PieceMover()`, calls `pm.addTo(map)`, fills `DragBuffer`, then calls `pm.movePieces(map, p)` and asserts the Footprint trail. Type: logic only (the `movePieces` model), which also exercises `PieceMover.addTo` registration incidentally. They say nothing about mouse events, thresholds, or DnD.
   - `serializeTests` (`:50`): incidental.
   - Move undo: `T/build/module/map/StackMergeUndoTest.java` (5 tests, `:124-211`) tests `StackMetrics.merge` and `Map.placeOrMerge` plus `getUndoCommand().execute()`. This is logic only for the placement/undo model, not `PieceMover`. `T/command/MovePieceTest.java` covers the replay deselect. `T/counters/MovementMarkableTest.java` and `ApplyOnMoveRecursionTest` use mocks: not related to drag input (not read in depth; not verified).
3. Not covered: `canHandleEvent` gating (shift, ctrl, `clickCount != 1`, consumed, button); `selectMovablePieces` and `DragBuffer` fill; `MOVE_EVENT_FILTER` rejection; `isClick` and threshold arithmetic at zoom != 1; `mouseDragged` `breachedThreshold`; `mouseReleased` drop and clearing `dragBegin`; `performDrop` + `refreshVisibleMaps`; all DnD handlers (gesture, drag-over, drop, no-image/Mac variants, autoscroll hook); grid-snap and `isClick`; drop-target selectors; mat/cargo moves.
4. Testability: the legacy mouse path is testable headless. `canHandleEvent` is `protected`, `selectMovablePieces` is `protected`, `isClick` is public; `PieceMover.addTo` runs headless today (`FootprintTest.java:150`). Needs `GameModule` static mock, `GlobalOptions`, and a `Map` with `findPiece`. The DnD handlers need a `DragGestureEvent`/`DropTargetDropEvent`, which need `DragSource` and a real peer; `DragSource.getDefaultDragSource()` throws headless (CM §8, `MapWidgetTest.java:111-112`). Static `theDragHandler` initialiser (`:1455`) plus `DragSource.isDragImageSupported()` are untested hazards (not verified). Best seam: characterise the legacy mouse path with a stub `Map`: fire press, drag, release through `pm.mousePressed/mouseDragged/mouseReleased` and assert `DragBuffer` contents and that `movePieces` is or is not reached (override `performDrop`, which is `protected`, `:1397`). The DnD handlers need an extraction (for example, move the drop-point computation out of `drop`) before testing; I did not verify that such an extraction is cheap.

### E. Context menus and button helpers

1. Production:
   - `MenuDisplayer extends MouseAdapter` (`MM/MenuDisplayer.java`), `addTo` registers (`:68`). `mousePressed` (`:238`) calls `maybePopup(e, false)`, `mouseReleased` (`:243`) calls `maybePopup(e, true)`. `maybePopup(MouseEvent, boolean)` (`:252`) finds the piece (`:253-256`), uses `e.isPopupTrigger()` (`:259`), `isAltDown`/`isShiftDown` (`:260`), `getBreachedThreshold()` (`:264`), `isLasso()` (`:266`), and a workaround for `getMap()` mismatch (`:271-`). The menu is shown at `popup.show(map.getView(), pt.x, pt.y)` (`:353`, CM §5).
   - `SwingUtils` helpers (`M/tools/swing/SwingUtils.java`): `isContextMouseButtonDown` (`:369`), `isMainMouseButtonDown` (`:376`), `isSelectionToggle` (`:383`), `isDragTrigger` (`:444`). The Default classifier uses `SwingUtilities.isRightMouseButton` / `isLeftMouseButton` / `e.isControlDown()` (`:123-137`); the Mac one uses ID- and modifier-specific rules (`:163-232`).
   - Callers of the helpers (full list from grep). Map-level: `KeyBufferer` (above), `PieceMover:755,1318-1322`, `StackExpander:60`, `MapCenterer:81`, `MenuDisplayer:259-260`, `Map.java:974,1906,2184`, `LOS_Thread:579,594,600,705`, `Flare:611-640`, `GlobalMap:562`, `M/counters/ActionButton.java:737,751,781`, `M/counters/FreeRotator.java:705,717,786`, `Zoomer:445` (wheel), `ScrollPane:115`. Other (editor/UI, not map): `Chatter:302-340`, `Inventory:303`, `TurnTracker:1099,1106`, `ChessClock*`, `SetupStack:1074-1129,1429`, `RegionGrid`, `PolygonEditor`, `GridEditor`, `ConfigureTree:1591-1602`, `HtmlChart:242`, `Chart:329`.
2. Existing tests:
   - `T/tools/swing/SwingUtilsTestIsMouseButton.java` (4 parameterised methods, `:19-52`; on Linux/Windows the two non-Mac ones run with 30 cases each, `nonMacOSXParams` `:81-117`): mocks `MouseEvent` with `getID/getButton/getModifiersEx` and asserts `isMainMouseButtonDown` and `isContextMouseButtonDown`. Type: logic only; synthesised mocks, not the input path. Covers pressed/released/clicked/entered/exited/dragged with and without ctrl for buttons 1, 2, 3.
   - `T/build/widget/PieceSlotTest.java:41-49` (1 test): real `MouseEvent` with `popupTrigger=true`, `BUTTON3` into `PieceSlot.mousePressed`; asserts no exception (regression for a null piece in `MenuDisplayer.createPopup`). Input path, but for the piece palette, not the map, and only "does not throw".
3. Not covered: `MenuDisplayer.maybePopup` entirely (press vs release trigger, ActionButton release path, alt/shift bail-outs, breached-threshold and lasso suppression, the `getMap()` workaround); `isSelectionToggle` and `isDragTrigger` (no test); Mac classifier on CI (skipped by OS gating); `translateEvent`'s `isPopupTrigger` copy. Importantly for touch: nothing tests what happens when `isPopupTrigger()` is false and a synthetic right button is used. The long-press-to-menu plan is unprotected.
4. Testability: `maybePopup` is `protected` and needs a `Map` with `findPiece`, `getPieceMover()`, `getKeyBufferer()` and `GameModule` prefs. A same-package test (`VASSAL.build.module.map`) can call it directly. Constructing the popup (`createPopup`, `MM/MenuDisplayer.java:126`) needs a `JPopupMenu` and traits; `popup.show` needs a showing component, so a test would stop before `show`, or override a protected hook (not verified which hooks exist). Seam: a subclass of `MenuDisplayer` that records calls and a mocked `Map` for `maybePopup` branches.

### F. Double-click and click count (every `getClickCount()` use in M)

- Map-level: `Map.translateEvent` copies it (`M/build/module/Map.java:1906`); `KeyBufferer.java:316` (`> 1`, mat select-only); `PieceMover.java:1320` (`== 1`, gate); `StackExpander.java:59` (`== 2`, expand/collapse stack on `mouseReleased`, also requires `isMainMouseButtonDown` and `!consumed`, then `e.consume()`, `:57-69`); `RegionGrid.java:990` (`>= 2`, editor).
- Non-map UI: `ConfigureTree.java:1602`, `ModuleManagerWindow.java:781`, `ImagePicker.java:147`, `PieceDefiner.java:535,645`, `ServerAddressBook.java:242`, `RoomInteractionControlsInitializer.java:107`.
- Existing tests: none (grep of T for `getClickCount` returns no hits; tests build events with clickCount 1 only: `PieceSlotTest.java:46-47`, `FreeRotatorTest.java:251-264`). Type: none.
- Not covered: `StackExpander`'s count and consume; the `KeyBufferer` mat double-click; `PieceMover.canHandleEvent` rejection of `clickCount != 1`. The last one matters: touch that synthesises a press with `clickCount 0` or `2` is silently rejected (comment at `MM/PieceMover.java:1320` cites issue 12480).
- Testability: `StackExpander.mouseReleased` is self-contained (needs `map.findPiece` returning a `Stack`, `Stack.nVisible`, `KeyBuffer`). Easy headless test with a mocked `Map` and a real `Stack`. Seam: direct listener call with a `MouseEvent` (clickCount 2).
- Note: Map-level code never uses `mouseClicked` for logic; `StackExpander` itself carries `FIXME: should be mouseClicked()?` (`:55`).

### G. Zoom and scroll/pan

1. Production:
   - `Zoomer` (`MM/Zoomer.java:82`), `State` (`:125-230`, `setZoom` `:152`, `setLevel` `:193`, `lowerLevel`/`higherLevel` `:212-219`), `zoomIn`/`zoomOut`/`setZoomLevel`/`setZoomFactor` (`:644-664`), `updateZoomer` (`:626-642`, uses `map.getPreferredCenter()` and `map.centerAt`).
   - The wheel listener is an anonymous lambda `listener = e -> {...}` (`:440-457`). It does nothing if `getScrollAmount()==0`, zooms only on `WHEEL_UNIT_SCROLL` plus `isSelectionToggle(e)`, then re-dispatches to `map.getComponent().getParent()` (`:456`). It is added with `addMouseWheelListener` (`:459`) and removed at `:613`.
   - Scrolling: `ScrollPane` replaces all wheel listeners (`M/tools/ScrollPane.java:94-110`); the viewport lambda scrolls vertical or (Shift) horizontal, skipping Alt and selection-toggle (`:112-127`); the view `mouseReleased` handles buttons 4 and 5 as horizontal scroll (`:131-153`); scroll-bar wheel lambdas (`:157-182`). Each sets `GameModule.setSuppressAutoCenterUpdate(false)`.
   - Edge autoscroll: `Map.mouseDragged` calls `scrollAtEdge(e.getPoint(), SCROLL_ZONE)` unless context button down (`Map.java:2184-2189`), `scrollAtEdge` (`:2229-2274`), the `scroller` `Timer(20, ...)` (`:2279-2304`), `mouseReleased` stops it (`:2004`).
   - Programmatic: `Map.centerAt(Point)` (`:3314`), `centerAt(Point,int,int)` (`:3325`), `getPreferredCenter` (`:3306`). `Scroller` is key-only (`MM/Scroller.java:36`).
   - `GlobalMap.View.mouseReleased` (`MM/GlobalMap.java:561-565`) calls `map.centerAt(componentToMap(e.getPoint()))` for the main button. `MapCenterer.mouseReleased` (`MM/MapCenterer.java:80-96`) centres on a context-button click on empty space.
2. Existing tests: only `T/build/module/map/ZoomerStateTest.java` (5 tests: finite-zoom guards; logic only, `State` is a `protected static` class reached from the same package). Nothing on `zoomIn`/`zoomOut`, `updateZoomer`, the wheel listener, `ScrollPane`, edge autoscroll, `centerAt`, `GlobalMap`, `MapCenterer` (grep over T: no hits for `Scroller|ScrollPane|AdjustableSpeedScrollPane|GlobalMap|MapCenterer`). `AbstractBuildableTest.java:146-225` mentions Zoomer only in a comment about bad numeric attributes (incidental).
3. Not covered: level stepping at ends, custom versus level zoom after `zoomIn`/`zoomOut`; the Ctrl+wheel zoom thresholds and the re-dispatch; wheel scroll modifiers; edge-scroll vector and delay; centering maths and clamping; GlobalMap click-to-centre; coordinate behaviour after a zoom change. Most of this is exactly what a pinch or two-finger pan will reuse.
4. Testability: `Zoomer.State` is easy (already done). `zoomIn`/`zoomOut` call `updateZoomer`, which needs `GameModule` (`setSuppressAutoCenterUpdate`), the zoom buttons and menu, `map.getView().setBounds` and `map.centerAt` (needs scroll pane and viewport, so `setUpView`; headless viability not verified). The wheel `listener` is a protected field (`:90`) assigned in `addTo`, so a test can only reach it after `addTo`, which needs a toolbar and a `Map`. Seam for wheel tests: extract the lambda body into a `protected void onWheel(MouseWheelEvent)` (small production change). `ScrollPane` lambdas can be tested by constructing a `ScrollPane` around a `JPanel` (not verified headless) and dispatching `MouseWheelEvent`s to the viewport.

### H. Hover-dependent features

1. Production: `CounterDetailViewer` (`MM/CounterDetailViewer.java:102`) implements `MouseMotionListener`, `MouseListener`, `KeyListener`, `DragSourceMotionListener`. A `javax.swing.Timer delayTimer` (`:179`, created `:266-270`, non-repeating) fires `showDetails` if `mouseInView`. `mouseMoved` (`:1203-1220`) hides details if visible, otherwise records `currentMousePosition` and restarts the timer unless the keyboard pref `USE_KEYBOARD` is true; delay from pref `PREFERRED_DELAY` (`:1222-1225`, key `:106`). `mouseDragged` forwards to `mouseMoved` (`:1228`); `mousePressed`/`mouseReleased` stop the timer (`:1247-1254`). It also hooks `DragSource.getDefaultDragSource().addDragSourceMotionListener(this)` (`:319`) and `dragMouseMoved` (`:1258`). `GlobalMap` reuses it as `CounterViewer` (`MM/GlobalMap.java:373`, registered `:324-326`). `Map.mouseMoved` only sets the debug cursor (`:2167-2171`). Hover also lives in `KeyBufferer.mouseMoved` (empty, `:649`), `PieceMover.mouseMoved` (empty, `:1379`).
2. Existing tests: none. `MapWidgetTest.java:111` only mentions it in a comment (it makes `build(null)` fail headless). Type: none.
3. Not covered: everything. Touch has no hover, so a "press shows detail" substitute would be built on untested logic.
4. Testability: poor. The constructor path needs `DragSource` (not headless). The timer is a Swing `Timer` (needs the EDT; not verified in tests). Seam: extract the "decide what to show" logic (`getDisplayablePieces`, `Visitor` `:1076`) and test it with mocks. I did not read these methods in depth.

### I. Other map-level mouse tools (brief; what exists)

- `LOS_Thread` (`MM/LOS_Thread.java`): pushes itself on the Map listener stack (`:526`, `popMouseListener` at `:441`, `:627`), main-button gating at `:579,600,705`, ctrl at `:594`, motion on the raw view (`:223`). No test.
- `Flare` (`MM/Flare.java`): `addLocalMouseListener` (`:380`), a 6-way modifier-combination match in `mousePressed` (`:611-640`), animation `Timer(20)` (`:504`). No test.
- `FreeRotator` (`M/counters/FreeRotator.java`): `beginInteractiveRotate` pushes itself onto the listener stack and adds a motion listener (`:650-659`), `endInteractiveRotate` pops (`:668`), `mousePressed`/`mouseReleased`/`mouseDragged` (`:704,716,785`). Tests: `T/counters/FreeRotatorTest.java` has 6 tests that drive `DragMouseMove` (call sites `:282,311,334,351,371,413`), which creates real `MouseEvent`s and calls `fr.mousePressed/mouseDragged/mouseReleased` directly with a mocked `Map` (`:225-268`). Input path to the listener, but bypassing `Map` dispatch and the push/pop. Note the helper builds drag events with ID `MOUSE_PRESSED` (`:257-258`), so the classifier's drag branch (modifier-based) is not exercised. `beginInteractiveRotate` and `endInteractiveRotate` are never called (grep of T).
- `ActionButton.MapMouseListener` (`M/counters/ActionButton.java:717-766`): arms on press, fires on release with an `isPopupTrigger` guard (`:737,751`). No test.
- `StackExpander`, `MapCenterer`, `HighlightLastMoved` (empty mouse handlers, `MM/HighlightLastMoved.java:203-220`): none tested.
- `Deck`/`DrawPile`: `Deck.java` has no mouse code (grep `mouse` in `M/counters/Deck.java`: none). Deck click and drag go through `KeyBufferer` (`:221`, `isDeck`), `PieceMover` and `MenuDisplayer`. Tests (`DeckTest` 28, `DeckWithNoMapTest` 9, `StackOffMapStateTest`, `ReturnToDeckTest`) cover the model, not input.
- `Chart`/`HtmlChart` (`M/build/widget/Chart.java:329`, `HtmlChart.java:242`), private windows (`M/build/module/PrivateMap.java:295-353`), `SetupStack` editors, `HidePiecesButton`: no tests.
- Map shading: `MapShader` is drawing only; no mouse code found (grep: no hits).

## Part 3: summary

### 3.1 Table

| Area | Key classes | Tests (count) | Type of coverage | Risk if refactored now | Suggested first characterisation test |
|---|---|---|---|---|---|
| A. Map mouse dispatch | `Map` (`Map.java:1820-2030`) | 0 direct; 6 incidental (`MapWidgetTest`) | incidental | high | Headless `new Map()` + recording listener; fire `map.mousePressed/Released` and assert point, order, clickCount, popupTrigger, stack-over-multicaster |
| B. Coordinates / zoom state | `Map.componentToMap` / `mapToComponent` / `scale` / `getZoom`, `PieceFinder`, `Zoomer.State` | 5 (`ZoomerStateTest`), 0 for conversion | logic only (State), none (conversion) | medium | Round-trip test of `componentToMap(mapToComponent(p))` at zooms 0.5, 1, 2 with a stubbed zoomer; `findPiece` order test |
| C. Selection | `KeyBufferer`, `KeyBuffer` | 2 (`MovePieceTest`, logic only) | none for `KeyBufferer` | high | Mock `Map`; `KeyBufferer.mousePressed/Released` for click, shift, ctrl-toggle, empty space, band-select |
| D. Piece drag/drop | `PieceMover`, `DragBuffer`, handlers | 5 (`FootprintTest`, `movePieces` only) | logic only | high | Legacy mouse path: press, drag, release into `PieceMover` with a stub `Map`; override `performDrop`; assert `canHandleEvent` gate, `isClick`, threshold |
| E. Context menus | `MenuDisplayer`, `SwingUtils` | 2 parameterised (about 60 cases on Linux) + 1 `PieceSlotTest` | logic only (`SwingUtils` main/context), input path for palette only | high | `MenuDisplayer.maybePopup` with popupTrigger true/false, alt/shift, lasso; plus `isSelectionToggle`/`isDragTrigger` cases |
| F. Double-click / click count | `StackExpander`, `KeyBufferer:316`, `PieceMover:1320` | 0 | none | medium-high | `StackExpander.mouseReleased` with clickCount 1 vs 2 on a real `Stack`; consume check |
| G. Zoom, scroll, pan | `Zoomer`, `ScrollPane`, `Map.scrollAtEdge`, `centerAt`, `GlobalMap`, `MapCenterer` | 5 (State only) | logic only | high | `Zoomer` wheel path (after extracting `onWheel`) and `zoomIn`/`zoomOut` level stepping; `centerAt` |
| H. Hover | `CounterDetailViewer` | 0 | none | low-medium | After extraction: test `mouseMoved` timer restart/hide logic with prefs mocked |
| I. Other tools | `LOS_Thread`, `Flare`, `FreeRotator`, `ActionButton` | 6 (`FreeRotator`, direct listener calls); 0 others | input path to listener (FreeRotator), none (rest) | medium | `Map.pushMouseListener`/`pop` interplay with `FreeRotator.beginInteractiveRotate`; `ActionButton.MapMouseListener` arm/fire |

### 3.2 Five highest-risk gaps to close before refactoring (in order)

Status 2026-12-30: gaps 1 to 4 and the `StackExpander` part of gap 5 are covered by the Phase 4a tests (see "Phase 4a characterisation tests"). What each still leaves open is listed per gap.

1. `Map` dispatch and `translateEvent` (`Map.java:1901-2030`). **Covered (4a)**: forwarded fields, stack precedence, listener order, motion events not forwarded, the `mouseReleased` bounds gate, zoomed points, the `activeMap` handoff. Still open: listener order on a loaded module (decided by the module file, "Unverified items"), `scrollAtEdge` and the edge scroller.
2. `KeyBufferer` selection and band-select (`MM/KeyBufferer.java:198-445, 618-646`). **Covered (4a)**: click, Shift, selection toggle, toggle-off, empty space, band-select and its threshold, and button-3 and clickCount=2 releases (N6). Still open: mats and cargo, `Immobilized` filters, expanded stacks, decks, `dragStarted()`, band-select at zoom other than 1.
3. `MenuDisplayer.maybePopup` (`MM/MenuDisplayer.java:252-357`). **Covered (4a)**: the `isPopupTrigger` gate, Alt/Shift, breached threshold, lasso, launch-menu `ActionButton`, consume. Still open: the issue-12033 `getMap()` repair branch, the `SELECT_EVENT_FILTER` rejection, the real `createPopup`.
4. `PieceMover`'s legacy mouse path and `canHandleEvent`/`isClick` (`MM/PieceMover.java:1278-1395`). **Covered (4a)**: `canHandleEvent`, `selectMovablePieces` into `DragBuffer`, `isClick` and the threshold (zoom 1 and 2), `breachedThreshold`, drop or no drop on release. Still open: grid snap in `isClick`, `MOVE_EVENT_FILTER`, stacks and decks in `selectMovablePieces`, and the DnD handlers (untestable headless without a seam).
5. Click-count and wheel handlers. **Covered (4a)**: `StackExpander` double-click (`:57-69`); also `Zoomer.setZoomFactor`/`getZoomFactor` and `Map.centerAt`. **Still not covered** (left out by DESIGN.md §10): the `Zoomer` Ctrl+wheel lambda (`MM/Zoomer.java:440-457`) and the `ScrollPane` wheel lambdas (`M/tools/ScrollPane.java:112-182`).

Close behind: `SwingUtils.isSelectionToggle`/`isDragTrigger` have no tests, and the Mac classifier tests are skipped on CI.

### 3.3 What would stop UI-level tests in CI, and the change needed

- No display on the CI runner and no Xvfb (Part 1.4). Calls to `DragSource.getDefaultDragSource()` (`Map.java:979`, `CounterDetailViewer.java:319`), `build(null)`, and anything creating a `JFrame`/`JDialog` throw `HeadlessException` (`MapWidgetTest.java:105-112`; `SetupStackTopPieceTest.java:48`; `AnimatedDiceButtonTest.java:52,159`).
- Change options:
  (a) Keep tests headless and put the seams in the code: create listeners without `Map.addTo`; extract the Zoomer wheel lambda; avoid DnD in new tests. This needs no CI change and is the recommended default.
  (b) For tests that need a real peer or the DnD path (for example `DragGestureEvent`), add `xvfb` to `package.yml` (an `apt-get install xvfb` in the existing step `package.yml:30-31`, and run the Maven test step under `xvfb-run`). That requires splitting tests out of `make release` (they currently run inside `mvn deploy`, `Makefile:119-120`), or wrapping the `make release` step. Such tests should carry a tag or `@DisabledIf(headless)` so they still pass locally without a display. Not verified: whether any such test works under Xvfb in this repo.
  (c) Real touch, native XInput2 and Windows touch adapters cannot be tested in CI at all (no input devices; also no Windows/macOS job). Per CLAUDE.md hardware work is handed back to the human.
- Coverage gating: none exists; adding JaCoCo would be a new plugin and a DECISIONS entry (not needed for the baseline).
- An ArchUnit rule test requires a new test dependency (CM §8, CLAUDE.md "Architecture").

### 3.4 Commands (inferred from configuration, not run)

- Full suite: `./mvnw test` or `make test` (`Makefile:105-106`). It runs Checkstyle (validate), PMD (CLAUDE.md/CM §9), then surefire, then SpotBugs and Clirr (bound to `test`, `vassal-app/pom.xml:400-419`).
- Faster, test-only: `./mvnw test -pl vassal-app -q -Dcheckstyle.skip=true -Dspotbugs.skip=true -Dclirr.skip=true -Dtest='ClassA,ClassB' > /tmp-or-scratch-file 2>&1; grep -E 'FAIL|ERROR|BUILD' <file>` (per CLAUDE.md token discipline). The `-Dcheckstyle.skip`, `-Dspotbugs.skip`, `-Dclirr.skip` flags are from the developers guide (`developers-guide/developers-guide.adoc:149-175`); `-Dpmd.skip` appears in `Makefile` comments (`:93`). Whether Clirr needs network for `clirr.nofork.comparison.version` 3.8.0 (`vassal-app/pom.xml:20`) was not verified.
- Grep every test log for `Exception in thread` as well as `FAIL|ERROR|BUILD`: exceptions on the Swing event thread are only
  printed, they do not fail a test (2026-12-30, see "Phase 4a characterisation tests").
- Surefire requires the Mockito agent resolved by the dependency `properties` goal (`vassal-app/pom.xml:262-264`, `:279`). Running from an IDE without that `-javaagent` may fail in `mockStatic` tests (not verified).

Test classes worth running before and after each refactor step:
- Always: `SwingUtilsTestIsMouseButton`, `FootprintTest`, `FreeRotatorTest`, `MovePieceTest`, `ZoomerStateTest`, `PieceSlotTest`, `MapWidgetTest`.
- Map and stack model: `StackMergeUndoTest`, `StackOffMapStateTest`, `DeckWithNoMapTest`, `StackTest`, `DeckTest`, `ReportStateTest`.
- Any new characterisation tests added for gaps 1-5.
- Example: `./mvnw test -pl vassal-app -Dtest='SwingUtilsTestIsMouseButton,FootprintTest,FreeRotatorTest,MovePieceTest,ZoomerStateTest,PieceSlotTest,MapWidgetTest,StackMergeUndoTest,StackOffMapStateTest'`.

## Phase 4a characterisation tests (2026-12-30)

Headless tests on unchanged VASSAL code (DESIGN.md §10, Phase 4 step 1). All pass on JDK 21 with the display on and with `DISPLAY=` empty
(`GraphicsEnvironment.isHeadless()` is true then, checked). Each class was mutated by hand to show it can fail (mutations are in
the commit messages on branch `touch-phase4a`). Tests named after a surprising outcome carry "Characterises current behaviour"
and a file:line in their Javadoc.

| Class (T/build/module/...) | Gap | Tests | Harness |
|---|---|---|---|
| `MapMouseDispatchTest` | 1 | 20 | `new Map()`, `mockStatic(GameModule)` with `getDebugControls()`, `mockStatic(GlobalOptions)`, recording local listeners, view given a size |
| `map/KeyBuffererTest` | 2 | 17 | mocked `Map` (identity coordinates, `apply` visits a piece list), real `BasicPiece`/`Stack` |
| `map/MenuDisplayerTest` | 3 | 15 | mocked `Map` and view; `mockStatic(MenuDisplayer, CALLS_REAL_METHODS)` stubs `createPopup` |
| `map/PieceMoverMouseTest` | 4 | 24 | mocked `Map`, no `addTo`; `performDrop` overridden to record |
| `map/StackExpanderTest` | 5 (part) | 9 | mocked `Map`, real `Stack` |
| `map/ZoomerTest` | 5 (part) | 13 | `new Map()` with edge buffer 1000x800, viewport and its ancestors sized 200x100, `mockStatic(Op)` for the Zoomer icons, `GameModule` mock that keeps the auto-centre suppression flag |
| `PrivateMapListenerGateTest` | N9 | 3 | `new PrivateMap()` |

No production seam was needed. `MenuDisplayer` has no protected hook before `popup.show` (`createPopup` is public static,
`MM/MenuDisplayer.java:137`), but `show` runs only if `map.getView().isShowing()` (`MM/MenuDisplayer.java:348`), which a mock
view answers false.

Behaviour pinned that looks wrong or matters for Phase 4b (test name, then source):

- `MapMouseDispatchTest.pressWithNoActiveMapRemovesPiecesOnNoMap`: with `Map.activeMap == null`, a press removes selected
  pieces whose `getMap()` is null (`Map.java:1966-1977`, comparison at 1973).
- `MapMouseDispatchTest.releaseOutsideViewBoundsStillSetsActiveMap`: a release outside the view is not forwarded but still sets
  `activeMap` (`Map.java:2011`, `2024`). `releaseGateUsesComponentPointWhenZoomed`: the gate uses the zoom-free component point.
- `MapMouseDispatchTest.translateEventDropsConsumedFlag` (`Map.java:1901-1910`): already noted in area A.
- `KeyBuffererTest.buttonThreeReleaseAfterClickKeepsSelection`, `doubleClickReleaseAfterClickKeepsSelection`: N6 answer for
  a piece: `KeyBufferer` selects on press, and a release with no open band-select changes nothing (`MM/KeyBufferer.java:386-395`).
- `KeyBuffererTest.buttonThreeReleaseDuringBandSelectResolvesIt`: a release that arrives while a band-select from an empty-space
  press is open resolves it, using the release's modifiers (`MM/KeyBufferer.java:398-444`). A synthetic release must not land
  between an empty-space press and its own release.
- `KeyBuffererTest.buttonThreePressSelectsOnlyThatPiece`: a context-button press on an unselected piece clears the selection and
  selects that piece (`MM/KeyBufferer.java:252-274`). The code also does this inside an unexpanded stack (`:268`); not tested.
- Not tested, seen while reading: `KeyBufferer.repaintSelectionRect` repaints the bottom edge at `selection.y + selection.width`
  (`MM/KeyBufferer.java:609`), probably meant `height`. Repaint only; listed in FOLLOWUPS.md.
- `MenuDisplayerTest.triggerIgnoresAltAndShift`, `triggerIgnoresBreachedThresholdAndLasso`: with `popupTrigger` true, none of
  Alt, Shift, breached threshold or lasso suppresses the menu; those checks sit in the non-trigger block
  (`MM/MenuDisplayer.java:259-269`). A synthetic long-press release after a finger drag would open the menu: 4b must not send it then.
- `MenuDisplayerTest.buttonThreeReleaseWithoutPopupTriggerDoesNothing`: only `isPopupTrigger()` opens the menu, not button 3
  (`MM/MenuDisplayer.java:259`).
- `MenuDisplayerTest.triggerConsumesEvenWhenNoPopupIsBuilt` (`MM/MenuDisplayer.java:324-357`).
- `PieceMoverMouseTest.releaseWithoutPressDrops`: a main-button clickCount=1 release with no press calls `performDrop`, because
  `isClick` is false when `dragBegin` is null (`MM/PieceMover.java:1332`, `1368-1371`). `dragOutAndBackStillDrops`: after a
  breach, a release at the press point drops (`:1352`).
- `StackExpanderTest.doubleClickOnEmptySpaceIsConsumed`, `doubleClickOnSingleVisiblePieceStackIsConsumedOnly`: every main-button
  clickCount=2 release is consumed, even when nothing expands, so later multicaster listeners see it consumed
  (`MM/StackExpander.java:57-70`). `tripleClickDoesNothing`: the test is `== 2` (`:59`).
- `ZoomerTest.centerAtWithinToleranceDoesNotScroll`: with a tolerance, `centerAt` scrolls only if the shrunk target rectangle
  is not already visible (`Map.java:3325-3342`). Pinch uses `centerAt(Point,int,int)`.
- `ZoomerTest.setZoomFactorSnapsToNearbyLevel`: a factor within 0.005 of a level snaps to it (`MM/Zoomer.java:166-177`).
- `ZoomerTest.centerAtClampedAtFarEdgeMovesPreferredCenterToActualCentre` and
  `afterSetZoomFactorClampedCenterAtKeepsRequestedCentre`: the viewport change listener copies the actual centre into
  `preferredCenter` (`Map.java:3297-3300`, `3900`) unless suppressed; `Zoomer.updateZoomer` sets the suppression and nothing in
  `Zoomer` clears it (`MM/Zoomer.java:630`). Pinch calls `setZoomFactor` then `centerAt`, so it runs suppressed after the first step.

Findings about the test set-up:

- A `Map.centerAt` mutation that removes the x clamp (`Map.java:3335`) fails no test: `JViewport.scrollRectToVisible` clamps to
  the view bounds itself when the view has its preferred size (an equivalent mutant).
- **Event-thread exceptions (found after the merge, fixed on branch `touch-phase4a-edt`).** Resizing the view or the viewport
  queues component events; on the Swing event thread the viewport change listener calls `Map.updateCenter`, which reads
  `GameModule.getGameModule()` (`Map.java:3298`, `3900`). Mockito static mocks apply only on the thread that created them, so
  there it was null: 39 NPE traces per run, display or not, and no test failed, because JUnit never sees event-thread exceptions.
  Fix: the test helper `T/build/module/EdtGameModule.java` puts the mock into the private `GameModule.theModule` field for the
  test and drains the event queue after set-up and before tear-down. After the fix: 0 traces, with and without a display.
  Follow-up (branch `touch-edt-hold`): the queued Swing work could still run *during* a test body and change the viewport
  geometry. `ZoomerTest.centerAtUsesZoomedComponentPoint` then failed (y 725 instead of 750) in a full-suite run, and in 2 of 4
  runs of `-Dtest='VASSAL.build.**.*Test'`; it never failed when run alone. Which queued event changes the viewport is not
  verified. `EdtGameModule.drainAndHold()` now parks the event thread for the test body (released in `uninstall()`, timeout
  10 s); after that, 0 failures in 6 runs of the same set. Full suite on that branch (run by the human, 2026-12-30): exit 0, 1207 tests, 0 failures, 3 skipped, 0 `Exception in thread` traces, BUILD SUCCESS.
  Lesson: a "Tests run ... Failures: 0" grep misses these; also grep the log for `Exception in thread` (§3.4).
- `getVisibleRect()` is clipped by every ancestor, so the viewport, the scroll pane and the panels above it all need a size headless.
- `new Zoomer()` loads its button icons by name (`MM/Zoomer.java:285`); without a module archive this ends in `ErrorDialog.bug`
  and an NPE. Stub `Op.load(String)` as `EmbellishmentSerializeTest` does.
- `KeyBuffererTest` and `PieceMoverMouseTest` set `SwingUtils.setMacLegacy(false)` and restore it: with the Mac legacy default
  (`GlobalOptions.FORCE_MAC_LEGACY`), Meta+click is also the context button on a Mac, which hides the selection toggle.
- **Checkstyle does not check test sources in the Maven build.** The plugin runs on main sources only, and
  `-Dcheckstyle.includeTestSourceDirectory=true` had no effect (a tab put into a test went unreported, 2026-12-30). To check test
  files, run Checkstyle directly: resolve `com.puppycrawl.tools:checkstyle:14.5.0` and run
  `java -cp <classpath> com.puppycrawl.tools.checkstyle.Main -c vassal-app/src/test/resources/checkstyle-checks.xml <files>`
  (that run did report the tab). The seven 4a classes pass it.

## Unverified items

Checked 2026-12-13 by reading code (no new test runs):

- **Resolved: module build order.** `Builder.build` walks the buildFile children in XML order and calls `b.addTo(parent)` then `parent.add(b)` for each (`build/Builder.java:77-85`). So listener order on a loaded map is: the constructor-time defaults first (`Map` itself, per CM §8), then the saved children in buildFile order. A map built with `build(null)` instead gets the fixed `addChild` sequence (`Map.java:753-777`): ForwardToKeyBuffer, Scroller, ForwardToChatter, MenuDisplayer, MapCenterer, StackExpander, PieceMover, KeyBufferer, ... Note this differs from the order quoted at line 96 (KeyBufferer first), which describes `KeyBufferer`'s own registration at `MM/KeyBufferer.java:108`. A loaded module's order is therefore decided by the module file, not by code. A dispatch test must not assume one order.
- **Resolved: `PrivateMap.View`** (`PrivateMap.java:295-385`). Until `enableListeners()` runs, `addKeyListener`/`addMouseListener`/`addMouseMotionListener` only record the listener in a private list. `enableListeners()` re-adds them in recorded order, so order is kept. `disableListeners()` removes them again but keeps the lists. `setup(true)` enables all listeners only if the player's side may access the map; if it may only see it, just motion listeners are enabled (`:232-256`). Consequence for touch: a private map ignores all input until set up, so a gesture adapter must register through the same `add*Listener` calls, not by attaching to the raw component. Caveat found: a listener added while `listenersActive` is true goes only to `super` and is not recorded, so it survives a later `disableListeners()`. Not tested.
- **Resolved: `CounterDetailViewer.getDisplayablePieces`/`Visitor`** (`CounterDetailViewer.java:955-980`, `:1076-1180`). It walks `map.getPieces()` top-down through a `DeckVisitorDispatcher` into a `Visitor extends PieceFinder.Movable`. The visitor takes a map point, so it is pure geometry plus map state and can be unit-tested with a mocked `Map` (`Visitor` is `protected static`, so the test must sit in package `VASSAL.build.module.map`). It reads `GlobalOptions.getInstance()` (reverse order), a static to mock.
- **Resolved: `MovementMarkableTest` and `ApplyOnMoveRecursionTest`.** The first is only `serializeTests` for a decorator trait (`MovementMarkableTest.java:39`). The second tests the apply-on-move recursion limit (<= 64 entries) with `mockStatic(GameModule)` and `mockStatic(ErrorDialog)` (`ApplyOnMoveRecursionTest.java:93-140`). Neither touches input or drag, as already noted at line 150.

- **Resolved by running (2026-12-13): `setUpView()` works headless.** `new Map()` calls `getView()`, which calls `setUpView()` (`Map.java:315-316`, `:3905-3908`), so every existing `new Map()` test already exercises it. A throwaway test (since deleted) also called `setUpView()` a second time and `centerAt(new Point(100,100))` with only `mockStatic(GameModule)` and a bare `Prefs`; both passed. `scrollAtEdge` threw an NPE at `Map.java:2263` because a scroll preference (`Prefs.getValue` returned null) was not registered in the bare `Prefs`. That is a test-setup gap, not a headless failure. A real test must register that pref. This also corrects the earlier claim (CM §8, TEST_BASELINE item 4) that `setUpView` throws `HeadlessException`: the throwing call is `Map.addTo` (`DragSource`, `Map.java:979`), not `setUpView`.

Verified by running (2026-12-29):

- **Full suite, `./mvnw test`:** 938 tests, 0 failures, 0 errors, 3 skipped (2 in `MemoryUtilsTest`, 1 in `CompressorTest`; reason not checked). BUILD SUCCESS, vassal-app 1:05 min. vassal-deprecation and vassal-doc have no tests. `FootprintTest` (6), `ReportStateTest` (3) and `ApplyOnMoveRecursionTest` (2) are in this run and pass, with `DISPLAY=:0`.
- **SpotBugs baseline:** 55 bugs, "Error size is 0", so it does not fail the build. All findings are in existing VASSAL code. Compare against this number when touch code lands.
- **IDE without the Mockito `-javaagent`:** `FootprintTest` and `ApplyOnMoveRecursionTest` (which uses `mockStatic`) pass from IntelliJ with the default JUnit template (VM options `-ea` only). So the IDE needs no agent setting for these tests.

- **Clirr (2026-12-29):** `./mvnw -o -q -pl vassal-app clirr:check-no-fork` passes offline (exit 0). It compares against `vassal-app` 3.8.0 (`vassal-app/pom.xml:21`), which is cached in `~/.m2`. A machine without that cache needs network once to fetch it; not tested on a clean cache.

- **Tests run inside `mvn deploy` (2026-12-29):** `./mvnw deploy -DgitVersion=3.8.3-SNAPSHOT -Dasciidoctor.skip=true -Dspotbugs.skip=true -Dlicense.skipDownloadLicenses -DaltDeploymentRepository=local::default::file://<scratch>/repo` (the `Makefile:96,120` flags, redirected to a scratch repo) ran all 938 tests (0 failures, 3 skipped) and ended BUILD SUCCESS in 33 s. `make release` is what CI calls, so CI runs the tests too. `versions:set` was not run; the working tree stayed unchanged.

- **CI run (2026-12-29, fork `bhartwichae/vassal`, PR from an empty commit on upstream `main`):** the four jobs that run tests (Linux Generic, MacOS, Windows x86_64, Windows aarch64) each ran 952 tests with 0 failures, 0 errors, 3 skipped, BUILD SUCCESS. 952 vs the local 938 is because CI built current upstream `main`; the local branch is older. `FootprintTest` (6), `ReportStateTest` (3) and `ApplyOnMoveRecursionTest` (2) pass on all four. `package.yml` sets no `DISPLAY` or `xvfb`, so the runs are headless. Debian, Flatpak recipe and Windows x86_32 ran no tests. Windows x86_32 failed in its "get tags" step (`git fetch --depth=1 origin +refs/tags/*:refs/tags/*`, exit 1), before any build; the cause is not confirmed, probably the fork having no upstream tags.

- **Full suite after Phase 3 and the upstream merge (2026-12-30, branch `touch-support` at `6fb1811fc`):** `./mvnw clean`, then `./mvnw test`, run by the human. Counts are from `vassal-app/target/surefire-reports/TEST-*.xml`, not the console log: 1057 tests, 0 failures, 0 errors, 3 skipped (the same count as before; which tests they are was not rechecked). 1057 = 952 (upstream `main`, as in the CI run above, brought in by merge `fc8d2c9dc`) + 105 touch tests: `GestureRecognizerTest` 88, `TouchArchitectureTest` 9, `TouchArchitectureRulesCanFailTest` 8. No existing test was lost.

- **IntelliJ coverage of `VASSAL.touch.gesture` (2026-12-30, branch `touch-support` at `558ba3c2b`):** run through the IntelliJ MCP coverage tools, measuring only the `VASSAL.touch.gesture` package, line coverage without hit counts. The tools cannot merge runs and no saved run configuration runs both test classes, so each class was a separate run.

  | Class | Test run | Lines | Branches | Methods |
  |---|---|---|---|---|
  | `GestureRecognizer` (3 classes incl. inner) | `GestureRecognizerTest` (88 pass) | 203/204 | 101/110 | 24/24 |
  | `GestureConfig` | `GestureRecognizerTest` | 15/15 | 7/8 | 4/4 |
  | `GestureRecognizer` | `GestureReplayTest` (28 pass) | 183/204 | 83/110 | 22/24 |
  | `GestureConfig` | `GestureReplayTest` | 13/15 | 4/8 | 4/4 |

  `GestureRecognizer.java` gaps in the unit-test run: line 182 never runs (`throw new IllegalStateException("changed point missing")`, unreachable for a valid `TouchEvent` per the comment at 181). Partly covered branches at lines 110 (`switch (e.type())`), 176 (changed-point loop), 198 (`state == State.TAP_PENDING`), 237, 248, 254 (`p.id() == primaryId`), 276 (drag start condition), 285 (`emulated || tapEmulated` on `DoubleTap`), 348 (`switch (kind)`). Which side of each branch is missing was not checked.

  Gotcha: the coverage tool runs what is already compiled. The first `GestureReplayTest` run failed with `ClassNotFoundException` because the class was missing from `target/test-classes`; build first (IntelliJ Build Project, or `./mvnw -q test-compile -pl vassal-app`).

- **Full suite after Phase 4a (2026-12-30, branch `touch-phase4a` at `901de70b6`, merged into `touch-support` as `e8c0d98ad`):** `./mvnw test`, run by the human in the worktree `~/git/vassal-touch-phase4a`. Console summary: 1207 tests, 0 failures, 0 errors, 3 skipped (`MemoryUtilsTest` 2, `CompressorTest` 1); BUILD SUCCESS; SpotBugs 58 bugs, "Error size is 0" (55 at the earlier baseline; the 3 new ones were not examined); Clirr 0 errors. 1207 - 1057 = 150 new tests: the 101 Phase 4a tests, `GestureReplayTest` 28, and `GestureRecognizerTest` going from 88 to 109 (+21, the calibration tests). The log also held 39 `Exception in thread "AWT-EventQueue-0" java.lang.NullPointerException` traces from `MapMouseDispatchTest` and `ZoomerTest`, which did not fail any test; they were fixed afterwards (see "Phase 4a characterisation tests", event-thread note).

Still unverified:

- What `DragSource.isDragImageSupported()` returns headless. CI is headless and passes, but no test reads this value.
