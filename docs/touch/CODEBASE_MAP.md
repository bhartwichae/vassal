# VASSAL input codebase map

All paths are under the repo root. Abbreviations: M = vassal-app/src/main/java/VASSAL, MM = M/build/module/map, T = vassal-app/src/test.

## 1. Map view
- The on-screen map component is the inner class `Map.View extends JPanel` (M/build/module/Map.java:4045). It is created lazily in `getView()` as `theMap = new View(this)` (M/build/module/Map.java:3905-3907).
- It sits inside `AdjustableSpeedScrollPane scroll` (M/build/module/Map.java:3885). `PrivateMap` has its own different `View` class that shares the name (M/build/module/Map.java:3881).
- `Map` itself implements MouseListener, MouseMotionListener and DropTargetListener (M/build/module/Map.java:221). The `Map()` constructor registers it on the view with `theMap.addMouseListener(this)` and `theMap.addMouseMotionListener(this)` (M/build/module/Map.java:318-319).
- Central dispatch lives in `Map`. Each handler converts the event to map coordinates with `translateEvent` (M/build/module/Map.java:1900-1910). It then sends the event to the top of `mouseListenerStack` if the stack is non-empty. Otherwise it sends it to `multicaster`, an AWTEventMulticaster of "local" listeners (M/build/module/Map.java:257-258, 1923-1930, 1964-1990).
- The listener API is `addLocalMouseListener`, `addLocalMouseListenerFirst`, `removeLocalMouseListener` (M/build/module/Map.java:1820-1846) and `pushMouseListener` / `popMouseListener` (M/build/module/Map.java:1855-1873).
- `mouseMoved` and `mouseDragged` are NOT forwarded to local listeners (M/build/module/Map.java:2163-2190). Components that need motion events register directly on the view, for example `PieceMover` (MM/PieceMover.java:176).
- `Map.mousePressed` first clears the KeyBuffer of the previously active map and sets `activeMap` (M/build/module/Map.java:1964-1983).

## 2. Selection and clicks
- Selection is written by `KeyBufferer`. It is registered with `map.addLocalMouseListenerFirst(this)` and `map.setKeyBufferer(this)` (MM/KeyBufferer.java:108-111). Its `mousePressed` is at MM/KeyBufferer.java:198 and `mouseReleased` (band-select) at :386.
- The key buffer is the singleton `KeyBuffer.getBuffer()` (M/counters/KeyBuffer.java). `KeyBufferer` calls `add`, `remove` and `clear` on it (MM/KeyBufferer.java:170-182, 291, 428). `Map.mousePressed` also removes pieces from it (M/build/module/Map.java:1971-1976).
- Empty-space clicks clear the buffer unless Shift or a selection toggle is held (MM/KeyBufferer.java:348, 427-428). Band-select is handled by `mouseDragged` (MM/KeyBufferer.java:618).
- Double-click handling is sparse.
  - Mat double-click selects only the mat (MM/KeyBufferer.java:316).
  - Double-click on a stack expands it, in `StackExpander.mouseReleased` with `getClickCount()==2` (MM/StackExpander.java:57-59).
  - `PieceMover` only checks `clickCount==1` (MM/PieceMover.java:1320).
  - No generic "double-click runs a piece action" exists in the map code. The grep over M found no other `getClickCount` use on the map (see Unknowns).
- Right-click and popup are handled by `MenuDisplayer` (see 5). `MapCenterer.mouseReleased` handles a context-button click that centers the map (MM/MapCenterer.java:79-81).
- Button semantics are not tested directly. Handlers call `SwingUtils.isMainMouseButtonDown`, `isContextMouseButtonDown` and `isSelectionToggle` (M/tools/swing/SwingUtils.java:369-383).

