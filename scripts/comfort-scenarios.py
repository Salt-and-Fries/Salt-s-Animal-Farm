"""Controlled Minecraft 26.3 farm layouts for verify-servers.py --comfort."""
EXPECTED = {
    "SAF_BEHIND_WALL", "SAF_DANGER_BLOCKED", "SAF_DANGER_CLEARED",
    "SAF_LOCAL_WATER", "SAF_PERSONAL_RETURN", "SAF_SHARED_RETURN", "SAF_FORGOT_WATER",
    "SAF_STALE_HINT", "SAF_BLOCKED_MEMORY", "SAF_CARPET_NAP", "SAF_WATER_IN_TRANSIT",
    "SAF_MEMORY_SAVED", "SAF_MEMORY_DISABLED", "SAF_EXPLORED_NAP",
    "SAF_FENCE_REJECTED", "SAF_FRIEND_ALTERNATE", "SAF_COVER_NEUTRAL",
}


def spawn(kind, name, x, z, idle=False):
    return (f'summon minecraft:{kind} {x + .5} -60 {z + .5} '
            f'{{Tags:["{name}"],PersistenceRequired:1b,NoAI:{int(idle)}b,'
            'SaltsAnimalFarm:{Weight:4,Bred:1b,CanBecomeSick:1b}}')


def task(name, kind):
    return f"execute at @e[tag={name},limit=1] run animalfarm task {kind} 1"


def check(name, data, marker):
    return f"execute if entity @e[tag={name},nbt={{SaltsAnimalFarm:{{{data}}}}}] run say {marker}"


def route_checks(output):
    # The animals must have routed directly to the hint, and the sheep must have
    # explored before finding its bed. Checking totals alone would miss either regression.
    lines = output.splitlines()
    return {
        "personal_routes": sum("task=water walking pos=BlockPos{x=-20," in line and
                               "target=BlockPos{x=0, y=-60, z=40} walks=0" in line for line in lines) == 2,
        "shared_route": any("task=water walking pos=BlockPos{x=0, y=-60, z=60} "
                            "target=BlockPos{x=0, y=-60, z=40} walks=0" in line for line in lines),
        "explored": any("task=nap satisfied" in line and "walks=1" in line for line in lines),
    }


