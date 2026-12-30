# Follow-ups

Nits from reviews (see CLAUDE.md, Workflow, review loop). Each item names the review it came from. Delete an item when it
is done.

## Review of cf891cf0f..019896ec6 (2026-12-30, Phase 3)

- [ ] DECISIONS.md, accepted residuals ("rules 5 and 7" line): add rule 9. ArchUnit cannot see an integration class that
      loads a platform class by name (`Class.forName("VASSAL.touch.platform.linux...")`) or a `META-INF/services` file,
      so rule 9 has the same blind spots as rules 5 and 7.
- [ ] DECISIONS.md, the layer-rules / threat-model entry (Phase 3): add "What the recognizer guarantees when a handler
      throws" to its **Depends on**, because item 5 relies on it.
- [ ] `endMulti` reordering in cf891cf0f: no test can tell the old order from the new (a stale `kind` is only read in
      MULTI, and `enterMulti` resets it). The commit is already made; when this branch goes into a PR, say in the
      description that this change is for consistency and fixes no bug a user could see.

## Replay test of the Phase 1 captures (2026-12-30, after Phase 3)

- [ ] A quick two- or three-finger tap can become a small `Pinch` (xorg150 step 7: scale 1.05 after 40 ms). Decide in
      Phase 4 or 6 whether integration ignores a pinch whose scale stays close to 1.0, or whether `pinchMinSpanChangePx`
      should grow. When it changes, `GestureReplayTest.step7ThreeFingerTapGivesNoSingleFingerGesture` must be updated.
- [ ] When the Linux Tier 2 (XI2) source exists, run it against the same takes on hardware and compare with the replay.
