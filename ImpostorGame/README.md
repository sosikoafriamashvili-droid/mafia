# ImpostorGame (Paper plugin for Minecraft 26.2)

A social-deduction minigame: 2 impostors, 1 detective (secret), 1 medic (secret), everyone else innocent.
Server-side only: players install nothing (Simple Voice Chat is optional, see below).

## 1. Build the jar
You need **JDK 25** (the same Java your server runs) and either IntelliJ IDEA (free Community edition, it
bundles Gradle) or Gradle installed.

* IntelliJ: File > Open > pick this folder > wait for the Gradle import > open the Gradle panel >
  Tasks > build > **jar**.
* Command line: `gradle jar`

The jar appears in `build/libs/ImpostorGame-1.0.0.jar`. Put it in your server's `plugins/` folder and restart.

If Java is not 25 on your server, change `JavaLanguageVersion.of(25)` in `build.gradle.kts` to match.
If Gradle says it cannot find `paper-api:26.2.build.+`, check https://papermc.io/downloads for the right version string.

### Optional: voice chat for dead players
Dead/ejected players are put in their own isolated Simple Voice Chat group (they hear only each other).
To compile this part build with `gradle jar -PwithVoice` (needs Simple Voice Chat installed on the server).
If it fails to compile, delete `src/main/java/com/impostor/voice/` and build normally; everything else still works,
you would just have to mute dead players another way. The API version in `build.gradle.kts` (`2.6.0`) may need
changing to the newest one listed at https://maven.maxhenkel.de.

## 2. Set up the map (once, as an operator)
1. Build the meeting room: a table with chairs.
2. Stand on each chair, face the table, run **/game addseat**. You need at least as many seats as players.
   (If players float above or sink into chairs, change `meeting.seat-y-offset` in `plugins/ImpostorGame/config.yml`.)
3. Stand in your lobby/spawn and run **/game setlobby** (players are sent there when a game ends).
4. Optional: stand in the middle of your map and run **/game setborder <size>** so nobody can wander off.

Other admin commands: `/game start`, `/game stop`, `/game seats`, `/game clearseats`, `/game clearborder`,
`/game status`, `/game forcerole <player> <role>`.

## 3. Quick testing (do this first!)
`/game start test` uses short timers (15 s safe phase, 15 s discussion, 20 s revive, 20 s detective mark...),
needs only 1 player, and turns off win checks so you can try every feature. Use `/game forcerole <player> <role>`
(before the safe phase ends, or live during a round) to become impostor / detective / medic.
Stop with `/game stop`. You need at least 2 accounts to test fights.

## 4. Playing
`/game start` starts a real game: 10 min safe phase (no PvP, chat open), then roles. There is no round timer: the game ends when the quests are all done (innocents win), both impostors are dead (innocents win), or every non-impostor is dead (impostors win).
Players call meetings with the nether star or `/vote`. Everything is tunable in `config.yml`.

## Things to know
* **Players lose their items when they die** (they vanish, as requested). Use a dedicated map/world,
  or set `clear-inventory-on-start: false` carefully: nothing is restored automatically.
* Text chat is locked outside meetings; whisper commands are blocked (list in config).
* The medic's glow is replaced by: a **tracker compass + action-bar distance/direction** and a **particle column**
  that only impostors receive. (A true through-walls glow for impostors only needs a packet library.)
* Totems of undying are not handled specially.
* Quests: shared by everyone, shown in the sidebar and with `/quests`; counting starts after the safe phase.

## No Java on your PC? Let GitHub build the jar for you
1. Make a free account on github.com and create a new empty repository.
2. Upload everything from this folder (including the hidden `.github` folder; if it doesn't upload, use
   Add file > Create new file, name it `.github/workflows/build.yml` and paste in the file's contents).
3. Open the repository's **Actions** tab, wait for "Build plugin" to finish (a few minutes), open the run
   and download the **ImpostorGame-jar** artifact. Unzip it: the .jar inside is your plugin.