## 3. Piece movement
- Movement uses Swing/AWT drag-and-drop, not plain mouse events.
- `Map.setUpView` / `addTo` creates a DragGestureRecognizer with `DragSource.getDefaultDragSource().createDefaultDragGestureRecognizer(theMap, ACTION_MOVE, dgl)` and a DropTarget from `PieceMover.DragHandler.makeDropTarget` (M/build/module/Map.java:972-982). The gesture listener fires only if `mouseListenerStack.isEmpty()` and `SwingUtils.isDragTrigger(dge)` (M/build/module/Map.java:972-976).
- `PieceMover` is registered with `map.addLocalMouseListener(this)`, `map.getView().addMouseMotionListener(this)` and `map.setDragGestureListener(DragHandler.getTheDragHandler())` (MM/PieceMover.java:176-181).
- Start (before DnD):
  - `PieceMover.mousePressed` (MM/PieceMover.java:1278) fills `DragBuffer` (M/counters/DragBuffer.java).
  - `dragGestureRecognized(DragGestureEvent)` (MM/PieceMover.java:1840, with `dragGestureRecognizedPrep` at :1859) starts the drag.
  - `DragHandler` (MM/PieceMover.java:2094) draws the drag image.
- Update: `dragMouseMoved(DragSourceDragEvent)` (MM/PieceMover.java:2016). Edge autoscroll comes from `Map.dragOver` calling `scrollAtEdge` (M/build/module/Map.java:2098-2108).
- End: `drop(DropTargetDropEvent)` (MM/PieceMover.java:2055) forwards to `Map.drop` (M/build/module/Map.java:2134). `dragDropEnd` is at MM/PieceMover.java:1989.
- `AbstractDragHandlerFactory.getCorrectDragHandler()` selects among three handlers (MM/PieceMover.java:1469-1480): `DragHandlerNoImage` (:2160), `DragHandlerMacOSX` (:2132), `DragHandler` (:2094).
- Implication: a native touch drag will not produce DnD gestures unless it is turned into synthetic mouse events or the DnD pipeline is bypassed.

## 4. Scrolling and zoom
- Scrolling:
  - The view is a JScrollPane subclass, `AdjustableSpeedScrollPane` (M/build/module/Map.java:3885), with scrollbars as needed. The default Swing mouse-wheel scrolling is kept; `Zoomer`'s wheel listener re-dispatches wheel events to the parent so the scrollbars still see them (MM/Zoomer.java:458).
  - Edge autoscroll while dragging uses `scrollAtEdge` with prefs `PreferredEdgeDelay`, `PreferredScrollZone` and `PreferredEdgeScrollRate` (M/build/module/Map.java:2199-2230, 1028-1065).
  - `Scroller` is arrow-key scrolling only, a KeyListener with a pref (MM/Scroller.java:36, 56).
  - There is no drag-to-pan on empty space (not found).
  - Programmatic API: `Map.centerAt(Point)` and `centerAt(Point,int,int)` (M/build/module/Map.java:3314, 3325).
- Zoom:
  - `Zoomer extends AbstractConfigurable` (MM/Zoomer.java:82) holds a discrete-level `State` with `setLevel`, `lowerLevel`, `higherLevel` (MM/Zoomer.java:132-230). It is set on the map via `map.setZoomer` (MM/Zoomer.java:434).
  - Public API: `zoomIn()` (:654), `zoomOut()` (:661), `setZoomLevel(int)` (:644), `setZoomFactor(double)` (:649), `getZoomFactor()` (:618). Zoom keeps the center via `map.centerAt` (:640).
  - `Map.getZoom()` returns 1.0 if there is no Zoomer (M/build/module/Map.java:853). Coordinate transforms are `mapToComponent` and `componentToMap` (M/build/module/Map.java:1473-1606).
  - Ctrl+wheel zoom is implemented as a MouseWheelListener on the map component (MM/Zoomer.java:442-459).
  - CORRECTION (2026-12-13, see TEST_BASELINE.md): zoom is not strictly discrete. `setZoomFactor(double)` stores a custom factor (MM/Zoomer.java:649; `State.setZoom` custom branch :157-182) and `Map.getZoom()` returns it (M/build/module/Map.java:853). So pinch need not be quantized, but `zoomIn`/`zoomOut` still step by level.
  - `zoomIn`/`zoomOut`/`updateZoomer` keep `map.getPreferredCenter()`, not a chosen point (MM/Zoomer.java:626-664). Zooming around the pinch point has no existing API; it needs `setZoomFactor` plus a `centerAt` call, or a new method.
  - The OS HiDPI scale is not stored in `Map`; drawing code passes it in (M/build/module/Map.java:1415-1417). `componentToMap` ignores it, so device versus logical pixels for touch points is a design question.
  - Whether `Zoomer` is absent on some maps is not verified. `getZoom()` falls back to 1.0, so integration code must not assume a Zoomer.

