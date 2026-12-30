# Usage reconciliation: usage.csv against the Claude Code session logs

**Date:** 2026-12-30. **Scope:** every session up to and including the Phase 3 wrap-up.

## Method
- Tool: `docs/touch/tools/usage_sessions.py` (`sessions` lists each session; `costs` gives the totals, pasted versus computed
  cost at each `/journal`, and the cost after the last `/journal`). Run it with no arguments for usage.
- Source: the session logs in `~/.claude/projects/` for `-home-hardwarebob-git-vassal`, `-home-hardwarebob-git-vassal-touch-phase3`,
  `-home-hardwarebob-IdeaProjects-touch-spike` and the desktop app's scratch workspaces, subagent logs included.
- Each assistant message was counted once (by request id), and its `usage` was priced at the API rates:
  Opus 5.5 $4 in / $20 out / $0.20 cache read; Sonnet 5.5 $2 / $10 / $0.10; cache writes at 1.25x input (5 min) and 2x input (1 h).
  The cache-write multipliers are assumed (the standard ones), not verified.
- Check: for each `/journal` call that included a pasted `/cost` figure, the cost computed from the log up to that moment was compared with the pasted figure.
  The log figure is 2-15% lower (typically about 5%), probably because some small background calls are not logged. Pasted `/cost`
  figures are therefore the better source. Rows marked "From session logs" are slight underestimates.
- `/cost` and `/usage` show **running totals for the session**, including subagents. Two journal entries from one session must not both record the total.

## Corrections made to usage.csv
| Row | Was | Now | Why |
|---|---|---|---|
| Phase 2, "After the design: Phase 3 prompt..." | $2.90, 525 s, 475 lines | $1.02, 134 s, 71 lines | Running totals that included the $1.88 DESIGN.md row |
| Phase 3 (wrap-up), "Merge Phase 3, sync fork..." | $0.0000 | $0.79 (from log) | The pasted `/usage` view was not this session's cost |
| Phase 1, "Touch spike analysis (XToolkit + WLToolkit)..." | $3.37 | $4.47 (from log) | The log shows $4.47 at `/journal`; the `/cost` counter was probably reset by a resume (not verified) |
| 4 rows with an empty model | empty | from the log | Phase 2 close-out and prep: Sonnet 5.5; Phase 3 review loop and wrap-up: Opus 5.5 |

## Rows added (15, all "From session logs")
- **Work after `/journal` in a session that kept going:** $8.48 in total (10 rows). The largest is the Phase 3 gesture session (f76e077e):
  the first journal-build run ($2.04), the reviewer subagent with the agent-roles DECISIONS entry ($0.49, commit `eefbf6ba2`, not journaled),
  and undoing and recreating the worktree at the end of a very long context ($2.02).
- **Sessions never journaled:** $2.04 in total: journal tooling on 2026-12-13 (journal-build command, `journal_build.py`, the
  `/journal` symlink), a second parallel journal-template session, and a commit of leftover files on 2026-12-29.

## Totals
usage.csv went from $30.46 (17 rows) to $40.99 (32 rows). Phase 2 dropped by $1.88 (double count); the rest is recovered spend.

## Left out
- Desktop scratch session 9bebbeb4 (2026-12-28, $2.74): adb and TWRP on an Android phone; not VASSAL work (confirmed by the user).
- Trivial sessions under $0.15 with no work in them (empty or single-command sessions).
- The session that did this reconciliation (2026-12-30): record it with `/journal` at its end.

## Keeping usage.csv accurate
- Run `/journal`, then `/clear` before any further work. Most of the missing cost came from work done after the
  journal entry in the same session.
- Since 2026-12-30 `/journal` collects usage itself (no pasting): `~/.claude/statusline.py` (the status line, set in
  `~/.claude/settings.json`) saves Claude Code's status JSON after each response to `~/.claude/usage-snapshots/<session>.json`,
  and `docs/touch/tools/session_usage.py` turns that snapshot plus the transcript into the Cost line. Cost, API and wall time,
  lines and plan limits come from the status line; tokens and cost per model are computed from the transcript.
  The plan-limit figures are `rate_limits.five_hour` and `seven_day`; that they equal the `/usage` bars is inferred, not verified.
  The figures are as of the last response before `/journal`, so the `/journal` turn itself is not counted.
- A second `/journal` in one session reports only the difference: each run writes a `<session>.journaled.json` marker.
  `usage_sessions.py costs` now shows "pasted -" for these entries, because nothing is pasted.
- The journal's cost table (section "Cost per phase") is generated from usage.csv; it was refreshed after these corrections.
- To check again later: run `usage_sessions.py costs` and compare each `/journal` line and each "after the last /journal" figure with usage.csv.
