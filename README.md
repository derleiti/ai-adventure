# AI Adventure Prototype

Open-Source AI gaming prototype. Start it and experience a random adventure together with AI. D&D-style text-based fights, scene images, AI companion and enemies, conversations instead of menus.

## Architecture
- Fast LLM: active speaking, dialog, companion voice, combat commentary.
- Large slow LLM: game master, storyline, world generation, asset prompts, enemy strategy, asynchronous.
- Companion AI: own fast model, fights autonomously within the rules.
- Player: acts manually or autopilot with intervention anytime.
- Image model: NVIDIA NIM FLUX.1 schnell or FLUX.2 Klein via API, cached scene images, placeholder fallback.
- Android fullscreen interface: scene image background, story/combat overlay, microphone, inventory, health/mana, initiative, visible W20 rolls.

## Rules
State machine is truth. Dice and damage come from code, not from the model. LLMs narrate and decide within the rules.

## Build
Android app source in `app/`. Current APK in `releases/` after build. No secrets in code, provider configuration via environment/settings.

## License
To be decided before first release. No secrets committed.
