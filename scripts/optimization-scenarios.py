"""Command timelines for the real dedicated-server optimization regression checks."""


def timeline(animal_count=8):
    setup = [
        "weather clear", "time set day", "forceload add -32 -16 32 48",
        "fill -16 -58 4 16 -58 40 minecraft:air",
        "fill -8 -60 16 -8 -60 28 minecraft:oak_fence",
        "fill 8 -60 16 8 -60 28 minecraft:oak_fence",
        "fill -8 -60 16 8 -60 16 minecraft:oak_fence",
        "fill -8 -60 28 8 -60 28 minecraft:oak_fence",
        "scoreboard objectives add saf_opt_before dummy",
        "scoreboard objectives add saf_opt_after dummy",
        "scoreboard objectives add saf_opt_count dummy",
        'summon minecraft:horse 25 -60 20 {Tags:["saf_opt_unmanaged"],NoAI:1b,PersistenceRequired:1b}',
        'summon minecraft:horse 28 -60 20 {Tags:["saf_opt_retained"],NoAI:1b,PersistenceRequired:1b,SaltsAnimalFarm:{Weight:7,Bred:1b,CanBecomeSick:1b}}',
    ]
    for i in range(animal_count):
        setup.append(f'summon minecraft:cow {(i % 4) * 2 - 3} -60 {20 + (i // 4) % 3 * 2} '
                     '{Tags:["saf_opt_search"],PersistenceRequired:1b,SaltsAnimalFarm:{Weight:4,Bred:1b,CanBecomeSick:1b}}')
    setup.append(f"execute positioned 0 -60 22 run animalfarm task shade {animal_count}")
    return [
        (0, setup),
        (1, [
            'execute if entity @e[tag=saf_opt_search] unless entity @e[tag=saf_opt_search,nbt=!{SaltsAnimalFarm:{Weight:4}}] run say SAF_OPT_DEFERRAL_NEUTRAL_OK',
            'execute if entity @e[tag=saf_opt_unmanaged] unless entity @e[tag=saf_opt_unmanaged,nbt={SaltsAnimalFarm:{}}] run say SAF_OPT_UNMANAGED_SAVE_OK',
            'execute if entity @e[tag=saf_opt_retained,nbt={SaltsAnimalFarm:{Weight:7}}] run say SAF_OPT_OLD_STATE_RETAINED_OK',
            "animalfarm performance",
        ]),
        (17, [
            "execute as @e[tag=saf_opt_search] store result score @s saf_opt_count run data get entity @s SaltsAnimalFarm.TotalFailedTasks",
            "execute if entity @e[tag=saf_opt_search,scores={saf_opt_count=1..}] run say SAF_OPT_SEARCH_COMPLETED_OK",
            f"execute positioned 0 -60 22 run animalfarm task sunlight {animal_count}",
        ]),
        (2, [
            "execute as @e[tag=saf_opt_search] store result score @s saf_opt_count run data get entity @s SaltsAnimalFarm.TotalSuccessfulTasks",
            "execute if entity @e[tag=saf_opt_search,scores={saf_opt_count=1..}] run say SAF_OPT_GOAL_SUCCESS_OK",
            "setblock 0 -61 22 minecraft:water",
            f"execute positioned 0 -60 22 run animalfarm task water {animal_count}",
        ]),
        (12, [
            "animalfarm performance",
            "execute as @e[tag=saf_opt_search] store result score @s saf_opt_before run data get entity @s SaltsAnimalFarm.Weight",
            'summon minecraft:cow 24 -60 20 {Tags:["saf_opt_space"],PersistenceRequired:1b,SaltsAnimalFarm:{Weight:4,Bred:1b,CanBecomeSick:1b}}',
            'summon minecraft:cow 24 -60 20 {Tags:["saf_opt_space"],PersistenceRequired:1b,SaltsAnimalFarm:{Weight:4,Bred:1b,CanBecomeSick:1b}}',
            'summon minecraft:cow 24 -60 20 {Tags:["saf_opt_space"],PersistenceRequired:1b,SaltsAnimalFarm:{Weight:4,Bred:1b,CanBecomeSick:1b}}',
            'summon minecraft:cow 24 -60 20 {Tags:["saf_opt_space"],PersistenceRequired:1b,SaltsAnimalFarm:{Weight:4,Bred:1b,CanBecomeSick:1b}}',
            'summon minecraft:cow 24 -60 20 {Tags:["saf_opt_space"],PersistenceRequired:1b,SaltsAnimalFarm:{Weight:4,Bred:1b,CanBecomeSick:1b}}',
            'summon minecraft:cow 24 -60 20 {Tags:["saf_opt_space"],PersistenceRequired:1b,SaltsAnimalFarm:{Weight:4,Bred:1b,CanBecomeSick:1b}}',
            'summon minecraft:cow 24 -60 20 {Tags:["saf_opt_space"],PersistenceRequired:1b,SaltsAnimalFarm:{Weight:4,Bred:1b,CanBecomeSick:1b}}',
            'summon minecraft:cow 24 -60 20 {Tags:["saf_opt_space"],PersistenceRequired:1b,SaltsAnimalFarm:{Weight:4,Bred:1b,CanBecomeSick:1b}}',
            "execute positioned 24 -60 20 run animalfarm task space 8",
            "weather rain",
            f"execute positioned 0 -60 22 run animalfarm task cover {animal_count}",
        ]),
        (5, [
            "execute as @e[tag=saf_opt_search] store result score @s saf_opt_count run data get entity @s SaltsAnimalFarm.RainExposureTicks",
            "execute if entity @e[tag=saf_opt_search,scores={saf_opt_count=1..}] run say SAF_OPT_RAIN_EXPOSURE_OK",
            "execute as @e[tag=saf_opt_search] store result score @s saf_opt_after run data get entity @s SaltsAnimalFarm.Weight",
            "scoreboard players set changes saf_opt_count 0",
            "execute as @e[tag=saf_opt_search] unless score @s saf_opt_before = @s saf_opt_after run scoreboard players add changes saf_opt_count 1",
            "execute if score changes saf_opt_count matches 0 run say SAF_OPT_COVER_NEUTRAL_OK",
            "animalfarm performance",
            'summon minecraft:zombie 2 -60 24 {Tags:["saf_opt_threat"],NoAI:1b,PersistenceRequired:1b}',
        ]),
        (5, [
            "animalfarm performance", "save-all flush", "say SAF_SMOKE_COMPLETE", "stop",
        ]),
    ]


EXPECTED = {"SAF_OPT_DEFERRAL_NEUTRAL_OK", "SAF_OPT_SEARCH_COMPLETED_OK", "SAF_OPT_GOAL_SUCCESS_OK",
            "SAF_OPT_UNMANAGED_SAVE_OK", "SAF_OPT_OLD_STATE_RETAINED_OK", "SAF_OPT_RAIN_EXPOSURE_OK", "SAF_OPT_COVER_NEUTRAL_OK"}
