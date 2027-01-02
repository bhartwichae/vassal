# Security findings: touch support

Results of the `security-reviewer` agent (`.claude/agents/security-reviewer.md`) and what was decided about each one.

**Rules**
- The main session adds findings after a review, in the reviewer's words or shorter. The reviewer never edits this file, and reads it only as its last
  step, so that earlier results do not steer it.
- Numbers (`SEC-1`, `SEC-2`, ...) are never reused. A finding that comes up again keeps its number.
- Status is one of:
  - **open**: not settled yet;
  - **fixed**: names the commit, or the DESIGN.md or DECISIONS.md change, that settled it;
  - **accepted**: only the human accepts a risk. Give the reason, the date, and what would make us look again.
- Severity and gate are as defined in the agent file. A blocker or should-fix must be fixed or accepted before its gate.
- A fix that changes the design also gets a DECISIONS.md entry. Nits stay here, not in FOLLOWUPS.md.
- Describe the weakness and the fix only. No exploit code, and no traces or paths from a real machine.

**Scope:** Windows and Linux in full. macOS is a non-goal for now (DESIGN.md §1; confirmed by the human on 2027-01-01), so it is checked for readiness
only. A macOS finding never blocks work on Windows or Linux.

## Reviews

| Date | Target | Verdict | New findings |
|---|---|---|---|
| 2027-01-01 | `design` (DESIGN.md and its DECISIONS.md entries) | No blocker. 5a is safe to go on; settle SEC-1 to SEC-4 before 5b. Windows and macOS need rules before they are designed. | SEC-1 to SEC-8 |

## Findings

| No. | Severity | Gate | OS | Weakness and where | Fix | Status |
|---|---|---|---|---|---|---|
| SEC-1 | should-fix | 5b; Windows and macOS design | all | No rule limits capture to VASSAL's own windows (DESIGN.md §3 `attach`, §5.2). A root-window or raw-event selection would see touches meant for other programs, for example an on-screen keyboard. Main session: prompts 5b and 5c still list the root (R) and raw (RAW) variants as candidates to ship. | State that a source receives input only for attached windows. Ban root and raw selection, `/dev/input`, global Windows hooks, and macOS event taps and global monitors. If the window selection fails, the source is unavailable. In 5b, R and RAW are for measuring only. | open (design accepted 2027-01-01 in DESIGN.md and DECISIONS.md; code or measurement still to come) |
| SEC-2 | should-fix | 5b (api change: cheapest before 5a) | Linux, Windows | A native touch can act on a map the user did not touch. `TouchEvent` names no window, and `TouchSupport.isAt` looks only inside the map's own layered pane, so a popup menu, a modal dialog or an overlapping window above the map is not seen. Tier 1 is not affected. | Carry the attached window in the event or in a sink per window. Hit-test from that window's root pane. Ignore touches while a popup covers the point or a modal dialog blocks the window. | fixed in `bd3e87b5b` (Phase 5a-0): one sink per window, and the three checks of DESIGN.md §6 at DOWN and when a synthetic event is due |
| SEC-3 | should-fix | 5b | Linux, Windows | A native selection can take the emulated mouse away from toolbars, chat and menus; the XI2 text delivers a pointer event only if the touch was not selected. A source that fails in `attach` is only logged (`TouchSupport.enter`), and Tier 1 has already lost. DECISIONS "A source that stops later" claims that integration never takes an event away, which does not cover the source. Effect under XToolkit not verified (U1). | Add to 5b: emulated mouse input must still reach every component that is not a map, or Tier 2 does not ship in that form. Add a failure signal, with fallback to Tier 1 (5c plans the fallback for a failed start only). Correct the DECISIONS precondition. | open. Failure half done in `bd3e87b5b` (Phase 5a-0): failure signal and fallback to the next lower source. Measured in 5b: fingers keep working outside the map (N10, DECISIONS "XI2 beside AWT"). To close when 5c ships that selection |
| SEC-4 | should-fix | 5b; Windows design | Linux, Windows | No rules for process-wide native state. AWT owns the only X error handler, so a failed selection can go unseen, and replacing the handler can break AWT. A JNA callback that is garbage-collected while still hooked can crash the JVM. Prompts 5b and 5c cover the error handler, not the callbacks. | Add a native-code section to DESIGN.md §5: private X connection on one daemon thread; find selection errors without leaving a handler installed; keep strong references to callbacks until unhooked; undo everything in `detach` and `stop`; no exception leaves a callback. | open (design accepted 2027-01-01 in DESIGN.md and DECISIONS.md; code or measurement still to come) |
| SEC-5 | should-fix | Windows design | Windows | Three Windows rules conflict with the plan: `EnableMouseInPointer` cannot be undone; consuming some pointer input and passing on the rest is documented as undefined, against DESIGN.md §7 ("pass through unchanged"); a window can be subclassed only from the thread that owns it. | Ban `EnableMouseInPointer`. Add selective consumption and thread ownership to the §5.3 spike list. | open |
| SEC-6 | should-fix | release, if JNA is added | all | Shipping JNA has undecided consequences: native libraries for many systems VASSAL does not support, some unsigned; unpacked to and loaded from a folder the user can write to; later JDKs will refuse native access unless the launcher enables it. | The planned JNA entry in DECISIONS.md also records the native-access flag, which binaries ship, where they are unpacked, and who keeps JNA up to date. | open |
| SEC-7 | nit | 5b | Linux | The synthetic release is held back only while a real button is down, not when the real press has not arrived yet. With Tier 2 a stack could expand before the real click. It cannot move a piece. Timing not verified. Main session, 2027-01-02: in the Phase 1 logs (root selection) this is the normal order on Xorg, 9 of 10 taps. | Wait for, or require, the matching real release. | open (measured in 5b: on Xorg TouchEnd of a short tap comes before the real press, so 5c must wait for it, with a time limit) |
| SEC-8 | nit | 5a | Linux | DESIGN.md §5.2 has Tier 1 listen on "map views", which it cannot find from a `Window`, so an implementer may listen too widely. Main session: prompt 5a already limits this to mouse events in attached windows. | Amend §5.2 as prompt 5a asks: mouse and mouse-motion masks only, never key events. | fixed in `874cadbfa` (Phase 5a): DESIGN.md §5.2 names one `AWTEventListener` for mouse and mouse-motion events, and keeps only events inside attached windows |
