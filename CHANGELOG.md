# Changelog

## 1.0.2

- Groups of Titanoboas cost the server less than half of what they did: 50 of them went from about 16 ms to 7 ms per tick in our test.
- The Charmer's Flute no longer goes silent after playing with the volume at zero or reloading resources.
- Prey from the Live Prey Feeder can no longer be sheared or milked.
- Breaking a Live Prey Feeder returns the unused DNA stored in it.
- Megalania, Sarcosuchus, Postosuchus, Dimetrodon and Edaphosaurus now rest on heated platforms for one to two minutes instead of getting up early.
- Titanoboa only gives up on food it cannot reach after 30 seconds in a row, instead of adding up separate waits.

## 1.0.1

- Titanoboa DNA no longer comes out of Megalania remains, only out of fossils that mix several species.
- Titanoboa no longer sinks into blocks that are not full height, such as mud, and can climb out of them.

## 1.0.0

Initial release for Minecraft 1.20.1 and Fossils and Archeology: Revival 10.0.0.4.

- Added Titanoboa, including albino and melanistic variants, a display skeleton and a Dinopedia entry.
- Added skulls and vertebrae to fossil drops, DNA extraction in the Analyzer and egg production in the Culture Vat.
- Added the Heated Platform, Live Prey Feeder, Titanoboa Shed Skin and Charmer's Flute.

### Fixes and compatibility

- Hatchlings and adults can surface for air while following the Stay order underwater.
- Breeding pairs can make contact anywhere along the body, so they no longer need to circle each other to meet head to head.
- Heated platforms no longer heal weakened reptiles during taming.
- Loading older saves preserves Titanoboa age, sex, albino coloration and health. Legacy `fossilsaddon` IDs map to the `fossil` namespace.
- The Gradle wrapper is executable on Linux and macOS.
