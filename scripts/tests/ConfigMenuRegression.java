package org.betterLostItems.salts_animal_farm.client.config;

import java.util.function.Consumer;
import org.betterLostItems.salts_animal_farm.config.SaltsAnimalFarmConfig;
import org.betterLostItems.salts_animal_farm.config.SaltsAnimalFarmConfig.Preset;

/** Exercise actual menu edits against each target's sanitizer without a graphical client. */
public final class ConfigMenuRegression {
    private ConfigMenuRegression() {}

    public static void run() {
        MutableConfig menu = new MutableConfig(SaltsAnimalFarmConfig.DEFAULT);
        for (boolean care : new boolean[]{false, true}) {
            for (boolean weight : new boolean[]{false, true}) {
                menu.showCareOnShiftRightClick = care;
                menu.showWeightOnRightClick = weight;
                var edited = new MutableConfig(menu.toConfig().sanitized());
                if (edited.showCareOnShiftRightClick != care || edited.showWeightOnRightClick != weight)
                    throw new AssertionError("Right-click settings are not independent");
            }
        }
        menu.setPreset(Preset.CUSTOM);
        menu.minimumWeight = 3;
        menu.maximumWeight = 11;
        menu.hostileScareRadius = 21;
        menu.loseWeightWhenHitByPlayer = false;
        menu.enableScaredSounds = false;
        if (!menu.trySetNumber("1", text -> menu.maxSimultaneousScaredSounds = Integer.parseInt(text))
                || menu.toConfig().maxSimultaneousScaredSounds() != 1 || menu.toConfig().enableScaredSounds())
            throw new AssertionError("Scared sound edits were lost");
        for (String input : new String[]{"0", "17", "-1", "1.5", ""}) {
            reject(menu, input, text -> menu.maxSimultaneousScaredSounds = Integer.parseInt(text));
        }
        SaltsAnimalFarmConfig saved = menu.toConfig();
        for (Preset preset : Preset.values()) {
            menu.setPreset(preset);
            menu.copyFrom(menu.toConfig().sanitized());
        }
        menu.setPreset(Preset.CUSTOM);
        if (!saved.equals(menu.toConfig())) throw new AssertionError("Preset switch lost custom settings");

        reject(menu, "11", text -> menu.minimumWeight = Integer.parseInt(text));
        reject(menu, "2", text -> menu.maximumWeight = Integer.parseInt(text));
        for (String input : new String[]{"", "1.5", "65", "-1", "2147483648"}) {
            reject(menu, input, text -> menu.comfortMemoryRadius = Integer.parseInt(text));
        }
        for (String input : new String[]{"NaN", "Infinity", "-", "0.01", "17"}) {
            reject(menu, input, text -> menu.comfortMoveSpeed = Double.parseDouble(text));
        }
        if (!menu.trySetNumber(" 0 ", text -> menu.comfortMemoryRadius = Integer.parseInt(text))
                || menu.toConfig().comfortMemoryRadius() != 0) throw new AssertionError("Could not disable memory");
        if (!menu.trySetNumber("1.25", text -> menu.comfortMoveSpeed = Double.parseDouble(text))
                || menu.toConfig().comfortMoveSpeed() != 1.25) throw new AssertionError("Decimal edit was lost");
    }

    private static void reject(MutableConfig menu, String input, Consumer<String> setter) {
        SaltsAnimalFarmConfig before = menu.toConfig();
        if (menu.trySetNumber(input, setter) || !before.equals(menu.toConfig())) {
            throw new AssertionError("Invalid setting changed saved values for " + input);
        }
    }
}
