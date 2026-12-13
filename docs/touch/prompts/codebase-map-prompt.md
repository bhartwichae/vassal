Read CLAUDE.md first and follow its token discipline. This is a READ-ONLY
exploration of the VASSAL codebase. Do not edit any source files.

Goal: produce `docs/touch/CODEBASE_MAP.md`, a compact map of how user input
reaches game behavior today, so a later architect can design touch support
without re-exploring. Target length: under 150 lines.

Answer these questions with file:line references, in this order. Stop
searching a question once you have a confident answer.

1. **Map view.** Which class is the on-screen map component, and where are
   mouse listeners registered on it? How do multiple listeners get dispatched
   (is there a central mouse dispatcher)?
2. **Selection and clicks.** Where are single click, double click, and
   right-click/popup-menu handled for pieces and for empty map space?
   What is the key buffer for selected pieces and who writes to it?
3. **Piece movement.** How does dragging a piece work? Plain mouse events or
   Swing drag-and-drop? Name the classes, and what starts, updates, and ends
   a drag.
4. **Scrolling and zoom.** How does the map scroll (scrollbars, drag-scroll,
   mouse wheel)? How is zoom implemented and what is its public API?
5. **Context menus.** How is the piece or map popup menu built and shown?
   Which event triggers it, and could a long-press trigger it?
6. **Preferences.** How are user preferences defined and read? Where would a
   "Enable touch input" toggle belong?
7. **Platform hooks.** Does the code have any existing OS-specific input
   handling (for example macOS control-click) that shows a pattern to follow?
8. **Tests.** Where do input-related tests live, and is there a headless way
   to test map input handling?
9. **Build rules.** From pom.xml and developer docs: Java level, Checkstyle,
   license header check, test command. Update the Build and test section of
   CLAUDE.md with the verified commands.

Output format for CODEBASE_MAP.md:
- One section per question, 3 to 10 lines each.
- Each claim ends with `(path:line)`.
- A final "Integration points" section: a ranked shortlist of where touch
  gestures should hook in, with one line of reasoning each.
- A final "Unknowns and risks" section for anything you could not confirm.
  Do not guess; list it here instead.

Rules:
- Use Grep first, then Read with offset/limit. No whole-file reads of large
  files, no directory-by-directory browsing.
- Do not paste code into the map beyond one-line signatures.
- Finish with a reply of 10 lines or fewer: where the file is, the three most
  important findings, and the biggest risk.