## 5. Context menus
- `MenuDisplayer extends MouseAdapter`, registered with `map.addLocalMouseListener(this)` (MM/MenuDisplayer.java:57, 68).
- `mousePressed` and `mouseReleased` both call `maybePopup(e, specialLaunchAllowed)` (MM/MenuDisplayer.java:238-257). It finds the piece with `map.findPiece(e.getPoint(), targetSelector)` and returns if there is none (MM/MenuDisplayer.java:256-258).
- Its trigger is `e.isPopupTrigger()` (MM/MenuDisplayer.java:259). If that is false, it continues only for ActionButton traits on release, and bails when Alt or Shift is held (MM/MenuDisplayer.java:259-262).
- The menu is shown at the map-to-component point: `popup.show(map.getView(), pt.x, pt.y)` after `KeyBuffer.getBuffer().setClickPoint(e.getPoint())` (MM/MenuDisplayer.java:346-353). It calls `e.consume()` afterwards.
- A band-select lasso suppresses the popup (MM/MenuDisplayer.java:266).
- It is only reached for pieces; the empty-map-space popup was not found in this pass (see Unknowns).
- A long-press can trigger it only if the long-press is turned into a synthetic `MouseEvent` with `popupTrigger=true` or the context button. `translateEvent` copies `isPopupTrigger()` and the modifiers (M/build/module/Map.java:1906). Alternatively, call into `MenuDisplayer.maybePopup(MouseEvent)`, which is `protected` (MM/MenuDisplayer.java:252).

## 6. Preferences
- Per-module prefs are `GameModule.getPrefs()`, a `Prefs` instance (M/preferences/Prefs.java). Add an option with `addOption(String tab, Configurer c)` (M/preferences/Prefs.java:121-139); read it with `getValue(key)` (:165).
- Example of a boolean option: `new BooleanConfigurer(KEY, label, Boolean.FALSE)` added to `Prefs.compatibility_tab` (M/build/module/Map.java:1084-1092).
- Input-adjacent prefs already exist in Scroller (MM/Scroller.java:56-67) and the edge-scroll prefs in Map.
- Global prefs, which are per-user and independent of any module, come from `Prefs.getGlobalPrefs()` (M/preferences/Prefs.java:303). Existing global BooleanConfigurers: `windowRemember` (:334-339) and an OS-gated option, `if (SystemUtils.IS_OS_WINDOWS)` d3d (:355-362).
- An "Enable touch input" toggle belongs in the global prefs, general tab (`Prefs.general_tab`, M/preferences/Prefs.java:331, 339). It should be created in the integration layer, defaulting to false.
- Labels go through `Resources.getString(...)` with an entry in the translations bundle (path not opened).

## 7. Platform hooks
- Yes. Pattern 1: `SwingUtils` picks an `InputClassifier` once at class load. `private static final InputClassifier INPUT_CLASSIFIER = SystemUtils.IS_OS_MAC ? new MacInputClassifier() : new DefaultInputClassifier()` (M/tools/swing/SwingUtils.java:332-334). The classifiers are defined at :81 (interface), :123 (Default) and :163 (Mac, with Ctrl+click mapped to context).
- Pattern 2: `AbstractDragHandlerFactory` returns `DragHandlerMacOSX` or `DragHandler` according to `SystemUtils.IS_OS_MAC` (MM/PieceMover.java:1469-1480).
- Pattern 3: `Map()` uses `SystemUtils.IS_OS_MAC` to tweak layout (M/build/module/Map.java:319-321). `SwingUtils.convertKeyEvent` remaps AltGr on Mac (M/tools/swing/SwingUtils.java:459).
- Mac legacy flag: `SwingUtils.isMacLegacy()` (M/tools/swing/SwingUtils.java:59).
- All of these hard-code OS checks via `org.apache.commons.lang3.SystemUtils`. None use ServiceLoader. The touch design's ServiceLoader approach is new to this codebase.

