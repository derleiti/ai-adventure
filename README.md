# AI Adventure

An endless Android text RPG with Brumo the bear, a travelling camp and a game master that can improvise. Pick a setting, recruit a party and see how far you get on one life.

[Download the signed Android APK](https://github.com/derleiti/ai-adventure/releases/latest/download/ai-adventure.apk) · [Release notes](https://github.com/derleiti/ai-adventure/releases/latest) · [Source for v0.9.2](https://github.com/derleiti/ai-adventure/tree/v0.9.3)

## Install or update

Android 8.0 or later is required. For a first install, download `ai-adventure.apk` from the official GitHub release. Android may ask you to allow installation from the app that opened the file.

Already playing? Tap **⚙ → Game settings → Check for updates**. Choose **Download**, then confirm installation in Android. Keep the existing app installed. Use **Export adventure** for a separate backup and **Import adventure** to restore it.

To get an automatic update notice, enable **Check GitHub for updates automatically when opening the game** in Game settings and save. This option is off by default. When enabled it checks release metadata at most once per 24 hours while the app opens or resumes. It does not download the APK or open Android's installer; those still require your action.

The updater checks stable version tags, build number, package name, download size, SHA-256 and signing certificate. A debug build can have a different signature. If Android rejects an update, export your save before changing installations.

## Your first run

1. **Choose a world.** Start in dark fantasy, cyberpunk or a setting of your own. The same rules govern combat and scoring in every setting.
2. **Fight or talk.** Tap Attack, Defense or Heal for a situational choice. Swipe for manual skills and scrolls. You can speak to your party and negotiate even during a fight. A peaceful boss encounter opens camp too.
3. **Watch the bars.** Energy recovers quickly. A partly powered cast is weaker and an exhausted caster can fizzle. Potions restore 35–45% of maximum health or mana, limited by what the recipient is missing.
4. **Build a crew.** Manage up to five active characters in Camp. Keep other recruits in reserve. Allies can help with cooking, scouting, healing and research. Accept a visitor’s request to start a quest in the current adventure.
5. **Research a skill.** Spend camp experience and gold on one project at a time. Complete ten rooms to finish it. Equip two attack, two defense and two healing skills across the party. Swap the rest in Camp.
6. **Keep moving.** Find equipment and sets, sell surplus loot, pick locks and search for secrets. Each cleared dungeon leads to a harder one. Death ends the run, including when optional autopilot is active.

**At Jorin’s fire in 0.9.2** you can hear one tale per visit. Gain one Camp XP until the cap. A Charisma result of 12 or more also earns a healing potion. A full potion stack converts the extra into gold. You can still chat, hire a companion or end the dialogue.

## What the AI controls

The game master proposes encounters, world events and descriptions. The Java engine validates proposals, rolls dice, applies damage, handles loot and cooldowns, and records results in the journal and save. Numbers typed into a conversation cannot grant rewards.

Game settings let you choose dialogue and game master models from the TriForce free catalog. Model availability depends on service health and quotas. Reported model tasks help rank choices when supplied by the server. Local tables and fallback dialogue keep play available offline.

Online AI sends game context and messages to TriForce for processing. Avoid putting private information in prompts. Online rankings, model discovery and update checks use network access. Local saves can be exported independently.

## Build and test

For the version described here, check out the release tag. The default branch may contain older gameplay code.

```sh
git clone --branch v0.9.3 https://github.com/derleiti/ai-adventure.git
cd ai-adventure
bash tools/test_java.sh
gradle :app:assembleDebug
```

Use JDK 17, Gradle 8.7 and the Android SDK with platform 34. Set `ANDROID_HOME` to the SDK directory. The Java test runner downloads a checksum-pinned JSON dependency. The debug APK is written to `app/build/outputs/apk/debug/`.

The Android engine lives in `app/src/main/java/me/ailinux/adventure/`. The Python reference engine is in `core/`. Release builds require the scoped app credential injected by CI. Never commit credentials or signing material. The release workflow checks permissions, bundled assets and launcher icons before signing.

## Licensing

The project has not selected a source code license. See [the licensing notice](LICENSE.md) for scope and asset credits.

See [asset credits and licenses](ASSETS-LICENSE.md) for the music, sound effects, backgrounds and launcher icon.
