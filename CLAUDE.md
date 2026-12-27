# CLAUDE.md — SlashLoot

Server-side per-player loot mod. **Fabric + NeoForge, plus Forge on 1.20.1.** **No custom blocks.** **No client install required** on a dedicated server; for singleplayer/LAN it goes in the player's own `mods/` (the integrated server). A vanilla-compatible per-player loot mod.

**Never name other mods (in particular other per-player loot mods) in anything in this repo: code, comments, docs, changelog, release notes, commands, file names.** Owner rule. Say "another per-player loot mod" or "block-swap mods".

## Why this exists

Block-swap per-player loot mods achieve per-player chests by swapping vanilla blocks for custom chest-block variants. That breaks vanilla compatibility and requires clients to install the mod. SlashLoot does the same job by intercepting two vanilla code paths server-side — the chest stays a `minecraft:chest` and vanilla clients connect normally.

## How it works

1. **Mixin** `RandomizableContainer#unpackLootTable` (and `ContainerEntity#unpackChestVehicleLootTable`) → cancel the vanilla loot roll. The chest's `LootTable`/`LootTableSeed` NBT tags persist forever; the world container stays "unrolled."
2. **Loader event on player right-click** → look up or roll a personal container from a per-dimension `SavedData`, then `openMenu(...)` a vanilla `ChestMenu` backed by it.
3. **Decorated pots (1.20.5+)** have no menu: `handler/PotHandler` drops the player's own roll at the pot on a break attempt (cancelled in survival), an empty-hand right-click, or their projectile (`MixinDecoratedPotBlock`). The pot never breaks in survival. A pot copy is a 1-slot container in the same `blocks` map; present-but-empty means "already claimed", so the save format is unchanged.

Per-player seed: `XOR(containerSeed, player.uuid.msb, rotL(player.uuid.lsb, 17))` — deterministic, so re-opening shows what you left.

Persistence: `world/<dim>/data/slashloot.dat`. Two maps inside: `blocks` (keyed by packed `BlockPos`) and `entities` (keyed by entity UUID).

**`SlashLootCore.LEGACY_ID` (`"slashlootr"`) is not a leftover — do not rename it.** Releases up to
0.3.3 used that id for the mod, `config/` file and save file. `SlashLootConfig#load` and
`SlashLootState#get` use it to carry an existing server's config and stored loot over to the
`slashloot` names. The save migration registers a *copy* under the new id; sharing the old object
leaves the new file unwritten (see `docs/ARCHITECTURE.md` § A note on names).

### `core/Handling` is the single decision point

**Both the mixins and the interaction handlers ask `Handling` and nothing else** whether a container
is ours. That is not a style choice — it is the fix for the two worst bugs in 0.1.x, where the mixin
cancelled the vanilla roll for containers the handlers then refused to serve, leaving them
permanently empty. A `VANILLA` verdict means the mixin does not cancel and the container behaves as
if SlashLoot were absent.

**If you add a new container type or a new skip condition, it goes in `Handling`.** Never add a
condition to a handler or a mixin alone.

`Handling` runs from `unpackLootTable`, which hopper polling reaches repeatedly, so it must stay
side-effect free and must never force-load a chunk.

## Build

Java 21 for the 1.20.x–1.21.x bands (Java 17 target for Band A). Bands G, J, K and L (26.x) need JDK 25 via their own wrappers.

```bash
export JAVA_HOME="/c/Users/slash/AppData/Roaming/PrismLauncher/java/java-runtime-delta"
export PATH="$JAVA_HOME/bin:$PATH"
./gradlew buildAll                        # all 27 band/loader JARs → build/release/
./gradlew :versions:1.21.1-fabric:build   # single Fabric band
./gradlew :versions:1.21.1-neoforge:build # single NeoForge band
./gradlew build26                         # quarantined Band G (26.1.x, both loaders)
./gradlew build262                        # quarantined Band J (26.2.x, both loaders)
./gradlew build263                        # quarantined Band K (26.3.x, both loaders)
./gradlew build264                        # quarantined Band L (26.4.x, both loaders)
```

Verify Prism's JDK still aliases as `java-runtime-delta` (Prism rotates these — check `ls ~/AppData/Roaming/PrismLauncher/java/` if Gradle complains about the toolchain).

## Layout