def timeline():
    return [
        (0, ["difficulty peaceful", "weather clear", "time set day", "forceload add -32 32 32 95"]),
        (1, [
            # Learn a drinking location from a real visit, with no search required.
            "setblock 1 -61 40 minecraft:water",
            spawn("cow", "teacher", 0, 40),
            task("teacher", "water"),
            # A fenced lane has one possible exploration direction and a bed beyond radius 8.
            "fill -1 -60 69 19 -60 69 minecraft:oak_fence",
            "fill -1 -60 71 19 -60 71 minecraft:oak_fence",
            "setblock -1 -60 70 minecraft:oak_fence",
            "setblock 19 -60 70 minecraft:oak_fence",
            "setblock 14 -61 70 minecraft:white_wool",
            spawn("sheep", "explorer", 0, 70),
            task("explorer", "nap"),
            "setblock -22 -60 80 minecraft:white_carpet",
            spawn("sheep", "carpet", -26, 80), task("carpet", "nap"),
            # These pigs are two blocks apart, but cannot meet through a fence.
            "fill -1 -60 50 3 -60 52 minecraft:oak_fence",
            "setblock 0 -60 51 air", "setblock 2 -60 51 air",
            spawn("pig", "isolated", 0, 51), spawn("pig", "behind", 2, 51, True),
            task("isolated", "friend"),
            # The nearest friend is walled off. The one farther west is reachable.
            "fill 1 -60 81 3 -59 83 minecraft:stone",
            "fill 2 -60 82 2 -59 82 air",
            spawn("pig", "social", 0, 82), spawn("pig", "blocked", 2, 82, True),
            spawn("pig", "available", -6, 82, True), task("social", "friend"),
            "fill 16 -57 76 22 -57 82 minecraft:oak_planks",
            spawn("chicken", "sheltered", 19, 79), task("sheltered", "cover"),
        ]),
        (2, [
            check("teacher", 'LastComfortTask:"water",TotalSuccessfulTasks:1', "SAF_LOCAL_WATER"),
            check("sheltered", 'LastComfortTaskResult:"Covered",Weight:4,TotalSuccessfulTasks:0,TotalFailedTasks:0',
                  "SAF_COVER_NEUTRAL"),
            "data merge entity @e[tag=teacher,limit=1] {CanPickUpLoot:1b}",
            "execute as @e[tag=teacher] if data entity @s SaltsAnimalFarm.ComfortMemory.water run say SAF_MEMORY_SAVED",
            # Start airborne so a temporarily unavailable path cannot blacklist a real visit.
            "tp @e[tag=teacher] -19.5 -59 40.5",
            task("teacher", "water"),
            spawn("cow", "student", 0, 60), task("student", "water"),
            # This cow has the same hint but no gate or reachable water.
            "fill 6 -60 39 8 -60 41 minecraft:oak_fence",
            "setblock 7 -60 40 air", spawn("cow", "penned", 7, 40), task("penned", "water"),
        ]),
        (17, [
            check("teacher", 'LastComfortTask:"water",TotalSuccessfulTasks:2', "SAF_PERSONAL_RETURN"),
            check("student", 'LastComfortTask:"water",TotalSuccessfulTasks:1', "SAF_SHARED_RETURN"),
            check("explorer", 'LastComfortTask:"nap",TotalSuccessfulTasks:1,TotalFailedTasks:0', "SAF_EXPLORED_NAP"),
            check("isolated", "TotalSuccessfulTasks:0,TotalFailedTasks:1", "SAF_FENCE_REJECTED"),
            check("social", 'LastComfortTask:"friend",TotalSuccessfulTasks:1', "SAF_FRIEND_ALTERNATE"),
            check("penned", "TotalSuccessfulTasks:0,TotalFailedTasks:1", "SAF_BLOCKED_MEMORY"),
            check("carpet", 'LastComfortTask:"nap",TotalSuccessfulTasks:1', "SAF_CARPET_NAP"),
            "tp @e[tag=teacher] -19.5 -60 40.5", task("teacher", "water"),
        ]),
        (2, [
            "execute as @e[tag=teacher,nbt={SaltsAnimalFarm:{TotalSuccessfulTasks:2}}] "
            "if data entity @s SaltsAnimalFarm.ComfortMemory.water run say SAF_WATER_IN_TRANSIT",
            "setblock 1 -61 40 minecraft:grass_block",
            "tp @e[tag=student] 0.5 -60 60.5", task("student", "water"),
        ]),
        (3, [
            "execute as @e[tag=teacher,nbt={SaltsAnimalFarm:{TotalSuccessfulTasks:2}}] "
            "unless data entity @s SaltsAnimalFarm.ComfortMemory.water run say SAF_FORGOT_WATER",
            "execute as @e[tag=student,nbt={SaltsAnimalFarm:{TotalSuccessfulTasks:1}}] "
            "unless data entity @s SaltsAnimalFarm.ComfortMemory.water run say SAF_STALE_HINT",
            'SAF_CONFIG_EDIT {"comfortMemoryRadius": 0}', "animalfarm reload",
        ]),
        (1, [
            "setblock 1 -61 40 minecraft:water",
            spawn("cow", "disabled", 0, 40), task("disabled", "water"),
        ]),
        (2, [
            "execute as @e[tag=disabled,nbt={SaltsAnimalFarm:{TotalSuccessfulTasks:1}}] "
            "unless data entity @s SaltsAnimalFarm.ComfortMemory run say SAF_MEMORY_DISABLED",
            # Rebind registry tags. Both animals share an 8-block area. Only one
            # can see the husk, which is identified through the undead tag.
            "difficulty normal", "gamerule minecraft:spawn_mobs false", "reload",
        ]),
        (3, [
            "fill 23 -60 48 26 -57 53 minecraft:stone",
            "fill 24 -60 49 25 -57 52 air",
            spawn("husk", "threat", 24, 49, True),
            spawn("cow", "visible", 25, 51), spawn("cow", "hidden", 27, 51),
            "execute positioned 26.5 -60 51.5 run animalfarm task sunlight 2",
        ]),
        (3, [
            check("hidden", 'LastComfortTask:"sunlight",TotalSuccessfulTasks:1', "SAF_BEHIND_WALL"),
            check("visible", "TotalSuccessfulTasks:0,TotalFailedTasks:0", "SAF_DANGER_BLOCKED"),
            "kill @e[tag=threat]",
        ]),
        (4, [
            check("visible", 'LastComfortTask:"sunlight",TotalSuccessfulTasks:1', "SAF_DANGER_CLEARED"),
            "animalfarm performance", "save-all flush", "say SAF_SMOKE_COMPLETE", "stop",
        ]),
    ]
