# Threaded Chunks (Fabric, MC 1.21.1)

What it does:
1. **All cores:** sets `max.bg.threads` = CPU core count (vanilla uses cores - 1).
   Minecraft's own background pool does chunk generation/loading with it.
   Override with JVM arg `-Dmax.bg.threads=N`.
2. **Look-ahead preload:** when a player moves fast, chunks ahead of them
   (beyond view distance) are loaded early. Tickets expire after ~15s.

Build: `gradle build` (Java 21, Gradle 8.8+) or push to GitHub, Actions builds it.
Jar: `build/libs/`. Put it in `mods/` with Fabric API.
