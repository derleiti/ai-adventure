# Autopilot Gamemaster Inference Guideline Manifest v1

The gamemaster LLM proposes a declarative JSON manifest with each
generated dungeon. The validator (`Manifest.java`) accepts only known
fields with capped values; the state machine executes. No arbitrary
code, no mechanic numbers as truth, no secrets. Unknown fields are
dropped. Every accepted entry is journal-visible.

Manifest fields: `manifest_version`, `timers[{label,rooms,hook}]`,
`encounter_hooks[{type,in_rooms,person,goal}]`, `world_flags[]`,
`loot_bias`, `trader_bias`, `element_bias`. Hook types, flags, bias
categories and elements are closed enums (see `Manifest.guideline()`).
The gamemaster receives a curated read-only snapshot
(`Manifest.snapshot`) — party, HP/mana, quest, supplies, resistances,
active flags — never tokens or raw saves.

## Mechanics shipped with it

- Consumable caps: heal potions 50, mana potions 50, lockpicks 7.
  Overflow is sold visibly for gold, never silently destroyed.
  Lockpicks are buyable at Mira and drop from enemies; a failed
  lockpick attempt consumes one, success keeps it.
- Segmented party HP and mana bars: one segment per member, width
  proportional to the maximum, black dividers, names and values.
- Progression: max HP/mana grow at milestones (victory, boss,
  dungeon, negotiation, lockpick, secret), capped per dungeon.
  Corridor: 30 HP at start, roughly 100 HP after four dungeons.
  Mana resets to full after victory and agreement, never after
  fleeing. HP does not full-heal after battle. Special attacks gain
  synergy damage per living companion; skills cost mana, combat
  scrolls do not.
- Elements fire/ice/arcane/water/air/shadow/poison/thunder.
  Resistances build up over gear specials, capped at 60%. Enemy
  elements are visible in the enemy line; enemies resist their own
  element.
- Item stats act on dialogue (amulet/Charisma) and lockpicking
  (weapon/Lockpick). Loot power scales with dungeon depth and
  chapter; trader tiers improve with depth.