## 8. Tests
- Tests live under vassal-app/src/test/java/VASSAL (T/...), with sub-packages such as build, counters, tools and launch.
- Input-related: T/VASSAL/tools/swing/SwingUtilsTestIsMouseButton.java uses Mockito `mock(MouseEvent.class)` and `when(...)` to test button classification. That is the established headless pattern for mouse input.
- Map-related headless tests: T/VASSAL/build/widget/MapWidgetTest.java, T/VASSAL/build/module/map/DeckWithNoMapTest.java and StackOffMapStateTest.java.
- MapWidgetTest documents that `Map.addTo` and `build(null)` throw `HeadlessException` on CI (T/VASSAL/build/widget/MapWidgetTest.java:105-112). CORRECTION (2026-12-13, see TEST_BASELINE.md): `new Map()` itself works headless; its constructor creates the view and registers `Map` as the mouse listener (M/build/module/Map.java:315-319). Existing tests use it (T/VASSAL/counters/FootprintTest.java:136, ReportStateTest.java:102, TestMap in StackOffMapStateTest.java:67), and `new PieceMover().addTo(map)` also works (FootprintTest.java:150-151). Verified by running FootprintTest, ReportStateTest and MapWidgetTest (15 tests, 0 failures), with the default environment and with `DISPLAY=` empty. Still failing headless: `Map.addTo`/`setUpView` (`DragSource.getDefaultDragSource()`, Map.java:979) and `build(null)`. Not verified: `setUpView()` headless (needed for `centerAt`, `scrollAtEdge`).
- No test sends an event through `Map`'s own dispatch (`mousePressed` etc.), `KeyBufferer`, `MenuDisplayer`, `StackExpander` or the wheel/scroll handlers. A headless dispatch test is feasible: `new Map()`, `addLocalMouseListener`, then `map.mousePressed(new MouseEvent(map.getView(), ...))`, using the `mockStatic(GameModule)` harness from StackOffMapStateTest.java:83-108.
- Headless options: unit test the pure gesture layer; use Mockito MouseEvent mocks for the integration adapters; construct `MouseEvent` instances directly (a JPanel can usually be created headless, but `DragSource.getDefaultDragSource()` cannot).
- No ArchUnit dependency was found in the poms (grep of pom.xml and vassal-app/pom.xml showed none), so adding one needs a DECISIONS entry.
- Test stack: JUnit 5 plus the vintage engine and Mockito (vassal-app/pom.xml:28-29, 152-173, 195). Surefire runs with assertions enabled and excludes `**/AllTests.java` (vassal-app/pom.xml:270-280).

## 9. Build rules (verified from files)
- **Java level**: `<version.java.release>17</version.java.release>` (pom.xml:47). The compiler uses `<release>${version.java.release}</release>` (vassal-app/pom.xml:245). Enforcer only requires JDK `[11,)` and Maven 3.5+ (pom.xml:166-170). So source must be Java 17.
- **Build command**: The Makefile uses `MVN:=./mvnw` (Makefile:78). The developer's guide gives the compile-and-jar-only form (developers-guide/developers-guide.adoc:173-175):
  `mvn clean package -DskipTests=true -Dcheckstyle.skip=true -Dspotbugs.skip=true -Dmaven.javadoc.skip=true -Dasciidoctor.skip=true -Dclirr.skip=true`
  The Makefile `compile` target runs `$(MVN) compile` (Makefile:100). The default `mvn -q -DskipTests package` was not run; as written it runs checkstyle and may run the other plugins, so prefer the explicit form above, or `./mvnw -q compile` with checkstyle on for checking.
