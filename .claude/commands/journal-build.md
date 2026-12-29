---
description: Rebuild the journal .docx from docs/touch/journal-inbox.md plus the notes in its section 9 Inbox
argument-hint: [optional: extra instruction, e.g. "dry run" to only show the plan]
---

Merge new notes into `docs/touch/Agent Coding (journal).docx` ("the journal") with the script
`docs/touch/tools/journal_build.py`. The script does the mechanical work (clone the journal's own paragraph
formatting, footnotes, cheat sheet, section 9, zip). You do the judgment work: placement, light tightening,
and writing the plan file.

Run the script as `~/.venvs/journal/bin/python -I docs/touch/tools/journal_build.py <command>`
(venv has lxml; python-docx and pandoc are not needed). Run it with no arguments to print the plan format.
Let `S` be the scratchpad directory.

## Steps
1. `inspect "docs/touch/Agent Coding (journal).docx"` prints the outline and section 9 note count.
   `draft docs/touch/journal-inbox.md > $S/plan.json` gives a first plan. Do not read the whole journal.
   Read section 9 notes and section 10 only if needed (extract text with the script's `Doc` class, or `unzip -p`).
2. Edit `$S/plan.json`:
   - `section`: the Heading 1 number each entry belongs to (1 Overview, 2 Setup, 3 Phase 0, 4 Budgeting,
     5 Model and speed, 6 Phase 1, 7 Cheat sheet, 8 Open questions). A new phase needs a new Heading 1
     before the cheat sheet and `rename` entries for the following headings (not supported as an insert:
     if needed, stop and ask the user).
   - `heading`: a Heading 2 such as `6.3 Topic`, numbered after the last one in that section.
   - `prompt`: keep the user's prompts verbatim. `answer`: tighten lightly, keep the meaning. Do not invent
     facts or numbers. Anything marked "not verified" stays marked. Do NOT put cost or usage figures in the
     docx: they live in `docs/touch/usage.csv` (see step 7).
   - `boxes`: Lesson / Tip / Watch out, at most 3 per entry. `footnote`: the comma separated sources.
   - `cheatsheet`: one line per reusable prompt rule, shaped `Bold lead. Rest.` Skip duplicates.
   - `open_questions`: every TODO item; `drop_open_questions`: prefixes of items the new notes answer.
   - Section 9 may hold usage screenshots or "usage summary" text. Before `clear_inbox`, check that each one
     has a row in `docs/touch/usage.csv`; if not, add a row (read the screenshot; put the token breakdown in
     `raw`) or ask the user. Never clear section 9 with unrecorded usage in it.
   - Notes in the journal's section 9 are merged the same way (add them as entries or bullets), then
     `"clear_inbox": true` deletes them and keeps the heading and one-line intro.
   - `status`: current phase, one short phrase. The date is today's.
3. If `$ARGUMENTS` says "dry run": stop and list in at most 15 lines which item goes into which section.
4. Back up: `cp` the .docx to `$S/journal-backup.docx`.
5. Build to a new file: `build "docs/touch/Agent Coding (journal).docx" $S/plan.json $S/journal-new.docx`.
   It never touches the original. It prints heading and kind counts before and after, and fails if the
   zip, an XML part or a footnote reference is broken.
6. Render check: `soffice --headless --convert-to pdf --outdir $S/pdf $S/journal-new.docx`. Report success
   or failure. Optionally `pdftoppm -f <page> -l <page> -r 60 -png` one page that holds a new entry and look at it.
7. Only then `cp $S/journal-new.docx "docs/touch/Agent Coding (journal).docx"`, and run
   `archive docs/touch/journal-inbox.md docs/touch/journal-archive.md docs/touch/usage.csv`. With the third
   argument it first appends each entry's Cost line to the CSV. Then run
   `usage-report docs/touch/usage.csv` and include its table in the final report.
   Rows with an empty `phase` or a `warning: no $ amount` message need a manual fix in the CSV.
8. Do not commit. Do not spawn subagents.

## Final report (short)
Items merged (count), sections touched, footnotes added, usage rows added and the usage-report table, where the backup is, and any item you could not
place or that needs the user's decision. End with whether the next task should start with `/clear`.

Extra instruction from the user: $ARGUMENTS
