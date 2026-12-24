# Titanoboa for Fossils and Archeology

An unofficial addon for Fossils and Archeology: Revival on Minecraft 1.20.1 (Forge).

## Installation

Install F&A 10.0.0.4 and its dependencies, then put the addon jar in `mods/` on the client and server.
Back up existing worlds before moving from F&A 9 to 10.

## Hatching a Titanoboa

Look for a skull or vertebra in fossil blocks. The Analyzer can extract Titanoboa DNA from either bone,
tar fossils, frozen meat or Titanoboa meat. Use the Culture Vat to grow an egg.

A redstone signal powers an entire connected Heated Platform. Place the egg on it to keep it warm.
After hatching, check the Dinopedia for the snake's diet and mood.

## Development

Use JDK 17 and the Gradle wrapper. On Windows, run these commands from the project root.

```powershell
.\gradlew.bat runClient
.\gradlew.bat runClient -Pshaders
.\gradlew.bat runGameTestServer
.\gradlew.bat build
```

The client uses `run/`. Check the server log for the number of required tests passed, since Gradle
can finish successfully even if Forge fails to load a mod. Distribute the jar in `build/libs/` without
the `-unobfuscated` suffix.

To check the adult textures in game, summon each variant separately.

```mcfunction
/summon fossil:titanoboa ~ ~ ~ {Albino:1b,Age:240000}
/summon fossil:titanoboa ~ ~ ~ {Melanistic:1b,Age:240000}
```

Forge loads the addon as `fossilsaddon`. Content uses the `fossil` namespace so F&A can find
the species and its items. Edit the model in [Blockbench](art/titanoboa/titanoboa.bbmodel).
The Gradle build generates the GeckoLib geometry. Keep the slice lengths in sync with
[SnakeSpine](src/main/java/com/fossilsaddon/entity/SnakeSpine.java).

## Credits

[Fossils and Archeology: Revival](https://github.com/TeamFossilsArcheology/FossilsArcheologyRevival)
licenses its code under MIT and reserves rights to its models and textures.

The [snake recordings](art/titanoboa/sounds/SOURCES.txt) and
[flute recordings](art/charmer_flute/original_sounds/SOURCES.txt) are CC0.