One shared source tree, composed per band. **There are no per-band copies of the mod logic** —
a fix is written once.

```
SlashLoot/
├── common/                     SeedDeriver — plain Java, no MC types
├── mc-src/                     ALL shared mod logic, ONE copy (bands B–G)
│   └── src/main/java/dev/blockacademy/slashloot/
│       ├── SlashLootCore.java         boot(LoaderBridge)
│       ├── loader/LoaderBridge.java    the ONLY Fabric/NeoForge seam
│       ├── core/Handling.java          THE decision function (read this first)
│       ├── core/LootContainerBase.java dirty tracking + open/close delegation
│       ├── core/LootChestMenu.java     reports the world container to vanilla's opener recheck
│       ├── core/{ContainerKind,LootRoller,OpenSoundFx,DebugLog}.java
│       ├── handler/{ContainerInteraction,EntityInteraction,Pot,Cleanup}Handler.java
│       ├── command/SlashLootCommand.java
│       ├── config/SlashLootConfig.java
│       ├── store/{PlayerLootEntry,LootImport}.java
│       └── mixin/{MixinRandomizableContainer,MixinContainerEntity,MixinEntityRemoved,MixinDecoratedPotBlock}.java
├── compat/                     per-generation seams, a few dozen lines each
│   ├── ids-location/           ≤1.21.10  ResourceKey#location(), hasPermission(2)
│   ├── ids-identifier/         ≥1.21.11  ResourceKey#identifier(), Commands.hasPermission
│   ├── vehicle-legacy/         ≤1.21.1   ContainerEntity#getLootTable
│   ├── vehicle-container/      1.21.2+   #getContainerLootTable
│   ├── vehicle-moved/          ≥1.21.11  + vehicle.minecart / vehicle.boat packages
│   ├── store-nbt/              ≤1.21.4   SavedData.Factory + CompoundTag
│   ├── store-codec/            ≥1.21.5   SavedDataType + Codec
│   ├── savedtype-string/       ≤1.21.11  SavedDataType(String, …)
│   ├── savedtype-id/           ≥26.1     SavedDataType(Identifier, …)
│   ├── open-player/            ≤1.21.8   Container#startOpen(Player)
│   ├── open-containeruser/     ≥1.21.9   Container#startOpen(ContainerUser)
│   ├── args-brigadier/         ≤26.3     Brigadier StringArgumentType as a command argument
│   └── args-serializable/      ≥26.4     net.minecraft.commands.arguments.StringArgument
├── loader-fabric/              FabricBridge + entrypoint + fabric.mod.json
├── loader-neoforge/            NeoForgeBridge + @Mod entrypoint + neoforge.mods.toml
│   └── variants/break-*/       NeoForge-only axis: BreakEvent moved at 26.1
├── gradle/fabric-band.gradle   composes a Fabric band from each band's variant list
├── gradle/neoforge-band.gradle same, for NeoForge
└── versions/
    ├── 1.20.1-fabric/          Band A — SELF-CONTAINED FORK (see below)
    ├── 1.20.1-forge/           Band A on Forge: Band A sources + ForgeBridge, mods.toml (legacyforge)
    ├── <band>-<loader>/        build.gradle + gradle.properties only
    ├── 26.1.2/                 Band G — quarantined composite, band-fabric + band-neoforge
    ├── 26.2/                   Band J — same shape, forked from 26.1.2
    ├── 26.3/                   Band K — same shape, forked from 26.2 (Gradle 9.6, Loom 1.17)
    └── 26.4/                   Band L — same shape, forked from 26.3 (Gradle 9.9, Loom 1.20)
```

