<div align="center">
  <h1>Fidorial</h1>

  <p>
    <em>A Minecraft server written from scratch in Java — no Mojang code, no fork.</em><br/>
    <em>Fidorial is an independent project, not affiliated with, associated with, or endorsed by Mojang Studios or Microsoft. Minecraft is a trademark of Mojang Studios, owned by Microsoft.</em>
  </p>

[![Minecraft](https://img.shields.io/badge/Minecraft-26.4_pre--release_2-purple.svg)](https://github.com/Euphillya/Fidorial)
[![Java](https://img.shields.io/badge/Java-25+-orange.svg)](https://www.oracle.com/java/)
[![Licence](https://img.shields.io/badge/license-MIT%20%2F%20GPLv3-blue)](LICENCE.md)
[![Servers](https://img.shields.io/endpoint?url=https%3A%2F%2Ffaststats.dev%2Fapi%2Fshields%2Ffidorial%3Fmetric%3Dservers&style=flat)](https://faststats.dev/project/fidorial)
[![Downloads](https://img.shields.io/endpoint?url=https%3A%2F%2Ffaststats.dev%2Fapi%2Fshields%2Ffidorial%3Fmetric%3Ddownloads&style=flat)](https://faststats.dev/project/fidorial)

[Documentation](https://www.fidorial.moe/) • [Discord](https://discord.gg/uUJQEB7XNN) • [Français](readme.fr.md)

[![Servers & Players](https://faststats.dev/embed/default:d01e30ea-8ddc-40f6-b773-24d369336950:servers-and-players.svg?w=960&h=340&theme=dark)](https://faststats.dev/project/fidorial/minecraft-plugin)

</div>

---

Fidorial is built on a regionized, multithreaded foundation designed from day one for people who want to
modify the game. There is no Forge, no Fabric, no Mixin: plugins observe **events** and replace **services**,
so a plugin can swap an entire subsystem without patching a single line of server code.

> ⚠️ **Early stage.** Gameplay coverage is still partial and everything can change, including the plugin API.

## Features

**Protocol & network**

- Hand-written implementation of Minecraft **26.4 Pre-Release 2** (protocol **1073742174**): handshake, status, login,
  configuration, play
- Mojang authentication, packet encryption and compression; offline mode for testing
- Velocity modern forwarding (`proxy-mode=VELOCITY`)
- Netty with epoll, kqueue and optional io_uring transports

**World**

- Multiple worlds, Anvil persistence (region files, NBT), asynchronous chunk loading and streaming around players
- Noise-generated overworld: terrain modeled by density functions, multi-noise biomes, aquifers, surface rules, sculptors, ores, trees, plants, geodes, concretions, crevasses, and ice; plugins query it via the `NoiseTerrains` service or provide their own `WorldGenerator` (developed with Claude AI, the complete algorithm is derived from minecraft.wiki but is not the same as in vanilla). No structures will be added to Fidorial due to copyright reasons. If you wish to add any, you must create a datapack yourself.
- Block placement and breaking, block entities, containers, ender chests, chests (trapped and copper ones
  included) joining into large chests, and barrels of 1 to 6 rows set per world (choosing the rows is inspired by
  Purpur), with comparators and loot tables, explosions
- Water and lava simulation: sources, downward-first flow, per-fluid drop-off, obsidian and cobblestone interaction
- Block and sky light engine
- Redstone: dust, torches, repeaters, comparators, observers, levers, buttons, lamps, doors, pistons and sticky
  pistons (slime and honey blocks, quasi-connectivity, block dropping) and more, in vanilla update order; [Alternate Current](https://github.com/SpaceWalkerRS/alternate-current) can drive the dust instead,
  per world (`redstone.dust-implementation` in the world configuration), and plugins observe or cancel what redstone
  does through events
- Day/night cycle and vanilla-style weather, both persisted in `level.dat`

**Entities & gameplay**

- ~90 entity types with their variants and metadata, spawnable with `/summon`
- Goal-based AI (stroll, panic, tempt, follow parent, melee attack, break door…) with A\* pathfinding on a dedicated
  worker pool
- Combat: damage, knockback, death, respawn, PvP switch
- Four game modes, creative inventory, per-player persistence of inventory, ender chest and player data
- Ender chests of 1 to 6 rows chosen by permission (`fidorial.enderchest.rows.<one…six>`, inspired by Purpur), the
  rows a player no longer sees cleared or kept as configured
- Chat, boss bars, sounds, and translations (`en_us`, `fr_fr`)

**Platform**

- Folia-inspired regionized scheduler: the world is split into independent regions (32×32 chunks by default,
  configurable with `threading.region-section-shift`), each ticking at 20 TPS on its own thread
- Brigadier commands, in game and in an interactive console with completion and highlighting: `/gamemode` (`/gm`),
  `/weather` (`/w`), `/time`, `/gamerule`, `/summon`, `/tps`, `/tpsbar`, `/op`, `/deop`, `/bossbar`, `/stop` (`/s`)
- Permission system with operator list and plugin-declared nodes
- Plugin API based on JPMS modules, with [Adventure](https://docs.advntr.dev/) for all text
- Scenario test harness running against a real server
- Pseudonymous metrics via [FastStats](https://faststats.dev/project/fidorial/minecraft-plugin)

## Getting started

Requires **Java 25** or newer. Fidorial builds with [jpm](https://github.com/java-package-manager/jpm), currently
the canary build `0.7.1-55b3276` (jpm's main branch, which has fixes no release has yet); jpm installs the JDK itself:

```bash
curl -fsSL https://github.com/java-package-manager/jpm/releases/latest/download/install.sh | JPM_VERSION=0.7.1-55b3276 sh
git clone https://github.com/Euphillya/Fidorial.git
cd Fidorial
jpm build
java -jar fidorial-server/dist/Fidorial-*.jar
```

## Writing a plugin

The API is published on [repo.euphyllia.moe](https://repo.euphyllia.moe) and provided by the server at runtime:

```kotlin
repositories {
  maven("https://repo.euphyllia.moe/repository/maven-public/")
}

dependencies {
  compileOnly("fr.fidorial:fidorial-api:26.4-snapshot-7-build.+")
}
```

## Project structure

| Module                        | Purpose                                                                                       |
|-------------------------------|-----------------------------------------------------------------------------------------------|
| `fidorial-api`                | Public API: events, services, plugins, commands, entities, scheduler, registries, world types |
| `fidorial-auth`               | Mojang session service and encryption utilities                                               |
| `fidorial-server`             | The server itself: network, protocol, world, entities, AI, commands                           |
| `fidorial-registry-generator` | Generates registries and packet catalogs from the vanilla data reports (`jpm run generate-registries`) |
| `fidorial-bootstrap`          | The launcher at the root of the release jar: downloads the libraries, then starts the server  |
| `fidorial-annotation-processor` | Compile-time annotation processors                                                          |
| `fidorial-test-plugin`        | Reference plugin exercising the API (custom generator, commands, scenario tests)              |
| `fidorial-build-tools`        | Classpath of the code-quality scripts (ErrorProne, Spotless steps, SpotBugs); `scripts/` holds the build scripts |

`fidorial-build-tools` and `fidorial-registry-generator` are isolated modules: each is resolved on its own, so
their dependencies never change the server's. Mojang's Brigadier is patched for Adventure interop
(`fidorial-server/patches/com.mojang_brigadier.patch`).

Plugins should only import from `fidorial-api`. Needing something out of `fidorial-server` is a gap in the
API — please open an issue.

## Development

```bash
jpm build                                    # every module, and fidorial-server/dist/Fidorial-<version>.jar
jpm test                                     # scenario tests against a real server, with the test plugin
(cd fidorial-server && jpm run server)       # run a dev server in fidorial-server/run (deploys the test plugin)
jpm run format                               # format; `jpm run format --check` is what CI enforces
jpm run lint                                 # ErrorProne + NullAway
jpm run spotbugs                             # SpotBugs, report in fidorial-server/.cache/reports
jpm run generate-registries                  # regenerate the registry sources and datasets
```

CI builds on JDK 25, checks formatting, runs the tests, ErrorProne and SpotBugs and publishes the server jar: a prerelease on every push
to `master`, a stable release on `v*` tags.

## Contributing

Contributions are open to everyone — code, testing, documentation or ideas. Pull requests and issues are
welcome on [GitHub](https://github.com/Euphillya/Fidorial), and discussion happens on
[Discord](https://discord.gg/uUJQEB7XNN).

## License

MIT © 2026 Euphyllia Bierque, except `fidorial-server`, licensed under the GPLv3: see [LICENCE.md](LICENCE.md).
