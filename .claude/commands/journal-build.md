---
description: Rebuild the journal .docx from docs/touch/journal-inbox.md plus the notes in its Inbox section
argument-hint: [optional: extra instruction, e.g. "dry run" to only show the plan]
---

Merge new notes into `docs/touch/Agent Coding (journal).docx` ("the journal") with the script
`docs/touch/tools/journal_build.py`. The script does the mechanical work (clone the journal's own paragraph
formatting, footnotes, cheat sheet, Inbox, cost table, zip). You do the judgment work: placement, light tightening,
and writing the plan file.

Run the script as `~/.venvs/journal/bin/python -I docs/touch/tools/journal_build.py <command>`
(venv has lxml; python-docx and pandoc are not needed). Run it with no arguments to print the plan format.
Let `S` be the scratchpad directory.

Sections are found by their Heading 1 title, never by a remembered number: numbers shift when a section is added.
Take the current numbers from `inspect` each time. The titles are: Overview, Setup, Phase 0, Budgeting,
Model and speed, one "Phase <n>: ..." section per phase in order, then "Cost per phase", "Key prompt advice
(cheat sheet)", "Open questions and parking lot", "Inbox: new notes go here", "How to update this log".

## Steps
1. `inspect "docs/touch/Agent Coding (journal).docx"` prints the outline (with the current numbers) and the Inbox note count.
   `draft docs/touch/journal-inbox.md > $S/plan.json` gives a first plan. Do not read the whole journal.
   Read the Inbox notes and "How to update this log" only if needed (extract text with the script's `Doc` class, or `unzip -p`).
2. Edit `$S/plan.json`:
   - `section`: the number prefix, as `inspect` shows it now, of the Heading 1 the entry belongs to (usually
     the "Phase <n>" section of the entry's phase).
   - A phase with no section yet: add it with `insert_sections` (`before` = the current title prefix of
     "Cost per phase", `title` = "<number>. Phase <n>: <topic>"), and `rename` each following Heading 1 to the
     next number. Inserts are applied first, and `before` names headings as they are before any rename.
     Then use `replace_text` to fix any "section <number>" text that points at a renumbered section
     (`How to update this log` says where to add lessons: it points at the cheat sheet).
   - `heading`: a Heading 2 such as `6.3 Topic`, numbered after the last one in that section.
   - `prompt`: keep the user's prompts verbatim. `answer`: tighten lightly, keep the meaning. Do not invent
     facts or numbers. Anything marked "not verified" stays marked. Do NOT put cost or usage figures in the
     docx: they live in `docs/touch/usage.csv` (see step 7).
   - `boxes`: Lesson / Tip / Watch out, at most 3 per entry. `footnote`: the comma separated sources.
   - `cheatsheet`: one line per reusable prompt rule, shaped `Bold lead. Rest.` Skip duplicates.
   - `open_questions`: every TODO item; `drop_open_questions`: prefixes of items the new notes answer.
   - The Inbox section may hold usage screenshots or "usage summary" text. Before `clear_inbox`, check that each
     one has a row in `docs/touch/usage.csv`; if not, add a row (read the screenshot; put the token breakdown in
     `raw`) or ask the user. Never clear the Inbox with unrecorded usage in it.
   - Notes in the journal's Inbox section are merged the same way (add them as entries or bullets), then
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
   Then refresh the cost table in the journal: `usage-table "docs/touch/Agent Coding (journal).docx"
   docs/touch/usage.csv $S/journal-cost.docx`, render-check it as in step 6, and `cp` it over the journal.
   This is the only place cost figures go into the docx.
8. Do not commit. Do not spawn subagents.

## Final report (short)
Items merged (count), sections touched, footnotes added, usage rows added and the usage-report table, whether the cost table was refreshed, where the backup is, and any item you could not
place or that needs the user's decision. End with whether the next task should start with `/clear`.

Extra instruction from the user: $ARGUMENTS