`mc-src/` names no loader type. The single seam is `loader/LoaderBridge` — six hooks (use-block,
use-entity, register-commands, break-attempt, block-break, server-tick) plus the config directory —
which each loader entrypoint implements and hands to `SlashLootCore.boot(...)`. Break-attempt is the
cancellable one (Fabric `PlayerBlockBreakEvents.BEFORE`, NeoForge's break event at NORMAL priority);
pots use it. Band A's own `LoaderBridge` copy has five hooks: 1.20.1 pots hold no loot.

A band's whole build file is its variant list:

```gradle
plugins { id "fabric-loom" }
ext.slashloot = [ids: "location", vehicle: "legacy", store: "nbt", open: "player"]
apply from: "${rootDir}/gradle/fabric-band.gradle"
```

### Band A is deliberately a fork

`versions/1.20.1-fabric/` keeps its own full copy of the sources, loader-neutral behind its own
`loader/LoaderBridge` (a copy of `mc-src`'s): only `loader/fabric/` names a Fabric type.
`versions/1.20.1-forge/` compiles that same tree minus `loader/fabric/`, plus a `ForgeBridge` and
`@Mod` entrypoint, via MDG **legacyforge**. So a Band A fix lands on both loaders at once.

MC 1.20.1 predates the `RandomizableContainer` interface, stores loot tables as `ResourceLocation`
rather than `ResourceKey<LootTable>`, and keeps those fields private (hence the `@Accessor` mixins).
It *does* have `ContainerEntity`: on Fabric Band A hooks it exactly like `mc-src`; on Forge, whose
Mixin can't inject into an interface, it uses per-class overrides instead (see Currently shipping).
Sharing it would mean an opaque loot-reference abstraction across every band to serve one legacy
version. **Changes to `mc-src` must be ported to Band A by hand** — its `Handling` keeps
the same contract and the same reason strings, so the port is mechanical.

## Currently shipping

27 JARs (14 Fabric + 12 NeoForge + 1 Forge), all via `./gradlew buildAll`. Artifacts are
`slashloot-<ver>+mc<band>-<loader>.jar`. **Bumping the version means five files**: root
`gradle.properties` and the four quarantined `versions/26.*/gradle.properties`.

**Forge 1.20.1 (`versions/1.20.1-forge/`), things that only bite on Forge:**

- Built against **Forge 47.1.3** on purpose, so the one jar also loads on NeoForge 1.20.1 (Forge 47.1.3
  plus additions). Publish scripts tag it `forge` + `neoforge`. Don't use post-47.1.3 API (e.g. the
  `FMLJavaModLoadingContext` constructor parameter) or that claim breaks.
- Forge bundles **upstream Mixin 0.8.5: no injectors in interfaces.** Band A's `MixinContainerEntity`
  is excluded there; `MixinMinecartUnpack` / `MixinChestBoatUnpack` merge an override of the
  `ContainerEntity` default instead.
- Production is **SRG-named**: the shipped jar is `reobfJar` output (build/libs), which needs the
  Mixin AP refmap and the `MixinConfigs` manifest attribute. Dev runs are Mojang-named and cannot
  catch a refmap break. `python scripts/smoke.py --prod forge --prod neoforge-1.20.1` runs the
  shipped jar on real installer-built servers.

**NeoForge coverage differs from Fabric, for reasons outside our control:**

- NeoForge has no 1.20.5 line, so its own bands start at 1.20.6; NeoForge 1.20.1 runs the Forge jar.
- MC 1.21 (NeoForge 21.0) and MC 1.21.2 (NeoForge 21.2) are not covered: `neoforge_range` on the
  neighbouring JARs refuses to load there, confirmed by booting them.
- NeoForge 21.6, 21.7 and 21.9 have **no stable builds at all** — every published `21.6.x` /
  `21.9.x` is a `-beta` (checked against `maven.neoforged.net`). MC 1.21.6–1.21.8 ride the 21.8
  build, and 1.21.9–1.21.10 ride the 21.10 build.
- `BETA_ONLY_BANDS` in the publish scripts forces a JAR built on a beta-only loader to `beta`. It
  holds NeoForge 26.4 (every 26.4.x build is `-beta`); drop the entry once a stable build lands.
- **1.21.5 is its own band on both loaders.** `SavedData.Factory` was removed at 1.21.5, not 1.21.6
  — the 1.21.4 JAR cannot run there, though 0.1.x advertised it for exactly that.

| Band dir | Loader | MC covered | ids | vehicle | store | savedtype | open |
| -------- | ------ | ---------- | --- | ------- | ----- | --------- | ---- |
| 1.20.1-fabric | F | 1.20.1 | *(fork — Java 17)* | | | | |
| 1.20.1-forge | Forge | 1.20.1 (+ NeoForge 1.20.1) | *(Band A fork — Java 17)* | | | | |
| 1.20.5-fabric | F | 1.20.5–1.20.6 | location | legacy | nbt | — | player |
| 1.20.6-neoforge | N | 1.20.6 | location | legacy | nbt | — | player |
| 1.21-fabric | F | 1.21 | location | legacy | nbt | — | player |
| 1.21.1-fabric | F | 1.21.1 | location | legacy | nbt | — | player |
| 1.21.1-neoforge | N | 1.21.1 | location | legacy | nbt | — | player |
| 1.21.2-fabric | F | 1.21.2–1.21.3 | location | container | nbt | — | player |
| 1.21.3-neoforge | N | 1.21.3 | location | container | nbt | — | player |
| 1.21.4-fabric / -neoforge | F+N | 1.21.4 | location | container | nbt | — | player |
| 1.21.5-fabric / -neoforge | F+N | 1.21.5 | location | container | codec | string | player |
| 1.21.6-fabric | F | 1.21.6–1.21.8 | location | container | codec | string | player |
| 1.21.8-neoforge | N | 1.21.6–1.21.8 | location | container | codec | string | player |
| 1.21.9-fabric | F | 1.21.9–1.21.10 | location | container | codec | string | containeruser |
| 1.21.10-neoforge | N | 1.21.9–1.21.10 | location | container | codec | string | containeruser |
| 1.21.11-fabric / -neoforge | F+N | 1.21.11 | identifier | moved | codec | string | containeruser |
| 26.1.2 (both) | F+N | 26.1.2 | identifier | moved | codec | id | containeruser |
| 26.2 (both) | F+N | 26.2 | identifier | moved | codec | id | containeruser |
| 26.3 (both) | F+N | 26.3 | identifier | moved | codec | id | containeruser |
| 26.4 (both) | F+N | 26.4–26.4.1 | identifier | moved | codec | id | containeruser |

Where each split lands: `getContainerLootTable` at **1.21.2**; `SavedDataType`+`Codec` at
**1.21.5**; `startOpen(ContainerUser)` at **1.21.9**; `Identifier` + vehicle package move at
**1.21.11**; `SavedDataType(Identifier)` at **26.1**; command arguments must be Minecraft's own serializable
types at **26.4** (`args`, set in the composer for bands B–H and in each 26.x composite's source list;
a bare Brigadier type there stops the server loading, which only a boot catches). NeoForge adds one axis of its own:
`BlockEvent.BreakEvent` became `event.level.block.BreakBlockEvent` at **26.1** (`nfbreak`).

## Adding a new band

1. `include "versions:<MC>-<loader>"` in `settings.gradle` and add it to `fabricBands` or
   `neoforgeBands` in the root `build.gradle`.
2. Create `versions/<MC>-<loader>/gradle.properties`. Fabric: `minecraft_version`,
   `fabric_api_version`. NeoForge: `minecraft_version`, `neoforge_version`, plus the
   `neoforge_range` / `minecraft_range` Maven Version Ranges that go into `neoforge.mods.toml`.
   Add `java_version` / `mixin_compat` only if the band is not on JDK 21.
3. Create `versions/<MC>-<loader>/build.gradle` with the variant list, applying
   `gradle/fabric-band.gradle` or `gradle/neoforge-band.gradle` — pick the row from the table above
   whose splits the new version is on.
4. Build. **If it compiles, you are done.** If it does not, the compiler is telling you a new drift
   axis appeared: add a `compat/<axis>-<variant>/` directory (or, for a loader-only difference,
   `loader-neoforge/variants/<axis>-<variant>/`) holding only the differing calls, add the key to
   the composer, and set it on every band. Do not fork the whole tree.

**Before pinning a NeoForge version, check `maven.neoforged.net` rather than a table.** Several
widely-circulated matrices claim stable NeoForge exists for 21.6 / 21.9; it does not.

## Verification

**Release gates, every one, before every publish.** Compiling proves little: 0.3.0 passed the build
gate with a 1.20.1 JAR that crashed at boot, chest boats that opened empty, and NeoForge listings
for versions the JARs refused to load on.

1. `./gradlew buildAll` collects 27 `<version>` JARs into `build/release/` (older versions stay in
   the folder too; the publish scripts filter by version).
2. `python scripts/boot-matrix.py` boots every advertised (JAR, MC) pair, read from
   `BAND_GAME_VERSIONS`, and runs the headless sweep below on each. No client, no foreground needed.
   Adding a version to that table adds it to the gate.
3. `python scripts/client-matrix.py` drives every JAR with a plain vanilla Prism client: opener
   cycles, vehicles, and slots across a restart. It needs the Minecraft window in the foreground, so
   the PC cannot be used meanwhile. `--cleanup` removes its instances.

4. `python scripts/smoke.py --all --migration` and `--prod forge --prod neoforge-1.20.1` cover what
   the matrices don't: dev-run fixtures, the pre-rename `slashlootr` file migration, and the shipped
   Forge jar. `--integrated` covers Fabric in singleplayer.

Tested on the newest NeoForge for each MC version, not the build pinned in `gradle.properties`, and
the 1.21.6-1.21.9 NeoForge lines are betas. `--two-players` covers one chest boat shared by two
clients. A version Prism has not cached gets one online launch first, signed in with Prism's default
account, because `--offline` never downloads.

`--migrate 1.21.4:<old> 1.21.5:<new>` on `client-matrix.py` checks that loot survives an upgrade. Keep
old JARs in `<WORK>/old`. The save format is `{slot, item}` on every band: never let the stores drift.

**Smoke gate detail:** `python scripts/smoke.py --all --migration` must pass every band (about an hour).
It boots each band's `runServer` in a throwaway `smoke-world`, fails on any Mixin/loader/SlashLoot
error, runs the hopper fixtures below over RCON, then re-boots with pre-rename `slashlootr` files and
checks they migrate. Use `--band <name>` for one band. It runs on 25594/25595 (`--port` to move);
other repos' test servers use 25590/25591. **A clean compile proves nothing about mixins**: 1.20.1
shipped a startup crash from 0.2.0 to 0.3.3 because nothing ever booted it.

**Integrated gate (Fabric):** `python scripts/smoke.py --all --integrated` runs the dedicated pass
on every Fabric band, then opens the band's `runClient` straight into the same world
(`--quickPlaySingleplayer`), so the mod has to load in a client JVM and serve an integrated server.
A datapack generated from `FIXTURES` replaces RCON and reports through `say SMOKE ...` lines. It opens
a real game window per band (about 25 minutes for all 13). **Both `fabric.mod.json` files must keep
`"environment": "*"`:** up to 0.5.0 they said `"server"`, so Fabric skipped the mod in every client
and singleplayer/LAN/e4mc worlds ran without it. The mod is client-safe because every hook bails on
a client level (`FabricBridge` returns `PASS`, the mixins check `isClientSide`/`ServerLevel`); keep it
that way, since a non-`PASS` from a client-side `UseBlockCallback` stops the interaction packet.

The script automates the manual pass below. Keep them in step.

**Headless functional pass** (no client needed — a hopper under a container triggers
`unpackLootTable`, which is the exact path the mixins hook). Boot a bare Fabric server with the
band's JAR + Fabric API, then over RCON:

```
setblock <p> minecraft:chest{LootTable:"minecraft:chests/simple_dungeon",LootTableSeed:1L}
setblock <p below> minecraft:hopper[facing=down]
data get block <p>          # instanced: LootTable tag SURVIVES, hopper stays empty
                            # blacklisted/unsupported: tag GONE, hopper holds real vanilla loot
```

Cover: chest (instanced), chest with its table in `lootTableBlocklist` (must fall back to vanilla),
`minecraft:hopper` with a loot table (unsupported container — must fall back to vanilla), barrel,
chest minecart, and on 1.20.5+ a `decorated_pot` (instanced) and a blocklisted pot (vanilla).
smoke.py also runs `/slashloot import` dry-run/confirm/status/discard against a generated
import fixture folder on 1.20.5+ bands; claiming needs a player, so it is in the client pass. Set `debugLogging: true` and check each verdict line reads correctly.

**Use non-default ports.** LocalServer is often running and holds 25565 / 25575; a test server on
the defaults fails to bind, and an RCON client on 25575 talks to LocalServer instead. Set
`server-port` / `rcon.port` (e.g. 25590 / 25591) in the test server's `server.properties`.

On NeoForge the same sweep runs through ModDevGradle's generated server, which needs no separate
install — `./gradlew :versions:1.21.1-neoforge:runServer`, with `run/eula.txt` and
`run/server.properties` (RCON on) created first.

**Client pass** (needs two players; LocalServer at `C:\Users\slash\Projects\LocalServer\`):

1. `/locate structure minecraft:mineshaft` → dig to a chest → `/data get block ~ ~ ~ LootTable` shows a table id
2. Player A opens it → notes items; Player B opens → **different items**; A re-opens → same as before
3. Restart the server → both players' loot persists; the `LootTable` tag is still on the block
4. Hold the menu open for a second, close it, and repeat at least three times: every open plays the
   open sound **once**, the lid stays open until the menu closes, and the close sound plays once.
   A quick open-and-close beats vanilla's 5-tick recheck and hides opener-count bugs. With subtitles
   on, or a barrel's `open` state and a trapped chest's lamp polled over RCON, this needs no ears.
5. Redstone lamp beside a natural **trapped** chest powers while open
6. Break the chest → `/slashloot stats` block count drops by one
7. Place a player-crafted chest → no interception

Repeat for: trapped chest, barrel, shulker box, chest minecart, double chest (both lids), chest boat.
A chest boat boards on a plain click, and opens on a sneak-click or the inventory key while riding.

**Pots** (1.20.5+, `/place structure minecraft:trial_chambers` or `setblock` a pot with
`LootTable:"minecraft:pots/trial_chambers/corridor"`): A hits it → A's items drop, break particles for
A only, pot stays; B hits → B's own roll; A hits again → wobble only; A's arrow → no shatter; right-click
holding an item → nothing inserted; creative break removes it.

**Loot import:** stage a real per-player loot data copy, place a vanilla container with a staged
record's table + seed at any position; a player in that record's `inventories` sees their leftovers,
an opener with no inventory sees an empty copy, anyone else gets a fresh roll; `import status` drops by one.

## Loot import

`store/LootImport` reads a 1.21.1 per-container file format from another per-player loot mod
(`<c>/<cc>/<uuid>.dat`, one gzipped SavedData each; the old mod need not be installed) and matches
records to containers by **loot table + seed**, never position, so moved builds and new worlds work
and new-seed containers can't collide. `/slashloot import "<dir>" [confirm]` writes
`<world>/slashloot-import.json` (key → file, no item data). The first time a container with no
SlashLoot entry is touched, `claimInto` reads that one file — items through vanilla's DataFixer,
then `ItemStack.CODEC` — and fills the entry. It is called only from the interaction paths, never
from `Handling`/`unpackLootTable`. Converting the old mod's blocks back to vanilla (keeping
`LootTable`/`LootTableSeed`) is outside this mod. Other versions of that format are not read.

## Known limitations

- **Hoppers extract nothing** from naturally-generated containers SlashLoot instances (the world container is always empty), pots included. Blacklisted and unsupported containers are unaffected.
- **An instanced pot destroyed by an explosion, piston or `/setblock` drops nothing** (its world copy is never rolled); the prune then drops its entry, as for chests.
- **Suspicious sand/gravel and item frames are not instanced**; the import dry run counts them as unsupported.
- **Comparator output reads 0** from those same containers, for the same reason.
- **No decay / re-roll** — per-player loot is permanent by design.
- **Upgrading a world from 1.20.1 to 1.20.5+ flattens personal copies.** Measured: slots and items
  survive, stack counts fall to 1. The rows are 1.20.1 item NBT (`Count`, `tag`), which newer
  `ItemStack` parsing ignores, and the stores run no data fixer. Item enchantments in `tag` are
  expected to go the same way, unmeasured. Fixing it needs a `DataFixer` call in both stores and a
  seam for the data-version accessor.
- **Prune skips unloaded chunks.** Entries for containers destroyed in chunks that never load again are not reclaimed; they are cheap and get dropped on the next pass that finds the chunk loaded.

## Publishing

Order: GitHub release (all 27 jars, tag `v<ver>`) → Modrinth (`scripts/publish-modrinth.py`) →
CurseForge. **CurseForge only from `.github/workflows/publish-curseforge.yml` on a GitHub-hosted
runner** (owner's rule, every repo): it downloads the jars from the tag's GitHub release and uses the
`CURSEFORGE_TOKEN` repo secret. Dispatch with `dry_run=true` first. Never re-upload a jar CurseForge
already has, under any name; retry only the missing bands. Release notes are the version's
`CHANGELOG.md` section on both stores.

## Repository

`slashdaemon/SlashLoot`. No `Co-Authored-By: Claude` trailer on commits. Not part of the TBA modpack — it is a server-side addon (singleplayer/LAN load it client-side).