- **Test command**: `make test`, which runs `$(MVN) test` = `./mvnw test` (Makefile:105-106). For a single test, use `./mvnw test -pl vassal-app -Dtest=ClassName` (standard surefire option; not verified by running).
- **Checkstyle**: `maven-checkstyle-plugin` 3.6.0 with checkstyle 14.4.0 (pom.xml:97-106). It runs `check` in the validate phase, so every build checks it. It has `failOnViolation=true` and uses `src/test/resources/checkstyle-checks.xml` with suppressions in `checkstyle-suppressions.xml` (vassal-app/pom.xml:283-300). Skip it with `-Dcheckstyle.skip=true` (developers-guide.adoc:42-48, 152-153).
- **Checkstyle rules seen**: tabs are an error (checkstyle-checks.xml:37-40). `Indentation` has `lineWrappingIndentation` 2 (:281-287). The `LineLength` rule (120) is inside an XML comment, so it is not enforced (:43-47). The full rule list was not read.
- **License header**: no Checkstyle `Header` or `RegexpHeader` module was found. The `license-maven-plugin` only downloads dependency licenses in the package phase (developers-guide.adoc:121-125, pom.xml:145), so it does not check source headers. By convention, files carry the LGPL header, e.g. MM/Zoomer.java:1-12. Copy that style for new files.
- Project license: LGPL 2.1 (pom.xml:14-18).
- Other plugins in the build: PMD with `failOnViolation=true` (vassal-app/pom.xml, pmd block), SpotBugs, and Clirr. The developer's guide skip flags are `-Dspotbugs.skip`, `-Dclirr.skip`, `-Dasciidoctor.skip`.
- No CONTRIBUTING file exists at repo root; the developer's guide is developers-guide/developers-guide.adoc.

## Integration points
1. `Map.addLocalMouseListener` / `addLocalMouseListenerFirst` (M/build/module/Map.java:1820-1833). Install one touch-integration listener here. It receives map-coordinate events, and `KeyBufferer`, `MenuDisplayer` and `PieceMover` are already consumers, so synthetic events stay consistent. Registering first lets it consume events.
2. `Map.pushMouseListener` (M/build/module/Map.java:1855). An exclusive-mode hook that suppresses the DnD recognizer while a touch gesture is active, because `dgl` is gated on `mouseListenerStack.isEmpty()` (:972-976).
3. `Zoomer.zoomIn`, `zoomOut` and `setZoomLevel` (MM/Zoomer.java:644-661). A pinch maps onto these discrete levels.
4. `Map.centerAt` and the `scroll` viewport (M/build/module/Map.java:3314, 3885). A two-finger pan scrolls here. There is no existing pan code to reuse.
5. `MenuDisplayer.maybePopup` (MM/MenuDisplayer.java:252). Long-press maps to a popup. Either it sends a synthetic popup-trigger MouseEvent through the Map dispatcher, or the method is made accessible.
6. `PieceMover` DnD path (MM/PieceMover.java:1840, 2055). Touch piece dragging has to either synthesize a DnD-initiating mouse press/drag or call `drop` logic directly. This is the riskiest hook.
7. `SwingUtils.INPUT_CLASSIFIER` (M/tools/swing/SwingUtils.java:332). It is the precedent for platform-specific input classification. Touch-derived events could use the modifiers it already understands.
8. `Prefs.getGlobalPrefs().addOption(Prefs.general_tab, BooleanConfigurer)` (M/preferences/Prefs.java:303-339). A good home for the "Enable touch input" toggle.

## Unknowns and risks
- Where an empty-map-space popup is built. `MenuDisplayer.maybePopup` returns when `findPiece` finds nothing (MM/MenuDisplayer.java:256-258). It was not located, and it may not exist.
- No generic piece double-click action was found. Where trait double-click (for example a piece's default action) is handled was not located.
- Whether `Map.mouseDragged` is the only place that consumes raw drag motion for panning. No drag-to-pan was found, but a full grep for other listeners (for example `CounterDetailViewer`, `LOS_Thread`, `Flare`, `GlobalMap`) was not done.
- Whether Java on Linux or Windows delivers touch input as emulated mouse events, and how DnD behaves with them. This needs hardware testing.
- `DragSource.getDefaultDragSource()` throws `HeadlessException` on CI, so the DnD path cannot be unit-tested headless (T/VASSAL/build/widget/MapWidgetTest.java:105-112).
- No ArchUnit in the poms, so the enforcement test needs a new test dependency. Per CLAUDE.md, record it in docs/touch/DECISIONS.md.
- The full Checkstyle rule set was not read, and PMD ruleset contents were not read. No build was run, so build commands are verified from files only, not by execution.
- Translation bundle location for the new pref label was not opened (it is off-limits per the token rules).
- Whether `Zoomer` always exists. `Map.getZoom()` falls back to 1.0 (M/build/module/Map.java:853), so integration code must null-check `getZoomer()`.
- `PrivateMap`'s distinct `View` class (M/build/module/PrivateMap.java) was not examined, and it may need the same hook.
