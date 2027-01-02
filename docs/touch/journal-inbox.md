# Journal inbox

## 2027-01-02 · XI2 probe beside AWT: Tier 2 works in mode A · Phase 5 (5b)
**Prompt** (verbatim, trimmed):
> Write a small JNA probe that shows whether, and how, Java can receive XI2 touch events beside AWT, hand it to me to run, and turn my logs into a decision. This is a spike: no VASSAL code.
> [Q5] may have been due to my mistake [...] Should we run this again?

**Outcome:** `XiProbe.java`, `xi-run.sh`, `xi-summary.py` in `~/IdeaProjects/touch-spike` (outside the repo). I ran them with real fingers on Xorg and XWayland. Selecting on VASSAL's own
window for the touchscreen's own device gives every finger and keeps the mouse events (mode A). New DECISIONS entry "XI2 beside AWT", DESIGN.md amended, prompt 5c updated; merged into
`touch-support` (`1229a4c34`), not pushed. Docs only, so no VASSAL build or test. Not tested: dialogs, second finger during a band-select, cancelling a started drag, suspend and resume.
**Surprises:** AWT listens on two nested windows, so the master-pointer variant needed a fourth gate run; the two failed in opposite ways. The 150 ms Xorg delay most likely comes from GNOME (read in its
source, not proven). On XWayland XI2 reports all fingers lifted when a Swing drag starts. On Xorg two fingers on a piece still start a drag, so a pan would move the piece. Claude's "Tier 1
cannot do it" was too broad; my question about Q5 led to the correction (`78c0fd5ef`).
**Lesson:** a cheap gate run first (one setup, 7 touches per variant) settled the main question before the long test list.
**Tip:** `git -C ~/git/vassal worktree remove <folder>` works from any folder; without `-C` it fails outside the repository.
**Watch out:** let the test window write step markers to the log: a missed button then shows up as a gap, not as a wrong result.
**Cost:** Estimated $5.38; API 13m 5s, wall 1h 34m; 94 lines added, 0 removed; claude-opus-5-6 $5.03 (5.9m cache read, 244.3k cache write, 95.3k output) (computed from the transcript); prompt cache 96% of input from cache; subagents: none; plan limits 5h 10%, 7d 7% (status line); as of 16:07; model used: claude-opus-5-6; subagents used: no.
**Open questions / TODO:** for the 5c plan: time limit when waiting for the real release; two fingers on a piece; the XWayland drag seam, and whether it also removes the stuck touch.
**Sources:** DESIGN.md, DECISIONS.md, FOLLOWUPS.md, prompts/phase5-prompt.md, XI2 protocol text, X server, mutter, libX11, JDK and JNA sources, two parts of JogAmp NEWT.

Next task (5c): start with `/clear`.
