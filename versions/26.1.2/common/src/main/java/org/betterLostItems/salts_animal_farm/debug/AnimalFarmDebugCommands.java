package org.betterLostItems.salts_animal_farm.debug;

import org.betterLostItems.salts_animal_farm.entity.FarmEntityQueries;
import org.betterLostItems.salts_animal_farm.entity.FarmWorkScheduler;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.betterLostItems.salts_animal_farm.api.WeightedFarmAnimal;
import org.betterLostItems.salts_animal_farm.entity.SaltsAnimalFarmConfigLists;
import org.betterLostItems.salts_animal_farm.entity.ai.AnimalComfortGoal;
import org.betterLostItems.salts_animal_farm.network.OpenConfigScreenPayload;
import org.betterLostItems.salts_animal_farm.network.RenderDebugFarmDataPayload;
import org.betterLostItems.salts_animal_farm.platform.SaltsAnimalFarmPlatform;

import java.util.Comparator;
import java.util.List;

public final class AnimalFarmDebugCommands {
    private static final double NEARBY_RADIUS = 32.0D;
    private static final double LOOK_DISTANCE = 8.0D;

    private static final java.util.Map<ServerPlayer, Integer> LAST_COMMAND = new java.util.WeakHashMap<>();

    private AnimalFarmDebugCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("animalfarm")
                .then(Commands.literal("performance").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(context -> {
                            context.getSource().sendSuccess(() -> Component.literal(FarmWorkScheduler.statistics(context.getSource().getServer())), false);
                            return 1;
                        }))
                .then(Commands.literal("inspect").executes(context -> {
                    ServerPlayer player = context.getSource().getPlayerOrException();
                    Animal animal = lookedAtFarmAnimal(player);
                    if (animal == null) {
                        context.getSource().sendFailure(Component.literal("Look at a configured farm animal within 8 blocks."));
                        return 0;
                    }
                    org.betterLostItems.salts_animal_farm.entity.FarmAnimalInspection.show(player, animal);
                    return 1;
                }))
                .then(Commands.literal("reload").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(context -> {
                            try {
                                org.betterLostItems.salts_animal_farm.Salts_animal_farm.CONFIG =
                                        org.betterLostItems.salts_animal_farm.config.ConfigPersistence.reload();
                                context.getSource().sendSuccess(() -> Component.literal("Reloaded Salt's Animal Farm config. Detailed logging: "
                                        + org.betterLostItems.salts_animal_farm.Salts_animal_farm.CONFIG.enableDetailedDebugInformation()), false);
                                return 1;
                            } catch (java.io.IOException | RuntimeException exception) {
                                context.getSource().sendFailure(Component.literal("Could not reload Salt's Animal Farm config; current settings kept. Check the JSON file and server log."));
                                org.betterLostItems.salts_animal_farm.Salts_animal_farm.LOGGER.warn("Failed to reload Salt's Animal Farm config", exception);
                                return 0;
                            }
                        }))
                .then(Commands.literal("config")
                        .executes(AnimalFarmDebugCommands::openConfigScreen))
                .then(Commands.literal("render_debug_farm_data")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("visible", BoolArgumentType.bool())
                                .executes(context -> setRenderDebugFarmData(context, BoolArgumentType.getBool(context, "visible")))))
                .then(Commands.literal("task")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(context -> forceTask(context, "", -1))
                        .then(Commands.argument("task_name", StringArgumentType.string())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(AnimalComfortGoal.ComfortTask.taskNames(), builder))
                                .executes(context -> forceTask(context, StringArgumentType.getString(context, "task_name"), -1))
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                                        .executes(context -> forceTask(context, StringArgumentType.getString(context, "task_name"), IntegerArgumentType.getInteger(context, "amount"))))))
                        .then(Commands.literal("weight")
                                .then(Commands.literal("add")
                                        .executes(context -> changeLookedAtWeight(context, WeightMode.ADD, 1))
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                                        .executes(context -> changeLookedAtWeight(context, WeightMode.ADD, IntegerArgumentType.getInteger(context, "amount")))))
                        .then(Commands.literal("set")
                                .then(Commands.argument("value", IntegerArgumentType.integer())
                                        .executes(context -> changeLookedAtWeight(context, WeightMode.SET, IntegerArgumentType.getInteger(context, "value")))))
                        .then(Commands.literal("subtract")
                                .executes(context -> changeLookedAtWeight(context, WeightMode.SUBTRACT, 1))
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                                        .executes(context -> changeLookedAtWeight(context, WeightMode.SUBTRACT, IntegerArgumentType.getInteger(context, "amount")))))));
    }

    private static int openConfigScreen(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();

        if (!SaltsAnimalFarmPlatform.trySend(player, new OpenConfigScreenPayload())) {
            context.getSource().sendFailure(Component.literal("Could not open the client config screen. Is Salt's Animal Farm installed on this client?"));
            return 0;
        }

        context.getSource().sendSuccess(() -> Component.literal("Opening Salt's Animal Farm config."), false);
        return 1;
    }

    private static int setRenderDebugFarmData(CommandContext<CommandSourceStack> context, boolean visible) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();

        SaltsAnimalFarmPlatform.trySend(player, new RenderDebugFarmDataPayload(visible));
        AnimalFarmDebugDataSender.setEnabled(player, visible);
        context.getSource().sendSuccess(() -> Component.literal("Animal Farm debug data rendering: " + visible), false);
        return visible ? 1 : 0;
    }

    private static int forceTask(CommandContext<CommandSourceStack> context, String taskName, int limit) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayer();

        if (!taskName.isBlank() && AnimalComfortGoal.ComfortTask.byName(taskName) == null) {
            context.getSource().sendFailure(Component.literal("Unknown animal task '" + taskName + "'."));
            return 0;
        }

        int now = context.getSource().getServer().getTickCount();
        Integer previous = player == null ? null : LAST_COMMAND.get(player);
        if (previous != null && now - previous < 20) {
            context.getSource().sendFailure(Component.literal("Wait one second before forcing more tasks."));
            return 0;
        }
        if (player != null) LAST_COMMAND.put(player, now);
        List<Animal> animals = nearestFarmAnimals(context.getSource().getLevel(), context.getSource().getPosition(), limit < 0 ? 256 : Math.min(256, limit));
        int changed = 0;

        for (Animal animal : animals) {
            if (limit > -1 && changed >= limit) {
                break;
            }

            if (animal instanceof WeightedFarmAnimal weightedAnimal) {
                weightedAnimal.salts_animal_farm$forceComfortTask(taskName);
                changed++;
            }
        }

        String label = taskName.isBlank() ? "random" : taskName;
        int finalChanged = changed;
        context.getSource().sendSuccess(() -> Component.literal("Forced " + finalChanged + " nearby farm animals to start task: " + label), false);
        return changed;
    }

    private static int changeLookedAtWeight(CommandContext<CommandSourceStack> context, WeightMode mode, int amount) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        Animal animal = lookedAtFarmAnimal(player);

        if (animal == null || !(animal instanceof WeightedFarmAnimal weightedAnimal)) {
            context.getSource().sendFailure(Component.literal("Look at a configured farm animal within " + (int) LOOK_DISTANCE + " blocks."));
            return 0;
        }

        int oldWeight = weightedAnimal.salts_animal_farm$getWeight();

        switch (mode) {
            case ADD -> weightedAnimal.salts_animal_farm$addWeight(amount);
            case SET -> weightedAnimal.salts_animal_farm$setWeight(amount);
            case SUBTRACT -> weightedAnimal.salts_animal_farm$addWeight(-amount);
        }

        int newWeight = weightedAnimal.salts_animal_farm$getWeight();
        context.getSource().sendSuccess(() -> Component.literal("Changed " + animal.getType().toShortString() + " weight from " + oldWeight + " to " + newWeight + "."), false);
        return newWeight;
    }

    private static List<Animal> nearestFarmAnimals(ServerLevel level, Vec3 origin, int limit) {
        return FarmEntityQueries.nearest(level, Animal.class,
                new AABB(origin, origin).inflate(NEARBY_RADIUS),
                animal -> animal.isAlive() && SaltsAnimalFarmConfigLists.isManagedFarmAnimal(animal), origin, limit);
    }

    private static Animal lookedAtFarmAnimal(ServerPlayer player) {
        Vec3 start = player.getEyePosition();
        Vec3 end = start.add(player.getViewVector(1.0F).scale(LOOK_DISTANCE));
        AABB area = player.getBoundingBox().expandTowards(end.subtract(start)).inflate(1.0D);
        EntityHitResult hitResult = ProjectileUtil.getEntityHitResult(
                player,
                start,
                end,
                area,
                entity -> entity instanceof Animal animal && animal.isAlive() && SaltsAnimalFarmConfigLists.isManagedFarmAnimal(animal),
                LOOK_DISTANCE * LOOK_DISTANCE
        );

        if (hitResult == null) {
            return null;
        }

        Entity entity = hitResult.getEntity();
        return entity instanceof Animal animal ? animal : null;
    }

    private enum WeightMode {
        ADD,
        SET,
        SUBTRACT
    }
}
