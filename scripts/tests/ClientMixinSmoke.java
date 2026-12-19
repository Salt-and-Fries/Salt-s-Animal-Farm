import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

/** Test-only Fabric mod. Applies client mixins and exits before a window or world is created. */
public final class ClientMixinSmoke implements PreLaunchEntrypoint {
    @Override
    public void onPreLaunch() {
        try {
            ClassLoader loader = Thread.currentThread().getContextClassLoader();
            for (String name : new String[]{
                    "net.minecraft.client.multiplayer.ClientPacketListener",
                    "net.minecraft.client.Minecraft",
                    "net.minecraft.client.model.geom.EntityModelSet",
                    "net.minecraft.client.model.geom.ModelPart",
                    "net.minecraft.client.model.geom.ModelPart$Cube",
                    "net.minecraft.client.renderer.entity.EntityRenderer",
                    "net.minecraft.client.renderer.entity.LivingEntityRenderer",
                    "net.minecraft.client.renderer.entity.layers.RenderLayer",
                    "org.betterLostItems.salts_animal_farm.client.FarmTeardropProvider$Drop",
                    "org.betterLostItems.salts_animal_farm.client.config.SaltsAnimalFarmConfigScreen"}) {
                Class.forName(name, false, loader).getDeclaredMethods();
            }
            try {
                Class.forName("net.minecraft.client.renderer.feature.ModelFeatureRenderer", false, loader).getDeclaredMethods();
            } catch (ClassNotFoundException legacyRenderer) {
                // The two oldest targets render their models directly.
            }
            if (FabricLoader.getInstance().isModLoaded("modmenu")) {
                Object entrypoint = Class.forName("org.betterLostItems.salts_animal_farm.fabric.SaltsAnimalFarmModMenu", true, loader)
                        .getDeclaredConstructor().newInstance();
                if (entrypoint.getClass().getMethod("getModConfigScreenFactory").invoke(entrypoint) == null)
                    throw new AssertionError("Missing Mod Menu config factory");
            }
            System.out.println("SAF_CLIENT_MIXIN_SMOKE_PASS modmenu=" + FabricLoader.getInstance().isModLoaded("modmenu"));
            Runtime.getRuntime().halt(0);
        } catch (Throwable error) {
            error.printStackTrace();
            Runtime.getRuntime().halt(1);
        }
    }
}
