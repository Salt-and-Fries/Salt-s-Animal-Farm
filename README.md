# Salt's Animal Farm

Current mod version: **0.3.1**.

Idea created by Reddit user [u/Axoladdy](https://www.reddit.com/user/Axoladdy/).

Malnutrition textures by **Magex.ya**.

Salt's Animal Farm is a vanilla-plus farm animal behavior mod. It does not add new
blocks, items, entities, recipes, biomes, dimensions, or loot tables. Instead, it
changes how configured farm animals behave, how they react to their environment,
how they respond to danger, and how much their normal loot is worth after being
cared for.

The mod is built around a simple loop:

1. Farm animals periodically try to satisfy comfort needs.
2. Successful comfort behavior improves the animal's weight.
3. Stress, fear, rain exposure, and failed comfort behavior can reduce weight.
4. Weight changes how many times the animal's normal loot table rolls.
5. In settings where weight can reach `0`, animals can become sick and need better
   care before they are useful again.

## Supported Project Targets

The project currently defines builds for:

- Minecraft `26.4.x` (one jar per loader, tested on `26.4` and `26.4.1`)
  - Fabric Loader `0.20.1` or newer with Fabric API for the installed game version
  - NeoForge `26.4.0.34-beta` or newer in the 26.4 series, matched to the game version
- Minecraft `26.3`
  - Fabric
  - NeoForge
- Minecraft `26.2`
  - Fabric
  - NeoForge
- Minecraft `26.1.2`
  - Fabric
  - NeoForge
- Minecraft `1.21.11`
  - Fabric
  - NeoForge
- Minecraft `1.21.1`
  - Fabric
  - NeoForge
- Minecraft `1.20.1`
  - Fabric
  - Forge

Fabric builds require Fabric API. Every Fabric target exposes its config screen
in Mod Menu when a matching Mod Menu version is installed. The screen is bundled
with this mod; Cloth Config and YACL are not required. Forge and NeoForge expose
the same screen through their mod lists.

### Choosing a 26.4.x build

Use the same `26.4.x` mod jar for both patches on your chosen loader. These
are the combinations tested so far. Keep the Minecraft version the same on
the client and server. Test later patches before upgrading a world.

| Minecraft | Fabric API | NeoForge |
| --- | --- | --- |
| 26.4 | `0.169.4+26.4` | `26.4.0.34-beta` |
| 26.4.1 | `0.170.0+26.4.1` | `26.4.1.3-beta` |

### Source layout

All fourteen loader targets live on the same branch under `versions/<minecraft-version>/`.
Each version has its own `common` gameplay sources and loader-specific sources.
Gameplay changes must be ported to each version's common sources.
The `26.4.x` builds share a single source tree and compile against `26.4.1`.
Use `26.4.1` in source paths, Gradle tasks and development test commands.

### Building

Use the checked-in Gradle wrapper with JDK 25. Gradle obtains the additional
Java toolchains needed for older Minecraft versions.

```powershell
# Build all Minecraft versions and loaders.
.\gradlew.bat build

# Build the 26.4.x jars.
.\gradlew.bat :26.4.1:fabric:build
.\gradlew.bat :26.4.1:neoforge:build

# Build other versions individually.
.\gradlew.bat :26.3:fabric:build
.\gradlew.bat :26.3:neoforge:build
.\gradlew.bat :26.2:fabric:build
.\gradlew.bat :26.2:neoforge:build
```

Installable jars are written to `versions/<minecraft-version>/<loader>/build/libs/`.
Choose the jar for your supported Minecraft version and loader, without the
`-sources` suffix. Fabric builds also need the matching Fabric API installed.
The 26.4.x jars declare a Minecraft version range. All other jars require
their exact Minecraft version.

### Dedicated Server Compatibility Checks

With Python 3 installed, run `py scripts/verify-servers.py` to start each target
in a separate test directory under `build/compatibility-smoke/`. The checks
exercise mod initialization, server mixins, all six default farm animals,
saved weight data, entity tag matching, sick animal loot suppression, and
weighted healthy loot.
Existing development worlds are not used. Logs and a JSON report are retained
under that directory. To check one target, use
`py scripts/verify-servers.py --target 26.4.1:neoforge`.

These are dedicated server checks. Client rendering, config screen interaction,
and multiplayer packet handling also need in-game testing before publishing.

Run `py scripts/verify-servers.py --comfort` for all fourteen builds. It checks
the route to a known water source 20 blocks away, discovery beyond the local
radius, blocked friends, removal of water, disabling memory, neutral cover
and individual lines of sight to a hostile mob after reloading data packs.

Run `py scripts/verify-servers.py --weather` for the separate storm tests.
These cover a one-block glass roof, a crowded barn, shelter memory, dry paths,
indoor tasks, exposure, roof removal and snowy or arid biome exemptions.

## What The Mod Does Not Add

Salt's Animal Farm intentionally does not add content objects.

- No new blocks.
- No new items.
- No new entities.
- No new recipes.
- No new dimensions.
- No new biomes.
- No custom loot tables.
- No custom animal variants.

All gameplay changes are applied to existing configured animals and existing
Minecraft systems.

## Master Enable Toggle

The config field `enableMod` is the master switch.

Default:

```json
"enableMod": true
```

When `enableMod` is `false`:

- Configured farm animal checks return false.
- Comfort tasks do not run.
- Hostile fear checks do not affect animals.
- Rain cover behavior does not affect animals.
- Weighted loot replacement does not affect animals.
- Empty-hand weight and care shortcuts do nothing.
- Appearance syncing clears the client cache.
- Debug overlay data contains no configured animals.
- Existing saved Salt's Animal Farm data is not updated while the mod is disabled.

Loader hooks, mixins, and commands are still registered as part of the installed
mod, but the gameplay behavior gates itself off through the config.

## Default Farm Animals

By default, these animals receive Salt's Animal Farm behavior:

- `minecraft:cow`
- `minecraft:mooshroom`
- `minecraft:pig`
- `minecraft:sheep`
- `minecraft:chicken`
- `minecraft:rabbit`

The list is configurable through `Farm Animals` in
`config/salts_animal_farm.json` or through the in-game config screen.

The list accepts:

- Direct entity ids, such as `minecraft:cow`.
- Entity type tags, prefixed with `#`, such as `#minecraft:skeletons`.

Entries with invalid identifier syntax are ignored and logged. Valid identifiers
for entities that do not exist in a particular Minecraft version simply match
nothing.

## Persistent Animal Data

Configured animals store extra per-animal data. This data is saved with the
animal and survives world reloads.

Saved values include:

- Current weight.
- Current successful comfort task streak.
- Current failed comfort task streak.
- Total successful comfort tasks.
- Total failed comfort tasks.
- Current comfort task name.
- Last comfort task name.
- Last comfort task result.
- Frantic ticks remaining.
- Hostile scare cooldown ticks remaining.
- Rain exposure ticks.
- Whether the animal is allowed to become sick.
- Successful comfort locations, their dimension and visit times in
  `SaltsAnimalFarm.ComfortMemory`. Animals without memories need no extra data.

New or existing animals without saved Salt's Animal Farm data are clamped into
the current effective weight range when loaded or ticked. In default settings,
that usually means they start at weight `1`.

## Difficulty Presets

The config field `preset` controls several important weight, fear, and difficulty
values.

Default:

```json
"preset": "dynamic"
```

Available presets:

- `dynamic`
- `easy`
- `normal`
- `hard`
- `custom`

### Dynamic Preset

`dynamic` follows the current world difficulty:

- Peaceful and Easy use the Easy preset values.
- Normal uses the Normal preset values.
- Hard uses the Hard preset values.

### Easy Preset

Easy is forgiving and rewards comfort quickly.

| Value | Effective setting |
| --- | --- |
| Minimum weight | `1` |
| Maximum weight | `10` |
| Successful task streak threshold | `1` |
| Failed task streak threshold | `2` |
| Hostile scare radius | `6` |
| Lose weight when hit by player | `false` |
| Lose weight when witnessing player-caused farm animal death | `false` |

### Normal Preset

Normal is the default middle ground.

| Value | Effective setting |
| --- | --- |
| Minimum weight | `1` |
| Maximum weight | `8` |
| Successful task streak threshold | `2` |
| Failed task streak threshold | `1` |
| Hostile scare radius | `12` |
| Lose weight when hit by player | `true` |
| Lose weight when witnessing player-caused farm animal death | `false` |

### Hard Preset

Hard is harsher and allows sickness for animals that are allowed to fall to
weight `0`.

| Value | Effective setting |
| --- | --- |
| Minimum weight | `0` |
| Maximum weight | `8` |
| Successful task streak threshold | `2` |
| Failed task streak threshold | `1` |
| Hostile scare radius | `16` |
| Lose weight when hit by player | `true` |
| Lose weight when witnessing player-caused farm animal death | `true` |

### Custom Preset

`custom` uses the matching values directly from the config file:

- `minimumWeight`
- `maximumWeight`
- `positiveTaskStreakThreshold`
- `negativeTaskStreakThreshold`
- `hostileScareRadius`
- `loseWeightWhenHitByPlayer`
- `loseWeightWhenWitnessingAnimalDeath`

The in-game config screen locks preset-controlled fields unless `custom` is
selected. Switching presets preserves your saved Custom values.

## Weight System

Each configured farm animal has a weight value.

Weight controls the number of normal loot table rolls when that animal dies.

Examples:

- Weight `0`: no normal animal loot.
- Weight `1`: one normal loot roll.
- Weight `4`: four normal loot rolls.
- Weight `8`: eight normal loot rolls.
- Weight `10`: ten normal loot rolls, possible by default on Easy.

Weight is clamped to the effective minimum and maximum from the current preset or
custom config.

### Visible weight

The server calculates size from the current weight divided by the effective
maximum for the world. Changing difficulty or a custom maximum can change a
size tier without changing the animal's saved weight.

| Percentage of maximum | Added torso width and height | Example with maximum 8 |
| --- | --- | --- |
| Below 30% | None | 0–2 |
| 30% to below 70% | 1 model pixel | 3–5 |
| 70% to below 100% | 2 model pixels | 6–7 |
| 100% | 3 model pixels | 8 |

The listed increases are totals, centered on the body. Every enlarged tier
also adds exactly one pixel of length, half toward the head and half toward
the tail. This keeps the torso surfaces clear of the leg faces.
Legs, heads, tails, collision boxes and reach keep their normal sizes. Wings move
outward on wider chickens. A sick animal has its normal body size.

### Checking Weight

Both empty-hand shortcuts are off by default. Enable them separately under **General**.

- **Right-Click Weight** (`showWeightOnRightClick`) shows weight above the hotbar on a normal right-click.
- **Shift-Right-Click Care** (`showCareOnShiftRightClick`) shows care details in chat when sneaking and right-clicking. The report includes weight only when **Right-Click Weight** is also on.

Disabled shortcuts leave the interaction to Minecraft and other mods. Both shortcuts use these checks.

- The mod must be enabled.
- The target must be a configured farm animal.
- The player must use the main hand.
- The main hand must be empty.
- The player must not be in spectator mode.
- The interaction must not be the active leash-holder interaction.

The weight shortcut displays the following message, with a care hint when both shortcuts are enabled.

```text
Weight: <value>
```

### Weight Gain

When an animal completes a normal comfort task successfully:

1. Its successful task streak increases by `1`.
2. Its failed task streak resets to `0`.
3. Its total successful task count increases by `1`.
4. Its last task and last result fields update.
5. If the successful streak is greater than or equal to the effective positive
   streak threshold, the animal gains `+1` weight.

This means a threshold of `1` gives weight on every success. A threshold of `2`
means the first success starts the streak and the second consecutive success
starts adding weight.

### Weight Loss From Failed Comfort

When an animal fails a normal comfort task:

1. Its failed task streak increases by `1`.
2. Its successful task streak resets to `0`.
3. Its total failed task count increases by `1`.
4. Its last task and last result fields update.
5. If the failed streak is greater than or equal to the effective negative streak
   threshold, the animal loses `1` weight.

With the default Normal and Hard threshold of `1`, every recorded comfort failure
removes weight.

### Other Weight Loss Sources

Animals can also lose weight from:

- Seeing scary mobs and successfully starting a flee path.
- Being damaged by a player, when enabled by the current preset or custom config.
- Witnessing a player-caused farm animal death, when enabled by the current
  preset or custom config.
- Staying exposed to rain for too long while rain behavior is enabled.
- Test/debug commands that directly change weight.

## Weighted Loot Replacement

For configured farm animals, the mod replaces normal animal loot rolling.

The original single loot roll is cancelled. The same vanilla loot table is then
rolled once per current weight value.

Important details:

- The animal's normal loot table is still used.
- The mod does not add a custom loot table.
- Loot context still includes the entity, origin, damage source, attacking
  entity, direct attacking entity, and player luck when player-caused loot applies.
- If the animal has a fixed loot table seed, that seed is respected.
- If weight is `0` or lower, no normal loot is dropped.
- Sick configured farm animals also give `0` experience.

## Sickness

An animal is sick when its weight is `0` or lower.

In default Dynamic settings, sickness mainly appears on Hard difficulty and only
for animals that are allowed to become sick. Bred children are marked as allowed
to become sick. Non-bred animals, such as natural spawns, spawn-egg animals, and
command-spawned animals, are protected from reaching weight `0` unless
`allowNonBredAnimalsToBecomeSick` is enabled.

### Bred Animals And Sickness

When a configured farm animal child is created through breeding:

- The child is marked as able to become sick.
- The child starts at at least weight `1`, even if the effective minimum is `0`.

This allows long-term farm management to matter more for bred farm populations
without immediately making newborn animals sick.

### Non-Bred Animals And Sickness

Default:

```json
"allowNonBredAnimalsToBecomeSick": false
```

When this is `false`, non-bred animals cannot be clamped below weight `1` even if
the active preset has `minimumWeight` set to `0`.

When this is `true`, all configured farm animals can fall to weight `0` if the
effective minimum weight allows it.

### Bred Animals Only Mode

Default:

```json
"onlyBredAnimalsUseWeightAndComfort": false
```

When this is `true`, only configured farm animals born from breeding use the
weight, comfort, sickness, fear, and weighted loot systems. Natural spawns,
spawn-egg animals, and command-spawned animals act like vanilla animals.

Existing animals from older saves that were already marked as bred sickness
candidates are treated as bred for this option.

### Sick Animal Effects

Sick configured farm animals:

- Use a matching `_sick.png` skin from the mod or an enabled resource pack.
- Move more slowly.
- Cannot enter love mode.
- Cannot mate.
- Reset love state while sick.
- Drop no normal animal loot.
- Give `0` experience.

The default sick movement speed multiplier is:

```json
"sickMovementSpeedMultiplier": 0.7
```

Sick animals can recover if they successfully complete comfort tasks and regain
weight.

## Comfort Task System

Configured farm animals periodically attempt comfort tasks.

Animals can learn locations from each other on every supported loader and version.
Each animal still needs to reach a suitable spot itself. See
[location memory and exploration](#location-memory-and-exploration).

Default timing:

| Config field | Default | Meaning |
| --- | ---: | --- |
| `comfortTaskAverageDelayTicks` | `4000` | Average delay between normal comfort task attempts. |
| `comfortTaskDelayJitterTicks` | `2000` | Random timing spread added around the average. |
| `comfortSearchRadius` | `8` | Local horizontal radius at each stop. Upgrades keep the configured value. |
| `comfortMemoryRadius` | `24` | Maximum distance to use a learned location, including height. Set to `0` to disable, maximum `64`. |
| `comfortVerticalSearch` | `4` | Vertical target search range above and below the animal. |
| `comfortSpaceRetargetIntervalTicks` | `40` | Interval between open-space retarget checks. Only blocked targets are replaced. |
| `comfortMaxPathChecksPerSearch` | `12` | Maximum paths to try per local search. |
| `comfortPathfindingBudgetPerTick` | `64` | Shared comfort pathfinding checks allowed each server tick. |
| `comfortSearchesPerChunk` | `4` | Active ordinary searches per starting chunk. |
| `comfortSearchesPerServer` | `64` | Active ordinary searches across all dimensions. |
| `comfortRainSearchReserve` | `32` | Extra search slots for rain cover. |
| `comfortLingerTicks` | `20` | Kept in JSON for compatibility and hidden in the menu. Animals complete tasks immediately when the condition is met. |
| `comfortTaskReachTimeoutTicks` | `200` | Time allowed to reach or satisfy a target. |
| `comfortMaxTaskTicks` | `600` | Configured maximum task duration. |
| `comfortMoveSpeed` | `1.0` | Movement speed while traveling to comfort targets. |

The whole attempt has a `600` tick limit by default. Each walk has
`200` ticks for up to 16 steps, with proportionally more time for longer routes
within the overall limit. If a queued search runs out of time while waiting
for server capacity, the animal can retry without losing weight.

### Comfort Scheduling

The next normal comfort attempt is scheduled as:

```text
current tick + max(20, average delay - jitter) + random value from 0 to jitter * 2
```

With the defaults, normal attempts happen after:

```text
2000 to 6000 ticks
```

Twenty ticks is about one second.

### Comfort Task Priority

Comfort behavior runs at lower priority than frantic panic and hostile fleeing.

Comfort tasks do not start when the animal is frantic. Active comfort tasks can
be interrupted by danger:

- The animal becomes frantic.
- The animal was recently hurt.
- The animal can see a configured scary mob within the effective scare radius.

Danger interruptions are neutral. They do not count as normal comfort success or
failure unless the task condition had already been satisfied.

### Comfort Feedback

Successful normal comfort tasks:

- Show small yellow stars using `animal_happy_particles`.
- Play the animal's ambient sound.
- Record a successful task.
- Potentially add weight.

Failed normal comfort tasks:

- Spray two blue drops of sweat every four ticks for one second (five pairs).
  Each pair starts above the animal, even if it moves. The drops launch in
  random upward directions, arc back down under gravity and shrink away.
- Play the animal's hurt sound.
- Record a failed task.
- Potentially remove weight.

Rain cover completion is neutral:

- It shows happy particles and plays the ambient sound.
- It records the last task result as `Covered`.
- It does not add weight.
- It does not count as a normal success.

## Day Comfort Tasks

During daytime, animals can attempt these normal tasks:

- `shade`
- `sunlight`
- `water`
- `space`
- `friend`

Daytime is based on overworld clock time from `0` through `11999`.

## Night Comfort Tasks

At night, animals can attempt these normal tasks:

- `light`
- `nap`
- `stars`
- `water`
- `space`
- `friend`

Night is any overworld clock time outside the daytime range.

## Rain-Adjusted Comfort Task Pool

Exposed animals put ordinary tasks on hold and look for cover.
Once dry, the day and night choices are **nap, water and friend**. An animal
can move between these resources under a continuous roof. Shade, sunlight,
stars, light and space are suspended until the rain stops. Interrupted tasks
do not count as failures. Snow and dry biomes keep their usual task pools.

## Individual Comfort Tasks

### `shade`

The animal looks for a valid standing spot without visible sky.

A position counts as seeing the sky if either of these positions can see sky:

- One block above the standing position.
- Two blocks above the standing position.

### `sunlight`

The animal looks for a valid standing spot with visible sky.

This is a daytime task.

### `stars`

The animal looks for a valid standing spot with visible sky.

This is a nighttime task.

### `water`

The animal looks for a valid dry standing spot with water nearby.

An animal already in water can finish immediately. From land it needs
exposed water beside it at foot level or one block down. Water hidden by a
solid barrier or inside a waterlogged fence does not count.

### `space`

The animal looks for a valid spot with open room.

The target must have:

- A clear `3x3` area around the standing position.
- Passable blocks at the standing level.
- Passable blocks above the standing level.
- No other living animals within the local clear area.
- No other living mobs within the local clear area.

The first reachable clear spot wins. A live occupancy check catches
animals moving into the area.

### `friend`

The animal looks for another living animal of the same entity type within the
comfort search radius.

The animal considers up to eight nearby friends, preferring stationary
ones. It tries the nearest side of each before trying other sides. A friend
within 2.25 blocks can satisfy the task if a body-width sweep between them is
clear. A fence or closed gate blocks contact. A moving friend can trigger a
new search.

### `light`

The animal looks for a valid standing spot where the block light level above the
spot is at least `10`.

This is a nighttime task.

### `nap`

The animal looks for a valid standing spot on top of a configured soft block.
Its feet must actually rest on the block or carpet to finish.

Default soft blocks:

- `#minecraft:wool`
- `#minecraft:wool_carpets`
- `minecraft:hay_block`
- `minecraft:clay`
- `minecraft:moss_block`
- `minecraft:moss_carpet`
- `minecraft:pale_moss_block`
- `minecraft:pale_moss_carpet`

Blocks that do not exist in a target Minecraft version simply never match.

### `cover`

`cover` is the urgent rain task. It is not part of the normal random task pool.

The animal attempts `cover` when:

- Rain behavior is enabled.
- The level is raining.
- The animal's current biome position uses rain precipitation.
- The animal is not fully covered.

Cover means the animal's full body footprint is out of falling rain.
Every column touched by the animal must have a roof above its body. Glass
and leaves count.

Cover targets must be:

- Valid standing spots.
- Dry.
- Out of falling rain.
- Under cover for the animal's body footprint.
- Reachable by an exact path to the target block.

Animals check their own block first, then nearby rings. A free
one-block roof can shelter one pig. A spot occupied by an animal or reserved
by one on its way is skipped, including across species. A reachable spot is
reserved until arrival, interruption or retargeting. Abandoned claims expire.
Routes favor a detour around occupied spots for one second. A crowded doorway
can still be crossed. Animals can finish walking to the center even if normal
navigation stops short.

If no local spot is free, the animal tries remembered shelters and up to two
rings around each remembered spot within `comfortMemoryRadius`. These probes,
occupancy checks and paths all use the shared scheduler budgets.

## Valid Standing Spots

Most comfort tasks require a valid standing spot.

A valid standing spot must be:

- Inside world bounds.
- Loaded.
- Dry at the standing position.
- Dry above the standing position.
- Dry below the standing position.
- Passable at the standing position.
- Passable above the standing position.
- Considered a stable navigation destination.

Passable blocks include air, replaceable blocks, land-pathfindable blocks, or
blocks with empty collision shapes.

## Comfort Target Search

### Location memory and exploration

1. Check the animal's current surroundings before requesting a path. Check
   again while walking. Success requires the animal to meet the condition.
2. For ordinary tasks, try the animal's own successful location, then up to two nearby discoveries
   by the same species in this dimension. A personal visit lasts seven Minecraft
   days and survives saves. Shared visits last one day in memory and clear on
   config reload or shutdown. Sunlight and stars share a sky location. Water,
   shade, cover, light and naps have separate locations. Space and friends use
   live queries because the animals move.
3. Check that each spot is loaded, usable and reachable. A removed resource
   invalidates that location when checked. A blocked route can put the spot on
   cooldown for that animal for 1,200 ticks. Other animals can still try it.
   No path, success or failure passes between animals.
4. Search nearby rings from the animal's height outward, keeping the first
   usable path. The scheduler allows up to two path attempts per slice and
   `comfortMaxPathChecksPerSearch` per search. A busy tick just pauses the work.
5. If a normal search finds nothing, try up to two short exploration walks,
   checking new ground from each stop. Walks typically cover 6–10 blocks in
   open terrain and can be shorter in pens. A fully scanned area can be
   skipped on the next pass. If no new area is reachable, an ordinary task
   can fail sooner. Rain cover skips exploration. Rain exposure is tracked
   separately.

### Large farms

An animal that is already comfortable can finish immediately. If it needs to
search and no slot is available, it keeps its task and can continue normal
movement until it retries 20–60 ticks later. Waiting costs no weight. Timeouts
start on admission. A search releases its slot when the scheduled work ends,
so a long walk does not occupy a slot. Panic and flight use separate capacity.

With the defaults, up to 64 ordinary searches and 32 additional shelter searches
can run across the server. Shelter can borrow half the ordinary capacity,
leaving at least 32 ordinary slots available during a storm. Each starting chunk
has four ordinary slots and two additional shelter slots. The combined limits
are 96 per server and six per chunk. These limits apply across species.
A search can check 64–256 positions in a slice, depending on contention, with
a shared ceiling of 4,096 checks per tick and a soft three-millisecond guard.

The first failed shelter search delays the next attempt by 100–140 ticks.
Consecutive misses increase the wait to 200–240, 400–440, then 600–640 ticks.
Getting under cover, the rain ending, moving at least half the local search
radius from the failed attempt or changing biome, dimension or config resets
the delay. Biome precipitation results are reused for up to ten ticks per
block position. Roof checks refresh each tick.

Use `/animalfarm performance` to see active searches, the shelter subset and
the busiest chunk, alongside peak counts and the existing work budgets.
Animals waiting outside the search queue are excluded from these counts.

## Rain Behavior

New configurations enable rain behavior by default. Existing explicit
settings are preserved. If you previously turned it off, switch on **Rain Shelter** in the config screen or set this value in the server config.

```json
"enableRainBehavior": true
```

When enabled, configured farm animals react to rain in rain-biome positions.

Animals do not start a shelter search in the following cases.

- When the mod is disabled.
- When rain behavior is disabled.
- When the level is not raining.
- In positions where the biome precipitation is not rain.
- When the animal is already fully covered.

Dry biomes and snowy precipitation positions do not trigger rain cover behavior.

### Rain Exposure Weight Loss

If an animal should seek cover and remains exposed, its rain exposure counter
increases every tick.

At `2400` rain exposure ticks, about two minutes, the animal loses `1` weight and
the rain exposure counter resets.

The rain exposure counter resets to `0` when the animal no longer needs rain
cover.

### Sheltered Pathing

When a configured farm animal is fully covered during rain, vanilla land
pathfinding treats exposed rain blocks as blocked for that animal.

The animal checks its whole footprint at each path node. A movement
check also prevents diagonal shortcuts and paths planned before the storm from
taking it out through the edge of the roof. Riders and emergency escapes take
priority over staying dry.

The rain path restriction turns off when:

- The animal is not fully covered.
- The animal is hurt.
- The animal is frantic.
- The animal can see a configured scary mob.
- The animal is not in a position where rain precipitation applies.
- Rain behavior is disabled.

## Fear And Hostiles

Configured farm animals can react to scary mobs and player-caused danger.
While an animal panics after a player hit or a witnessed kill, or flees a
configured scary mob, two blue drops of sweat spray from its head every four
ticks. New drops stop when the animal calms down or finishes fleeing, even if
the hostile scare cooldown is still running.

### Scared sounds

**Player actions and panic** includes two settings that apply to all three
fear triggers, including hostile flight. They work with every preset.

| Setting | JSON key | Default | Effect |
| --- | --- | --- | --- |
| Scared Sounds | `enableScaredSounds` | `true` | Turn off extra calls while keeping sweat, panic and ordinary animal sounds. |
| Scared Sound Limit | `maxSimultaneousScaredSounds` | `3` | Maximum calls playing at once for each listener. Accepts 1 to 16. |

Witnesses stagger their first calls over the first 0.6 seconds. Animals that
keep running try again every 1.5 to 3.5 seconds at normal game speed. Calls
play at reduced volume and follow the animal. The server sends calls to
players within 16 blocks and supplies the cap. A player can also mute these
calls locally. When all slots are busy the client skips the new call. Even
longer sounds from resource packs count until playback ends.

Pigs use the mini pig squeal on 26.x and a higher-pitched pig grunt on older
versions. Sheep bleat, cows and mooshrooms bellow, chickens squawk and
rabbits squeak. The mod references vanilla events in `sounds.json`, with
separate subtitles for fear. Other configured animals use their hurt sound
when available. Silent animals stay quiet.

## Default Scary Mobs

Default scary mob config on Minecraft 1.21.1 and newer:

- `#minecraft:undead`
- `#minecraft:raiders`
- `minecraft:creeper`
- `minecraft:enderman`
- `minecraft:warden`
- `minecraft:creaking`
- `minecraft:spider`
- `minecraft:cave_spider`
- `minecraft:silverfish`
- `minecraft:endermite`

Minecraft 1.20.1 has no `undead` entity tag, so that target uses `#minecraft:skeletons`
and explicit zombie, zombie villager, husk, drowned, zombified piglin, zombie horse,
wither, and phantom IDs instead. Bees are excluded from all shipped defaults.
An ID absent from the installed game, such as creaking without a suitable backport,
simply matches nothing; use the backport's actual registry ID when needed.

The `Scary Mobs` list accepts direct entity IDs and entity type tags. An unchanged
old default list migrates to these defaults automatically. Custom lists remain
unchanged, including intentionally configured arthropods or bees.

## Hostile Flee Behavior

Animals periodically scan for visible scary mobs.

Animals in the same 8×8×8 area can share a nearby candidate list for
one tick. Each animal checks its own range and line of sight. Comfort and rain
logic can reuse a clear result for 10–20 ticks, staggered by animal ID. Moving
two blocks or more forces a new check. Scheduled flight scans still require a
current result, and injury and panic remain immediate. Configured entity and
block tags are resolved on config changes and data pack reloads.

Default hostile settings:

| Config field | Default | Meaning |
| --- | ---: | --- |
| `hostileScareRadius` | `16` | Custom fallback radius. Effective radius is preset-controlled unless using `custom`. |
| `hostileScanIntervalTicks` | `40` | Base scan interval. |
| `hostileScanRandomOffsetTicks` | `20` | Random scan delay offset. |
| `hostileScareCooldownTicks` | `200` | Cooldown before another hostile scare can remove weight. |
| `hostileFleeSpeed` | `1.3` | Movement speed while fleeing scary mobs. |

The effective scare radius comes from the active preset unless `custom` is used:

- Easy: `6`
- Normal: `12`
- Hard: `16`

Animals only react to scary mobs that are:

- Alive.
- Inside the effective scare radius.
- Visible through line of sight.
- Included in the configured scary mob list.

The nearest visible scary mob is selected. If the animal can find a flee position
away from the mob, it runs away at `hostileFleeSpeed`.

When the hostile scare cooldown allows it, starting a hostile flee removes `1`
weight, resets comfort streaks, and starts the scare cooldown.

Hostile fleeing does not start the frantic state by itself.

## Player Damage Fear

When enabled by the active preset or custom config, damaging a configured farm
animal as a player frightens that animal.

The animal:

- Loses `2` weight.
- Resets comfort streaks.
- Becomes frantic for `franticDurationTicks`.

This only applies when the animal survives the damage event and the damage taken
is greater than `0`.

Preset defaults:

- Easy: disabled.
- Normal: enabled.
- Hard: enabled.

## Witnessed Death Fear

When enabled by the active preset or custom config, nearby configured farm
animals can panic when they see a player kill another configured farm animal.

Default witness settings:

| Config field | Default | Meaning |
| --- | ---: | --- |
| `killWitnessRadius` | `32` | Radius around the killed animal where witnesses are checked. |
| `maxKillWitnesses` | `64` | Maximum number of nearby animals processed as witnesses. |

Each witness must:

- Be a configured farm animal.
- Be alive.
- Be inside the witness radius.
- Have line of sight to the killed animal.

Each valid witness:

- Loses `2` weight.
- Resets comfort streaks.
- Becomes frantic for `franticDurationTicks`.

Preset defaults:

- Easy: disabled.
- Normal: disabled.
- Hard: enabled.

## Frantic State

Frantic animals run around in panic.

Default frantic settings:

| Config field | Default | Meaning |
| --- | ---: | --- |
| `franticDurationTicks` | `200` | How long the frantic state lasts. |
| `franticRepathTicks` | `20` | Base delay before selecting another panic movement target. |
| `franticMoveSpeed` | `1.35` | Movement speed while frantic. |

While frantic:

- The animal cannot start comfort tasks.
- Active comfort tasks are interrupted.
- The animal repeatedly picks random nearby land positions.
- Movement uses `franticMoveSpeed`.
- The frantic timer counts down every server AI tick.

Frantic repathing uses:

```text
franticRepathTicks + random value from 0 to franticRepathTicks
```

## Debug Overlay

The mod includes a client/server debug overlay for farm animals.

Enable it for yourself with:

```mcfunction
/animalfarm render_debug_farm_data true
```

Disable it with:

```mcfunction
/animalfarm render_debug_farm_data false
```

When enabled, the server samples compact debug data every `5` ticks (4 Hz) for the
nearest `64` configured farm animals within `48` blocks. Unchanged client entries
reuse their text components. Beyond `24` blocks, labels show the first two lines;
closer animals show all six lines. This bounds the annotated herd to 384 labels
per frame before normal engine culling.

Displayed debug lines:

- `Farm Debug: <animal type>`
- `Weight: <weight> | Age: <age>`
- `Task: <current task> | Last: <last task> <last result>`
- `Streak: +<successful streak> / -<failed streak> | Success: <total successes> | Fail: <total failures>`
- `Frantic: <frantic ticks> | Scare CD: <scare cooldown ticks>`
- `Rain Exposure: <rain exposure ticks>`

Client rendering replaces the normal name tag display with stacked debug lines
only while the debug overlay is enabled.

Debug payload limits:

- Server debug selection: nearest `64` animals, with stable entity-id tie breaking.
- Wire safety limit: `128` compact entries.
- Numeric fields and short identifiers are sent; the client formats six display lines.

## Animal appearance and resource packs

On world join, dimension change or a server config change, the server sends the
configured entity types after resolving tags. The client builds three cached
nearest-neighbor texture-coordinate maps for each matching torso. These sample
the active resource pack directly at the model's pixel grid. All animals using
the same model share the maps. Reloading packs replaces the baked models and
refreshes the sick-skin lookup. No per-weight PNGs are needed.

A model with an unconventional layer ID can prepare its maps on first use.
The join hint includes up to 1,024 type IDs. Larger lists still render through
the same first-use fallback. The renderer looks for a named `body` or `torso`
and enlarges the largest solid box and matching coat layers. Mirrored and
fractional boxes retain their original texture coordinates. Models without
an identifiable torso stay unchanged.

### Replacing the art

Run `java scripts/AnimalArtTemplates.java` from the project root to export the
particle sprites and blank sick skins to `output/animal-art/<version>/paint`. Copy only
finished PNGs into the matching `pack` folder, keeping the same relative paths.
The generator leaves existing artwork alone.

Place custom PNGs under `assets/salts_animal_farm/textures/` in a resource pack.
Use the original skin's layout for each full sick replacement. Missing sick art
keeps the active skin with no color tint. The six default species support sick
skins, including variants with distinct textures. For example, a cow skin at
`minecraft:textures/entity/cow/cow.png` uses `entity/cow/cow_sick.png`.
A temperate calf on 26.x uses `entity/cow/cow_temperate_baby_sick.png`.

All builds include Magex.ya's malnutrition artwork for cows, pigs, chickens,
sheep and the eight rabbit skins. Shearing and dye colors still work.
Mooshrooms and babies with distinct textures keep their usual appearance
unless a resource pack supplies matching sick skins.

| Minecraft | Bundled textures | Model differences |
| --- | ---: | --- |
| 26.x | 20 | Three climate variants per cow, pig and chicken, plus sheep wool and undercoat |
| 1.21.11 | 20 | Climate-first filenames and the classic rabbit layout |
| 1.21.1 and 1.20.1 | 13 | One cow, pig and chicken variant each, classic rabbits and a single sheep fur layer |

The editable originals live in `shared/assets/salts_animal_farm/textures/entity/`.
Gradle runs `scripts/LegacyAnimalArt.java` to adapt the art for older models
during the build. Clients do no conversion work for these skins.

| Particle | PNG path relative to the textures folder | Default sprite |
| --- | --- | --- |
| Happy | `particle/salts_animal_farm/animal_happy_particles.png` | Yellow star |
| Sad | `particle/salts_animal_farm/animal_sad_particles.png` | Blue teardrop |

Each PNG is one transparent 8×8 sprite, the same dimensions as the vanilla
happy villager sprite. Stars keep the vanilla size variation. Teardrops
start between 0.1 and 0.2 blocks wide and shrink at the end of their flight.
Draw the rounded end of the teardrop at the bottom of the PNG. That edge
rotates to lead the drop along its flight path.
Edit the [shared particle PNGs](shared/assets/salts_animal_farm/textures/particle/salts_animal_farm)
once for all versions and loaders. This leaves ordinary villagers unchanged.

### Synchronization

Every 10 ticks the server queries the world's spatial index within 64 blocks
of each supported player. It sends changed size tiers, sickness and removals in
batches of up to 256 entries. Disconnect and world changes clear client entity
IDs. Use matching builds on the client and server. Forge and NeoForge use
protocol version `4`.

## Commands

All commands are rooted at:

```mcfunction
/animalfarm
```

Anyone can use `/animalfarm inspect` to check an animal's care. On a server,
all other Animal Farm commands require operator level 2 or higher, including
`config`, `reload`, `task`, `weight`, debug rendering and performance diagnostics.
With cheats disabled in single-player, open the settings from the mod list.

Opening a screen, inspecting an animal, toggling debug rendering and changing
an animal's weight require a player source.
Bulk task commands select at most the nearest `256` animals, with a one-second
per-player cooldown. They also accept a server-console source position, including
`execute positioned ... run animalfarm task ...`.

### Open Config Screen

```mcfunction
/animalfarm config
```

This sends a clientbound request to open the Salt's Animal Farm config screen.

On Fabric, the command can fail if the server cannot send the payload to that
client, such as when the client does not have the mod installed.

### Inspect Animal Care

Look at a configured animal within 8 blocks and run `/animalfarm inspect`.
The command always includes weight and works with both shortcuts off.
If **Shift-Right-Click Care** is enabled, you can also sneak and right-click
with an empty main hand. Neither method requires operator permission.
Both reports show the current or last task, the recorded result and any failure
reason, care requirements, and recent fear or rain exposure. They read saved
animal data without running another environment or pathfinding search.

### Reload Config From Disk

After editing the running server's `config/salts_animal_farm.json`, operators can
run `/animalfarm reload`. This immediately applies settings, including turning
`enable_detailed_debug_information` off. Invalid or missing JSON keeps the current
settings and reports an error. This command does not reload other mods' configs.
On a dedicated server, edit the server's file; the client config screen edits only
the local instance. Alternatively, stop the game/server before editing and restart.

### Toggle Debug Overlay

```mcfunction
/animalfarm render_debug_farm_data true
/animalfarm render_debug_farm_data false
```

This toggles the farm debug overlay for the executing player.

### Force Random Comfort Tasks

```mcfunction
/animalfarm task
```

Forces nearby configured farm animals within `32` blocks to attempt a random
comfort task when their comfort goal next checks.

The nearest animals are selected with a bounded heap, then ordered by distance
and entity id. Their searches enter the normal fair work queue.

### Force A Specific Comfort Task

```mcfunction
/animalfarm task <task_name>
```

Forces nearby configured farm animals within `32` blocks to attempt a specific
task.

Valid task names:

- `shade`
- `sunlight`
- `water`
- `space`
- `friend`
- `cover`
- `light`
- `nap`
- `stars`

Unknown task names are rejected by the command.

### Force A Specific Task On A Limited Number Of Animals

```mcfunction
/animalfarm task <task_name> <amount>
```

Forces the nearest configured farm animals, up to `<amount>`, to attempt the task.

`amount` must be at least `1`.

### Change Looked-At Animal Weight

The weight commands affect the configured farm animal the player is looking at
within `8` blocks.

Add weight:

```mcfunction
/animalfarm weight add
/animalfarm weight add <amount>
```

Set weight:

```mcfunction
/animalfarm weight set <value>
```

Subtract weight:

```mcfunction
/animalfarm weight subtract
/animalfarm weight subtract <amount>
```

Notes:

- `add` without an amount adds `1`.
- `subtract` without an amount subtracts `1`.
- Add and subtract amounts must be at least `1`.
- Set values can be any integer, then clamp to the animal's effective weight
  range.
- The command reports the old and new clamped weight.

## In-Game Config Screen

Open the menu with `/animalfarm config`, through the Forge or NeoForge mod
list, or through Mod Menu on Fabric. While connected to another player's world
or a dedicated server, all three routes require operator level 2 or higher.
Losing operator access blocks pending edits. The title screen and the host's
own world still allow local edits.

**Changes are local.** In single-player the integrated server uses these
settings. On a dedicated server, edit the server's own config file and run
`/animalfarm reload` as an operator to change gameplay for everyone.

- Press **Ctrl+F** to search setting names, sections and descriptions. Press
  **Esc** in a populated search field to clear it.
- Hover over a setting for its full description, units and limits. Choose
  **Custom** under **Difficulty Preset** to edit preset-controlled settings.
- Press **Enter** or leave a numeric field to apply a valid change. Press
  **Esc** while editing to discard the draft. An invalid entry leaves the
  previous value in place. The minimum weight must stay below the maximum.
- Switches and list edits take effect as you change them. The mod writes
  `config/salts_animal_farm.json` after 400 ms without changes and flushes
  pending writes on screen exit or server shutdown.
- **Reset All** restores every local setting and list. **Reset List** restores
  only the list you have open. Both ask for confirmation.

### Main Config Sections

| Section | What you can change |
| --- | --- |
| General | Mod switch, difficulty, rain shelter, weight and care shortcuts, and breeding requirements |
| Animals and blocks | Farm animals, scary mobs and soft blocks |
| Weight and health | Weight limits, streaks and sickness |
| Comfort timing | Task delays, time limits and walking speed |
| Comfort search | Search distances, memory and rechecking space |
| Scary mobs | Detection, cooldown and fleeing |
| Player actions and panic | Hits, witnesses, panic movement, scared sounds and simultaneous call limit |
| Performance | Search limits, shelter capacity, sound and particle limits |
| Diagnostics | Detailed server logging |

### Mob List Pickers

Search by name or ID. Farm Animals starts with the passive filter and Scary
Mobs starts with the monster filter. Switch to **All mobs** to broaden the
results. The number beside Edit counts configured entries, so a tag counts
once regardless of how many mobs it contains.

**Add Custom** accepts a lowercase entity ID such as `modname:entity` or
a tag such as `#minecraft:undead`. You can prepare an entry for a mod that
isn't loaded. The dialog checks the format and warns about duplicates.

Mob and block pickers use the world's loaded tags while playing. At the
title screen they preview bundled data, which can differ from server data
packs. Removing one member of a selected tag requires confirmation because
the menu replaces the tag with individual IDs for the remaining members.
Future changes to that tag will no longer apply to the list.

### Soft Block Picker

The soft block picker includes:

- Search.
- Known block tags.
- Known blocks.
- Custom direct block entries.
- Custom block tag entries.
- Item previews for blocks and tags when possible.
- Reset list button.

Custom soft block entries accept:

```text
modname:block
#modname:tag
```

For tag previews, the screen tries registry tag contents first and can also read
block tag JSON resources from available resource/classpath data.

## Config File

The config file path is:

```text
config/salts_animal_farm.json
```

If the file does not exist, the mod writes the default config.

If the file loads successfully, the mod sanitizes it and writes the sanitized
version back to disk.

If the file cannot be read or parsed, the mod logs a warning and uses defaults
for that run.

The config file is loaded during mod initialization. Manual edits take effect
after `/animalfarm reload` (operator) or a full game/server restart. The menu
applies confirmed changes locally.

## Full Default Config Values

Upgrades preserve the configured local search radius and explicit rain setting.
The old `comfortSearchSamples` and `comfortOutcomeCopyRadius` settings are
retired. Missing memory and scheduler settings use the defaults below.

```json
{
  "enableMod": true,
  "Farm Animals": [
    "minecraft:cow",
    "minecraft:mooshroom",
    "minecraft:pig",
    "minecraft:sheep",
    "minecraft:chicken",
    "minecraft:rabbit"
  ],
  "Scary Mobs": [
    "#minecraft:undead",
    "#minecraft:raiders",
    "minecraft:creeper",
    "minecraft:enderman",
    "minecraft:warden",
    "minecraft:creaking",
    "minecraft:spider",
    "minecraft:cave_spider",
    "minecraft:silverfish",
    "minecraft:endermite"
  ],
  "Soft Blocks": [
    "#minecraft:wool",
    "#minecraft:wool_carpets",
    "minecraft:hay_block",
    "minecraft:clay",
    "minecraft:moss_block",
    "minecraft:moss_carpet",
    "minecraft:pale_moss_block",
    "minecraft:pale_moss_carpet"
  ],
  "preset": "dynamic",
  "minimumWeight": 1,
  "maximumWeight": 8,
  "positiveTaskStreakThreshold": 2,
  "negativeTaskStreakThreshold": 1,
  "loseWeightWhenHitByPlayer": true,
  "loseWeightWhenWitnessingAnimalDeath": false,
  "sickMovementSpeedMultiplier": 0.7,
  "allowNonBredAnimalsToBecomeSick": false,
  "onlyBredAnimalsUseWeightAndComfort": false,
  "showWeightOnRightClick": false,
  "showCareOnShiftRightClick": false,
  "enableRainBehavior": true,
  "comfortTaskAverageDelayTicks": 4000,
  "comfortTaskDelayJitterTicks": 2000,
  "comfortSearchRadius": 8,
  "comfortVerticalSearch": 4,
  "comfortSpaceRetargetIntervalTicks": 40,
  "comfortMaxPathChecksPerSearch": 12,
  "comfortPathfindingBudgetPerTick": 64,
  "comfortSearchesPerChunk": 4,
  "comfortSearchesPerServer": 64,
  "comfortRainSearchReserve": 32,
  "comfortMemoryRadius": 24,
  "comfortLingerTicks": 20,
  "comfortTaskReachTimeoutTicks": 200,
  "comfortMaxTaskTicks": 600,
  "comfortMoveSpeed": 1.0,
  "hostileScareRadius": 16,
  "hostileScanIntervalTicks": 40,
  "hostileScanRandomOffsetTicks": 20,
  "hostileScareCooldownTicks": 200,
  "hostileFleeSpeed": 1.3,
  "killWitnessRadius": 32,
  "maxKillWitnesses": 64,
  "franticDurationTicks": 200,
  "franticRepathTicks": 20,
  "franticMoveSpeed": 1.35,
  "enable_detailed_debug_information": false,
  "comfortFeedbackBudgetPerAreaTick": 64,
  "enableScaredSounds": true,
  "maxSimultaneousScaredSounds": 3
}
```

## Config Sanitization

Config values are sanitized on load and save.

| Field | Sanitization |
| --- | --- |
| `enableMod` | `null` falls back to default. |
| `Farm Animals` | `null` falls back to default. Blank entries are removed and remaining entries are trimmed. |
| `Scary Mobs` | `null` falls back to default. Blank entries are removed and remaining entries are trimmed. |
| `Soft Blocks` | `null` falls back to default. Blank entries are removed and remaining entries are trimmed. |
| `preset` | Invalid or missing preset falls back to `dynamic`. |
| `minimumWeight` | At least `0`. |
| `maximumWeight` | Must be greater than `minimumWeight`; otherwise becomes at least the default maximum or the sanitized minimum. |
| `positiveTaskStreakThreshold` | At least `1`; `null` falls back to default. |
| `negativeTaskStreakThreshold` | At least `1`; `null` falls back to default. |
| `loseWeightWhenHitByPlayer` | `null` falls back to default. |
| `loseWeightWhenWitnessingAnimalDeath` | `null` falls back to default. |
| `sickMovementSpeedMultiplier` | At least `0.05`; `null` falls back to default. |
| `allowNonBredAnimalsToBecomeSick` | `null` falls back to default. |
| `showWeightOnRightClick` | Defaults to `false`. |
| `showCareOnShiftRightClick` | Defaults to `false`, including in existing configs without this setting. |
| `onlyBredAnimalsUseWeightAndComfort` | `null` falls back to default. |
| `enableRainBehavior` | `null` falls back to default. |
| `comfortTaskAverageDelayTicks` | At least `200`. |
| `comfortTaskDelayJitterTicks` | At least `0`. |
| `comfortSearchRadius` | At least `2`. |
| `comfortVerticalSearch` | At least `1`. |
| `comfortSpaceRetargetIntervalTicks` | Missing or non-positive values fall back to default; otherwise at least `10`. |
| `comfortMaxPathChecksPerSearch` | Missing or non-positive values fall back to default; otherwise at least `1`. |
| `comfortPathfindingBudgetPerTick` | Missing or non-positive values fall back to default; otherwise at least `8`. |
| `comfortMemoryRadius` | Missing values use `24`. Clamped to `0`–`64`. |
| `comfortSearchesPerChunk` | Range 1–64. Missing or nonpositive values use 4. |
| `comfortSearchesPerServer` | Range 1–512. Missing or nonpositive values use 64. |
| `comfortRainSearchReserve` | Range 1–256. Missing or nonpositive values use 32. |
| `comfortLingerTicks` | At least `1`. |
| `comfortTaskReachTimeoutTicks` | At least `20`. |
| `comfortMaxTaskTicks` | At least `20`. |
| `comfortMoveSpeed` | At least `0.1`. |
| `hostileScareRadius` | At least `4`. |
| `hostileScanIntervalTicks` | At least `5`. |
| `hostileScanRandomOffsetTicks` | At least `0`. |
| `hostileScareCooldownTicks` | At least `1`. |
| `hostileFleeSpeed` | At least `0.1`. |
| `killWitnessRadius` | At least `4`. |
| `maxKillWitnesses` | At least `1`. |
| `franticDurationTicks` | At least `20`. |
| `franticRepathTicks` | At least `5`. |
| `franticMoveSpeed` | At least `0.1`. |
| `enableScaredSounds` | Defaults to `true` for existing configs. |
| `maxSimultaneousScaredSounds` | Defaults to `3` and is clamped to `1..16`. |
| `enable_detailed_debug_information` | Boolean as provided. |

## Detailed Debug Logging

The config field:

```json
"enable_detailed_debug_information": false
```

When enabled, the server logs verbose comfort-task diagnostics.

Each record includes the task, action, animal position, target, walks
and retries. The goal logs state changes and outcomes, skipping individual
candidate checks.

Diagnostics are built lazily after a shared limit of 64 messages per server tick
and skip unloaded chunk neighborhoods. Search work also has shared per-tick
budgets. Goals are installed only for configured animals during server AI, after
saved state has loaded. For normal care inspection, use `/animalfarm inspect`
or enable **Shift-Right-Click Care**.

## Networking Payloads

The mod registers clientbound custom payloads for:

- Opening the config screen.
- Toggling debug farm data rendering.
- Sending per-animal debug lines.
- Sending the configured species and per-animal size and sickness changes.
- Requesting one scared call with the animal ID and simultaneous playback limit.

Forge and NeoForge use protocol version `4`. Install matching versions on both sides.

Payload ids:

- `salts_animal_farm:open_config_screen`
- `salts_animal_farm:render_debug_farm_data`
- `salts_animal_farm:farm_debug_data_v2`
- `salts_animal_farm:farm_animal_state_v3`
- `salts_animal_farm:scared_sound`

## Rendering Changes

Client rendering changes include:

- Farm animals use the matching size tier and optional sick skin.
- When the debug overlay is enabled, normal name tag rendering for debugged
  farm animals is replaced with stacked debug lines.
- The config screen uses entity and item previews where available.

## Mixin And Event Integration Summary

Runtime behavior is added through mixins plus loader-specific event adapters.
All six gameplay ports include the 0.3 scheduler, bounded search helpers,
networking changes, config safeguards, and lifecycle cleanup.

Common mixin behavior:

- `AnimalMixin`
  - Stores Salt's Animal Farm data on animals.
  - Ticks frantic/scare/rain/sick state.
  - Clamps weight.
  - Applies sick movement speed.
  - Prevents sick animals from entering love mode.
  - Prevents mating if either configured parent is sick.
  - Marks bred children as able to become sick.
- `MobMixin`
  - Lazily adds goals when a server-side animal first becomes managed.
  - Runtime config/list changes can make previously unmanaged animals eligible.
- `LivingEntityLootMixin`
  - Replaces configured farm animal loot with weight-scaled loot rolls.
  - Prevents sick configured farm animals from dropping experience.
- `WalkNodeEvaluatorMixin`
  - Blocks exposed rain path nodes for sheltered configured animals during rain.
- `ShelteredMovementMixin`
  - Keeps voluntary steps under shelter across corners and older paths.
- `LivingEntitySoundAccessor`
  - Allows comfort failure feedback to use the animal's hurt sound.
- Client renderer mixins
  - Select sick skins and render cached torso sizes.
  - Render stacked debug labels.
  - Expose entity renderers for config-screen previews on newer targets.

Loader event behavior:

- Registers commands.
- Checks for appearance changes every `10` ticks.
- Sends debug data for players who enabled the overlay.
- Clears state when players disconnect.
- Handles player damage fear.
- Handles player-caused death witnesses.
- Handles the optional empty-hand weight and care shortcuts.

## Practical Farm Design Notes

Because animals now look for comfort, good farms benefit from:

- Roofed shelter for rain.
- Open pasture space.
- Water along the edges of pens.
- Shade and sunlight access.
- Soft bedding blocks for nighttime naps.
- Bright areas for nighttime comfort.
- Enough animals of the same type for friend tasks.
- Protection from hostile mobs.
- Avoiding overcrowded pens.

The mod makes animal pens more than storage boxes. A better designed farm can
produce healthier, heavier, more valuable animals.


## 0.3 Optimization Pass

This historical audit covers the original 0.3 implementation. On every supported version the
[updated comfort system](#location-memory-and-exploration) supersedes
the outcome cache, ranked targets, occupancy snapshots and search slices
described below. The shared scheduler limits and 3 ms soft guard still apply.

All fourteen version/loader variants remain in the same branch/folder layout.
Existing farming rules, independent loot rolls, sick breeding restrictions, and
rain exposure accounting are preserved. Outcome copying remains opt-in and off by
default. Cosmetic/debug rates and diagnostic permissions changed as described below.

### Work Scheduling and Limits

A separate scheduler belongs to each logical server and resets on its server tick,
independent of dimension game times. Normal tasks and urgent cover/panic work use
rotating queues. Each search keeps its task, cursor, sampled positions, and pending
probe/path across slices. Budget deferral and invalidation are neutral, including
retarget searches; rain exposure continues to tick independently. Queued work is
cancelled on danger, removal, relevant movement, or config replacement. Server stop
releases queues, interests, caches, and pending config writes.

Per server tick:

| Work | Admission limit |
| --- | ---: |
| Candidate/scoring operations | 4,096 |
| Occupancy index inserts/cell probes/AABB comparisons | 8,192 |
| Normal mod-initiated paths | `comfortPathfindingBudgetPerTick` (default 64) |
| Reserved emergency paths | max(4, normal path limit / 4) |
| Paths per individual search slice | `comfortMaxPathChecksPerSearch` (default 12) |
| Detailed diagnostic records | 64 |

Search slices use at most 64 candidate operations; occupancy-index preparation
also resumes in batches. A 3 ms elapsed-time guard stops admission between work
units. This is a soft guard: one vanilla entity query or pathfinder invocation
can exceed it, and vanilla/other-mod AI is outside these limits. SPACE keeps only
64 ranked positions at a time and refills in exact score/visitation order, so a
reachable target below the first batch is retained. Occupancy uses local spatial
buckets and resumable exact AABB probes. Search-time occupancy is a snapshot;
selected destinations are checked again against the live world before use.

Validated paths are reused rather than discarded. Coordinate repaths, friend
updates, frantic movement, and hostile fleeing use the same admission service,
with separate emergency credits and paced retries. Initial rain-cover admission
is staggered by entity id. Rain/shelter caches use weak level ownership, packed
position keys, and footprint-aware per-tick results.

`/animalfarm performance` reports current/peak credits, pending work, and the
largest observed scheduler slice in microseconds. The reported slice is mod queue
work, not whole-server MSPT. It does not establish an FPS or speedup percentage.

### Config Migration and Cosmetic Controls

Existing JSON files remain readable. Missing optional values receive defaults;
out-of-range settings are normalized on load with a log message. Presets retain
their existing ordinary ranges. Custom safety ceilings are:

| Setting | Supported maximum |
| --- | ---: |
| Minimum / maximum weight | 63 / 64 |
| Search radius / vertical range / random samples | 32 / 16 / 256 |
| Path checks per slice / normal paths per tick | 64 / 256 |
| Hostile, witness, or outcome-copy radius | 64 |
| Witnesses per death | 256 |
| Movement/sickness multipliers | 16, with finite numeric validation |
| Comfort average delay / jitter | 12,000,000 / 6,000,000 ticks |
| Hostile scan interval / offset / cooldown | 12,000,000 / 6,000,000 / 12,000,000 ticks |
| Linger, reach timeout, retarget interval, frantic repath | 12,000 ticks |
| Maximum active comfort duration | 24,000 ticks |
| Frantic duration | 12,000,000 ticks |

`comfortFeedbackBudgetPerAreaTick` defaults to `64`: at most 64 comfort and fear
feedback bursts per 16x16 horizontal area per tick. Set it to `0` for unlimited feedback, or
choose `1..1024`. Weight, task statistics, fear state, and loot are never skipped by
this cosmetic limit. This setting is available in JSON and under **Performance → Feedback per Tick**.

### Audit Coverage

| Audit finding | 0.3 implementation |
| --- | --- |
| F01 | Ordered perimeter cursor; mutable candidate positions; retained targets are immutable. |
| F02 | Fair resumable search, independent candidate/occupancy/path credits, and soft time admission. |
| F03 | Spatial occupancy buckets, resumable probes/index building, cached scoring invariants, exact 64-position refill batches. |
| F04 | Reuse validated paths; admit and pace all mod-created navigation requests. |
| F05 | Resume cover cursors/deep checks, memoize tested positions, stagger storm admission. |
| F06 | Reconcile modifiers on state/value changes; repair external removal without repeated replacement. |
| F07 | Clamp once in the normal AI path; cache parsed presets/custom effective values. |
| F08 | One per-animal/tick nearest-visible threat snapshot, shared by comfort and fleeing. |
| F09 | Cached footprint/danger/config-aware rain policy, with node-specific exposure tests. |
| F10 | Spatial queries, appearance changes, lifecycle resets and batched updates. |
| F11 | Early Fabric capability checks; bounded legacy debug construction and abortable existence queries. |
| F12 | Compact debug fields, 4 Hz sampling, unchanged-entry component reuse. |
| F13 | Volatile render-state flags/immutable line lists replace weak render maps; nearest-64 label budget and distance detail. |
| F14 | Legacy settings/filtered rows are cached by settings, query, filters, size, and difficulty. |
| F15 | Screen-owned catalogs/parsed tag resources/previews, invalidated for resources, tags, language, and worlds. |
| F16 | Cache unavailable previews and reflection metadata; keep submitted render states frame-owned. |
| F17 | Immediate immutable config publication, no-op suppression, debounced persistence, exit flush. |
| F18 | Finite numbers, safe random arithmetic, explicit supported bounds and migration notices. |
| F19 | Atomic matcher bundles, category reuse, direct object membership caching; tag membership remains live on reload. |
| F20 | Lazy goal attachment; meaningful/previously saved state is retained without writing full data to unrelated animals. |
| F21 | Server-clock budgets, weak level caches, explicit stop cleanup. |
| F22 | Disabled mode allocates no result records; generation-scoped source filtering, copied results cannot propagate. |
| F23 | Stream independent loot rolls into the existing consumer; legacy ports already use this API. |
| F24 | Reserved, paced panic/flee paths; unchanged simulation with configurable cosmetic burst limits. |
| F25 | Lazy/bounded logs, operator diagnostic tools, cooldowns, bounded nearest bulk selection. |
| F26 | Same pure cursor/ranking helpers and regression suite across six ports; all twelve loaders build/test. |

Version-specific rendering/mixin APIs remain in their version folders. Optional
ideas from the audit that require changing farming semantics, such as enabling
outcome copying globally, approximating top-K target selection, or multiplying one
loot roll, are not used. Rendering state reuse across frames is also avoided;
reflection metadata and immutable display data are the reusable pieces.

### Reproducible Validation and Packaging

```powershell
.\gradlew.bat build
.\gradlew.bat :1.20.1:common:optimizationRegression :1.21.1:common:optimizationRegression :1.21.11:common:optimizationRegression :26.1.2:common:optimizationRegression :26.2:common:optimizationRegression :26.3:common:optimizationRegression :26.4.1:common:optimizationRegression --init-script scripts/optimization-tests.init.gradle
py scripts/verify-servers.py --optimization
py scripts/verify-servers.py --optimization --target 26.4.1:fabric --stress-animals 64
py scripts/verify-servers.py --comfort
py scripts/package-release.py
```

The regression suite executes actual common classes on each pinned Minecraft
classpath: ordered ring equivalence, exact ranked refills with ties, finite/config
limits, independent credit exhaustion, queue rotation, dense-herd packet batching,
recovery/reset behavior, compact debug codecs, and unchanged-entry component reuse.
The isolated server scenarios additionally exercise all default farm animals,
weighted/sick loot, deferral neutrality, actual success/failure, normal/emergency
path admission, SPACE occupancy work, rain accounting, and unmanaged/old NBT state.
Reports and console logs remain under `build/compatibility-smoke/`.

Use the matching jar from `build/Salts-Animal-Farm-0.3.1-all-versions.zip`. Its manifest
records all fourteen jar hashes and metadata versions. Install one variant per game
instance. Client visual layout, multiplayer tracking latency, and real-world
JFR/MSPT/FPS profiling still warrant in-game verification; compile/functional checks
are not a claim of a measured speedup over 0.2.

## 0.3.1 Report Fix Validation

`gradlew.bat --init-script scripts/report-tests.init.gradle reportRegression`
checks every pinned version's client injection owners, default-list migration,
and strict config reloads. It reads real Minecraft
bytecode, so inherited-method injection errors fail without opening a game window.
Use `py scripts/verify-servers.py --optimization --report-fixes` for isolated
runtime checks on all fourteen loader targets, including debug logging and reloads.

For real Fabric client mixin application and optional Mod Menu factory checks,
run the following, substituting any supported Minecraft version:

```powershell
.\gradlew.bat --init-script scripts/client-smoke.init.gradle -PclientSmokeId=local -PincludeModMenu :1.21.1:fabric:runClient
```

The test-only prelaunch mod exits before opening a window or
loading a world, and is stored only under `build/client-smoke/`. Omit
`-PincludeModMenu` to verify optional-dependency behavior. Check the final
installable jars with `py scripts/verify-report-artifacts.py`.

To check a particular Fabric Loader version, also pass
`'-PclientSmokeLoaderVersion=0.20.1'` (quote the whole argument in PowerShell).
