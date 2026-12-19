"""Dedicated server checks for shelter selection, movement and comfort in rain."""

EXPECTED = {
    "SAF_NEAREST_GLASS", "SAF_EDGE_DRY", "SAF_RAIN_LOSS", "SAF_NO_DESERT_RAIN",
    "SAF_NO_SNOW_RAIN", "SAF_INDOOR_NAP", "SAF_INDOOR_WATER", "SAF_INDOOR_FRIEND",
    "SAF_DRY_CROWD", "SAF_SINGLE_PIG", "SAF_OCCUPIED_MEMORY", "SAF_SKY_SKIPPED",
    "SAF_BLOCKED_GAP", "SAF_ROOF_REMOVED", "SAF_SHELTER_RESET", "SAF_CLEAR_SKY",
}


def spawn(kind, tag, x, z, wet=0, idle=False):
    return (f'summon minecraft:{kind} {x} -60 {z} '
            f'{{Tags:["{tag}"],PersistenceRequired:1b,NoAI:{int(idle)}b,'
            f'SaltsAnimalFarm:{{Weight:4,Bred:1b,CanBecomeSick:1b,RainExposureTicks:{wet}}}}}')


def check(tag, data, marker, area=""):
    return f"execute if entity @e[tag={tag},{area}nbt={{SaltsAnimalFarm:{{{data}}}}}] run say SAF_{marker}"


def task(tag, name):
    return f"execute at @e[tag={tag},limit=1] run animalfarm task {name} 1"


def route_checks(output):
    lines = [line for line in output.splitlines() if "[AnimalComfort]" in line]
    # Vanilla can wander during the stagger before admission. Inspect the first
    # pig's actual destination before the crowd spawns, not its exact start block.
    first = next((line for line in output.split("SAF_NEAREST_GLASS", 1)[0].splitlines()
                  if "[AnimalComfort] pig#" in line and "task=cover walking" in line), "")
    return {
        "nearest_first": "target=BlockPos{x=2, y=-60, z=40} walks=0 retargets=0" in first,
        "same_block_centering": any("task=cover walking pos=BlockPos{x=0, y=-60, z=60} "
                                    "target=BlockPos{x=0, y=-60, z=60}" in line for line in lines),
        "no_wet_shortcut": not any("task=nap walking" in line and "z=64}" in line for line in lines),
    }


def timeline():
    dry = 'RainExposureTicks:0,LastComfortTaskResult:"Covered",TotalFailedTasks:0'
    untouched = "Weight:4,RainExposureTicks:0,TotalFailedTasks:0"
    return [
        (0, ["difficulty peaceful", "time set day", "gamerule minecraft:spawn_mobs false",
             "forceload add -48 32 47 111", "weather rain", "scoreboard objectives add wet dummy"]),
        (3, [
            # One small, transparent roof and a larger roof. The first pig has a free choice.
            "setblock 2 -57 40 glass", "fill 6 -57 37 10 -57 43 oak_planks",
            spawn("pig", "first", 0.5, 40.5),
            # Its feet are already in the right column, but most of one side is exposed.
            "setblock 0 -58 60 oak_planks", spawn("cow", "edge", 0.905, 60.5),
            spawn("pig", "wet", -32.5, 40.5, wet=2390),
            "fillbiome -44 -64 76 -24 -48 100 desert",
            "fillbiome 24 -64 76 44 -48 100 snowy_plains",
            spawn("cow", "hot", -34.5, 88.5, wet=2390),
            spawn("cow", "cold", 34.5, 88.5, wet=2390),
            # A dry lane and two islands separated by an exposed column.
            "fill 20 -57 40 30 -57 41 oak_planks", "setblock 27 -61 40 white_wool",
            spawn("cow", "care", 20.5, 40.5), task("care", "nap"),
            "setblock 20 -57 64 glass", "setblock 22 -57 64 glass",
            "setblock 22 -61 64 white_wool", spawn("sheep", "island", 20.5, 64.5),
            task("island", "nap"),
            # The next sheep will start beyond its own local radius.
            "fill -18 -57 58 -14 -57 62 oak_planks", spawn("sheep", "guide", -20.5, 60.5),
        ]),
        (7, [
            check("first", dry, "NEAREST_GLASS", "x=2,y=-60,z=40,dx=0,dy=2,dz=0,"),
            check("wet", "Weight:3,TotalFailedTasks:0", "RAIN_LOSS"),
            check("hot", untouched, "NO_DESERT_RAIN"), check("cold", untouched, "NO_SNOW_RAIN"),
            check("care", 'LastComfortTask:"nap",TotalSuccessfulTasks:1,RainExposureTicks:0', "INDOOR_NAP"),
            "setblock 26 -61 39 water", "setblock 27 -61 39 water", task("care", "water"),
            *[spawn("pig", "crowd", 0.5 - 1.4 * (i // 5), 40.5 + (i % 5 - 2) * 1.4) for i in range(10)],
            spawn("sheep", "distant", -29.5, 60.5),
            task("first", "sunlight"),
        ]),
        (4, [
            check("care", 'LastComfortTask:"water",TotalSuccessfulTasks:2,RainExposureTicks:0', "INDOOR_WATER"),
            spawn("cow", "partner", 28.5, 40.5, idle=True), task("care", "friend"),
            task("first", "space"),
        ]),
        (3, [task("first", "stars")]),
        (3, [task("first", "shade")]),
        # Include a full retry interval for animals displaced while entering the barn.
        (15, [
            check("edge", dry, "EDGE_DRY", "x=0,y=-60,z=60,dx=0,dy=2,dz=0,"),
            check("care", 'LastComfortTask:"friend",TotalSuccessfulTasks:3,RainExposureTicks:0', "INDOOR_FRIEND"),
            check("first", "TotalSuccessfulTasks:0,TotalFailedTasks:0,RainExposureTicks:0", "SKY_SKIPPED"),
            check("island", "TotalSuccessfulTasks:0,RainExposureTicks:0", "BLOCKED_GAP",
                  "x=20,y=-60,z=64,dx=0,dy=2,dz=0,"),
            check("distant", dry, "OCCUPIED_MEMORY", "x=-18,y=-60,z=58,dx=4,dy=2,dz=4,"),
            "execute store result score group wet run execute if entity "
            "@e[tag=crowd,x=6,y=-60,z=37,dx=4,dy=2,dz=6,nbt={SaltsAnimalFarm:{RainExposureTicks:0}}]",
            "execute if score group wet matches 10 run say SAF_DRY_CROWD",
            "execute store result score small wet run execute if entity "
            "@e[type=pig,x=2,y=-60,z=40,dx=0,dy=2,dz=0]",
            "execute if score small wet matches 1 run say SAF_SINGLE_PIG",
            "setblock 0 -58 60 air", "animalfarm performance",
        ]),
        (2, [
            "execute as @e[tag=edge] store result score @s wet run data get entity @s SaltsAnimalFarm.RainExposureTicks",
            "execute if entity @e[tag=edge,scores={wet=1..}] run say SAF_ROOF_REMOVED",
            "weather clear",
        ]),
        # Rain intensity takes about four seconds to fade below Level.isRaining().
        (6, [check("edge", untouched, "SHELTER_RESET"), task("edge", "sunlight")]),
        (2, [
            check("edge", 'LastComfortTask:"sunlight",TotalSuccessfulTasks:1', "CLEAR_SKY"),
            "animalfarm performance", "save-all flush", "say SAF_SMOKE_COMPLETE", "stop",
        ]),
    ]
