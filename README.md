# AI Adventure Prototype

Open-Source AI gaming prototype. Start it and experience a random adventure together with AI. D&D-style text-based fights, scene images, AI companion and enemies, conversations instead of menus.

## Architecture
- Fast LLM: active speaking, dialog, companion voice, combat commentary.
- Large slow LLM: game master, storyline, world generation, asset prompts, enemy strategy, asynchronous.
- Companion AI: own fast model, fights autonomously within the rules.
- Player: acts manually or autopilot with intervention anytime.
- Image model: NVIDIA NIM FLUX.1 schnell or FLUX.2 Klein via API, cached scene images, placeholder fallback.
- Android fullscreen interface: scene image background, story/combat overlay, microphone, inventory, health/mana, initiative, visible W20 rolls.

## Game (Slice 1.6)
Endless dungeon: clearing the throne room opens the next Ebene (new theme,
scaled enemies, fresh loot) instead of ending the game. Death ends the run;
a new run rolls new assets from a new seed. Every kill drops loot rolled by
the gamemaster tables in the state machine: gold, healing/mana potions, and
equipment (weapon/armor/amulet) in four rarities with special properties
that are real mechanics (lifesteal, thorns, luck, mana flow, honey blessing).
Better gear auto-equips and changes damage/armor class/max mana; the rest
goes to the loot bag to equip or sell. Negotiation also yields loot, and the
bone key opens a secret chest in the treasure room.

## Rules
State machine is truth. Dice, damage and loot come from code, not from the model. LLMs narrate loot dramatically but never invent stats.

## Build
Android app source in `app/`. Current APK in `releases/` after build. No secrets in code, provider configuration via environment/settings.

## License
To be decided before first release. No secrets committed.
