# J.A.R.V.I.S (Fabric, Minecraft 1.20.1)

Craft and wear the **J.A.R.V.I.S Glasses** (helmet slot) to switch on an Iron Man style HUD.

## HUD panels
- **Terrain scan** (top-left): minimap with coordinates, biome and facing. Dots show mobs: red hostile, blue animals, yellow villagers/players.
- **Environment scan** (left): light level, day/night, biome, nearest mob and its distance.
- **Player status** (top-right): armor points, potion effects, hotbar contents.
- **Target scan** (center): look at any mob (up to 64 blocks, blocked by walls) to see its name, hostile/neutral/passive, health, distance and coordinates.

Press **H** to toggle the HUD (rebindable in Controls > J.A.R.V.I.S).

## Recipe
```
G G G      G = gold ingot
P I P      P = glass pane, I = iron ingot
```
Also found in the creative Tools tab.

## Build
Requires **JDK 17**.

```bash
# one time, if the repo has no Gradle wrapper yet (needs Gradle 8.5+ installed):
gradle wrapper --gradle-version 8.5

./gradlew build          # jar ends up in build/libs/
./gradlew runClient      # launch Minecraft with the mod
```

Tip: you can instead copy `gradlew`, `gradlew.bat` and the `gradle/` folder from a project made at
https://fabricmc.net/develop/template and commit them.

The GitHub Action in `.github/workflows/build.yml` builds the mod on every push and uploads the jar.

## Put it on GitHub
```bash
git init
git add .
git commit -m "J.A.R.V.I.S mod: glasses + HUD"
git branch -M main
git remote add origin https://github.com/<your-user>/jarvis-mod.git
git push -u origin main
```

## Project layout
```
src/main/java/com/jarvis/
  JarvisMod.java                 registers the glasses item
  item/                          glasses item + zero-protection armor material
  client/JarvisClient.java       keybind + HUD hookup
  client/hud/JarvisHud.java      all HUD panels and target scan
  client/hud/Minimap.java        minimap texture + mob dots
src/main/resources/
  assets/jarvis/...              item model, icon, lang
  assets/minecraft/textures/models/armor/jarvis_layer_1.png   glasses worn on the face
  data/jarvis/recipes/           crafting recipe
```

## Notes
- Add a `LICENSE` file before publishing.
- Textures are generated pixel art based on your reference; swap the PNGs for hand-drawn ones any time.
