# Post-RC1 gameplay backlog

Recorded 2026-12-15 from Markus' feedback, relayed by Brumo.
Planning only. No changes to the RC1 APK (0.6.6 / build 36).
Candidate SHA256: 73d70de1c561b696a140fa5b4404ec0c684890b23a8823511cae83dcc870b7c8.
G09 hardware acceptance and G10 owner approval remain open.
Implementation starts on a separate development branch for the next version;
new APKs require fresh build, regression, signature and hardware verification.
Priorities below are proposed engineering order, not claims of implementation.

## P0 — Preserve music and audio quality (cross-cutting)
Markus explicitly likes the existing music. Preserve the six tracks and
current playback behavior; do not replace or remix them as part of this work.
Acceptance: existing tracks remain byte-identical; scene transitions and
volume/mute controls work as before. New equipment feedback must not restart
music, drown it out or ignore mute settings.
Tests: asset integrity, transitions, repeated equip, mute/volume, device audio.

## P1 — Scrollable event journal with follow mode
Keep the journal scrollable and existing combinable category filters.
When at the bottom, append visible new events and automatically follow.
When the player scrolls back, preserve their reading position and display
a tappable "New events (N)" indicator. Tap it or Latest to resume following
and jump to the bottom. Genuine newly appended events matching the selected
filters count once by stable event identity; redraws, stat refreshes and
filtered-out events do not trigger jumps or increase the counter.
Acceptance: no forced scroll while reading history; no duplicated entries;
latest visible entry is reachable with one tap; category filter behavior
and journal persistence preserved.
Tests: append at bottom, append while reading, redraw, repeated same event,
filter changes, rapid combat/loot burst, rotation and reopen.

## P1 — Equipment profile preview and stat comparison
Show before/after party and affected-member stats for Offensive, Defensive
and Balanced using the same equipment selection logic as actual apply.
Include signed deltas for relevant game stats and item/slot changes.
Preview is read-only; Apply commits the exact preview if inventory is still
unchanged, otherwise regenerate preview and ask for confirmation again.
Acceptance: no item loss, duplication or mutation during preview/cancel;
before equals actual equipped state, after equals actual committed state;
same inventory and profile produce deterministic results.
Tests: each profile, ties, empty inventory, full five-member party, unique
items, repeated switches, stale preview and save/reload.

## P1 — Explicit equipment feedback
On successful committed equipment changes, show concise equipped feedback
and optionally use an existing suitable SFX, respecting audio settings.
No-op is clearly labelled; failure gives an actionable explanation and
leaves state unchanged. Never signal success before commit/persistence.
Acceptance: apply, individual swap, no-op and failure distinguishable;
no duplicate sound or message on redraw, and music remains uninterrupted.
Tests: success, no-op, insufficient inventory, stale state, save failure,
mute, repeated taps and restart.

## P2 — Sell surplus plunder safely (depends on profile preview)
Compute the protected set as all currently equipped items plus all inventory
items selected by each of the three profile plans against the same snapshot.
Use stable item identities, not names or rarity alone. Keep ambiguous items
protected if any profile cannot be evaluated reliably. Show sale candidates,
item count, per-item price and total gold before explicit confirmation.
At confirmation revalidate inventory, all protected sets and prices; changed
state invalidates the preview. Commit inventory and gold atomically; cancel
does not mutate either. Recompute profiles against remaining inventory and
verify the protected plans remain feasible before committing.
Acceptance: zero equipped/profile-required items sold; exact gold credited
once; empty surplus handled; no accidental sale or silent failure.
Tests: shared profile items, identical names/different IDs, ties, full party,
no surplus, stale sale preview, repeated confirmation, interrupted save,
restart and regression for item/gold conservation.

## Release acceptance
Keep existing RC1 immutable. Next version needs explicit version bump,
automated positive/negative/regression tests, signed artifact and Pixel
acceptance. Brumo reviews each acceptance criterion and reports reproducible
findings; Markus decides any changes to sale policy or presentation and
release approval. No public release is authorized by this backlog.
