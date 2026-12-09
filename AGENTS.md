# AGENTS.md

GSit is a Minecraft server plugin (Spigot, Paper, Folia) that lets players sit, lay, crawl and sit on other players.
One plugin jar supports every server version from 1.16 to the newest one.

## Layout

- `core`: the plugin and its public API (`dev.geco.gsit.api`). Compiled against the newest `paper-api` with `--release 16`.
- `mcv/vX_Y`: server-internal (NMS) code for a range of Minecraft versions, package `dev.geco.gsit.mcv.vX_Y`
- `mcv/legacy`: mount event handlers for servers before 1.20.5, compiled against `paper-api` 1.20.4 (Bukkit API only, no NMS)
- `resources`: `plugin.yml` (expanded per platform at build time), `config.yml`, `lang/`
- `build.gradle.kts`: configures all modules, including every `mcv` version module; the modules have no build scripts of their own

## Build

- `./gradlew build` builds the plugin jars: `build/libs/GSit-<version>.jar` (dev) and one per platform in `build/libs/<platform>/`.
- The build must finish without warnings. Deprecation and unchecked warnings are shown in full (`-Xlint:deprecation`, `-Xlint:unchecked`).
- The first build sets up a Minecraft server per version with paperweight (shared cache in `~/.gradle/caches/paperweight-userdev`), later builds reuse them.
- `-PapiOnly=true` only builds `core` and skips every `mcv` module. JitPack uses it (`jitpack.yml`): dependents only need the API.
- `gradle.properties` sets `paperweight.experimental.genSources=false` (no decompiled server sources, much faster setup) and a
  longer cache expiry. Pass `-Ppaperweight.experimental.genSources=true` to get the sources in the IDE.
- Dependency versions are pinned, never use dynamic versions (`+`): each new dev bundle build means a new server setup.

## Version modules (`mcv/vX_Y`)

- The folder name is the **oldest** Minecraft version the code supports, the dev bundle is the **newest** one
  (`v1_18` is compiled against 1.18.1, `v26_3` against 26.4). `VersionService.VERSION_MAPPING` maps the server versions
  in between to the module, `LATEST_VERSION` is the fallback for newer servers.
- `mcv/vX_Y/gradle.properties` configures the module:
  - `mcv.devBundle`: Paper dev bundle version
  - `mcv.java`: JDK for compiling and for paperweight's setup (17 until 1.20.4, 21 until 1.21.11, 25 from 26.1)
  - `mcv.release`: Java release of the classes
  - `mcv.craftBukkitPackage`: only until 1.20.4, where the CraftBukkit package is versioned (`org.bukkit.craftbukkit.v1_20_R3`)
  - `mcv.obfuscated=false`: from 26.1 on. Until 1.21.11 Spigot servers are obfuscated and the classes are remapped to Spigot names (reobf).
- **Source inheritance:** a module only contains the files that changed since the previous version. All other files are
  inherited from the nearest older module that has them (task `inheritSources`): copied to `build/generated/sources/inherited`
  with the `mcv` package and the CraftBukkit package rewritten, then compiled against this module's dev bundle.
  - To change code for some versions only: copy the file into the oldest module that needs the change (take the rewritten
    copy from that module's `build/generated/sources/inherited`) and edit it there. Newer modules inherit the change.
  - To change code for all versions: edit it in the module that owns the file, and check the newer modules that override it.
  - Never edit files in `build/generated`, they are overwritten.
  - Do not add a file to a module if it is identical to the inherited one.
  - To remove inherited files from a module and all newer ones, list them in `mcv.removedSources` of the module
    (comma-separated patterns relative to the module package, e.g. `entity/**`).
- Core loads the module classes by name: `event.PacketHandler`, `util.EntityUtil`, and `entity.SeatEntity` for the
  availability check (`VersionService`, `GSitMain`). Keep these names and constructors.

### Adding a Minecraft version

1. If the newest module still compiles and works with the new version, only add the server version to
   `VersionService.VERSION_MAPPING` and raise the dev bundle of the newest module if needed.
2. Otherwise create `mcv/vX_Y` (X_Y = the new version) with a `gradle.properties`, copy only the files that need changes
   from the previous module's inherited sources, change their package to `dev.geco.gsit.mcv.vX_Y` and fix them.
3. Set `VersionService.LATEST_VERSION` and the mapping, and update the `paper-api` version of `core` if needed.

### Why the version classes are not shared in the jar

Until 1.21.11 every module is remapped to its version's obfuscated Spigot names, so even identical sources give different
bytecode. From 26.1 on, identical bytecode is possible, but the classes reference each other (`EntityUtil` → `Pose`/`Crawl`
→ entities), so a class can only be shared if everything it references is identical too. In 26.1 - 26.3 that applies to
3 classes (about 12 KB). Do not replace version-specific code with reflection to merge modules: the compiler could no longer
check it against each server.

## Compatibility rules

- `core` runs on every supported server: Spigot and Paper 1.16+, and Folia. Use only API that exists on all of them, or
  guard it with a version check (`VersionService.isNewerOrVersion`) or a Paper check (`isPaperServer`), like
  `PaperMessageService` / `SpigotMessageService`. Use the Folia-safe scheduling in `TaskService`.
- Paper deprecates many Bukkit methods in favor of Paper-only ones (`getDescription()`, `ChatColor`, `isOnGround()`, ...).
  The Bukkit methods are still needed for Spigot and old versions: keep them and mark the method or field with
  `@SuppressWarnings("deprecation")`. Only switch to a replacement that exists on every server the code runs on.
- `mcv` code also runs on Spigot servers of its versions, so Paper-only API is not available there either.
- Mount events: `MountEventHandler` (core, 1.20.5+), `TransitionMountEventHandler` (1.20.3 - 1.20.4) and
  `SpigotMountEventHandler` (older), both in `mcv/legacy`. `GSitMain.setupEvents` picks one by server version.

## Code style

- 4 spaces, no space between a keyword and its parenthesis: `if(`, `for(`, `catch(`.
- Short methods on one line: `public boolean isAvailable() { return available; }`
- A blank line after the class declaration and before the closing brace of a class.
- Every file ends with a newline.
- Comments only where the code cannot say it.
