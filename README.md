# Forever Tabs

Client-side NeoForge 1.21.1 mod that rebuilds the creative inventory from a JSON config.

- Combine any number of mod tabs into one tab, split into sections with banner headers
- Reuse banners that mods already ship (animated sprites/textures) or drop in your own PNGs
- Collapsible headers and a jump-to icon bar (right-click an icon with an item to change it)
- Reorder every creative tab, from the config or an in-game screen
- Hide the original tabs; everything not placed lands in an auto-generated "leftovers" tab
- `/forevertabs reload` applies config and banner changes without restarting

Config lives in `config/forevertabs/` (`tabs.json`, `banners/`, `dump.txt`). See [`src/main/resources/forevertabs/README.txt`](src/main/resources/forevertabs/README.txt) for the full format.

## Download
Modrinth is coming soon. You can download the [Latest Release here](https://github.com/TETRA326/ForeverTabs/releases/latest)

## Building

GitHub Actions builds every push; the jar is attached to each run as an artifact and to every published release.

Locally: `gradle build` with Gradle 8.10+ and JDK 21 (or run `build.bat` on Windows, which downloads Gradle and copies the jar into a Prism instance — edit the `MODS` path at the top first).

## License

MIT
