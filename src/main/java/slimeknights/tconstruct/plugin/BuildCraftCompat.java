package slimeknights.tconstruct.plugin;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import slimeknights.tconstruct.TConstruct;

import java.lang.reflect.Method;

/** Optional BuildCraft heat-exchanger recipes. */
public final class BuildCraftCompat {
  private static final String MOD_ID = "buildcraftenergy";
  private static final int ROSE_GOLD_HEAT = 0;
  private static final int HOT_ROSE_GOLD_HEAT = 1;
  private static final int GOLD_HEAT = 2;
  private static final long FLUID_AMOUNT = 10;

  private BuildCraftCompat() {}

  public static void register(FMLLoadCompleteEvent event) {
    if (ModList.get().isLoaded(MOD_ID)) {
      event.enqueueWork(BuildCraftCompat::registerRecipes);
    }
  }

  private static void registerRecipes() {
    try {
      Class<?> energyRecipesClass = Class.forName("buildcraft.energy.BCEnergyRecipes");
      energyRecipesClass.getMethod("init").invoke(null);

      Class<?> servicesClass = Class.forName("buildcraft.api.v2.BuildCraftServices");
      Object machineRecipesKey = servicesClass.getField("MACHINE_RECIPES").get(null);
      Class<?> serviceKeyClass = Class.forName("buildcraft.api.v2.service.ServiceKey");
      Class<?> apiClass = Class.forName("buildcraft.api.v2.BuildCraftApi");
      Object machineRecipes = apiClass.getMethod("service", serviceKeyClass).invoke(null, machineRecipesKey);
      if (machineRecipes == null) {
        TConstruct.LOG.error("BuildCraft is loaded, but its machine recipe service is unavailable; heat exchanger recipes were not registered.");
        return;
      }

      Class<?> variantClass = Class.forName("buildcraft.api.v2.fluid.FluidVariant");
      Method variantOf = variantClass.getMethod("of", ResourceLocation.class);
      Object roseGold = variantOf.invoke(null, TConstruct.getResource("molten_rose_gold"));
      Object hotRoseGold = variantOf.invoke(null, TConstruct.getResource("hot_rose_gold"));
      Object moltenGold = variantOf.invoke(null, TConstruct.getResource("molten_gold"));
      Object coolResidue = variantOf.invoke(null, ResourceLocation.fromNamespaceAndPath(MOD_ID, "oil_residue"));
      Object earthSlime = variantOf.invoke(null, TConstruct.getResource("earth_slime"));

      Class<?> ingredientClass = Class.forName("buildcraft.api.v2.recipe.FluidIngredient");
      Method exactIngredient = ingredientClass.getMethod("exact", variantClass, long.class);
      Class<?> volumeClass = Class.forName("buildcraft.api.v2.fluid.FluidVolume");
      Method fluidVolume = volumeClass.getMethod("of", variantClass, long.class);
      Class<?> kindClass = Class.forName("buildcraft.api.v2.recipe.RecipeDefinition$Kind");
      Object heating = kindClass.getMethod("valueOf", String.class).invoke(null, "HEATING");
      Object cooling = kindClass.getMethod("valueOf", String.class).invoke(null, "COOLING");
      Class<?> recipeClass = Class.forName("buildcraft.api.v2.recipe.HeatExchangeRecipeDefinition");
      Class<?> provenanceClass = Class.forName("buildcraft.api.v2.reload.DefinitionProvenance");
      Object provenance = provenanceClass.getConstructor(String.class, String.class, int.class)
        .newInstance(TConstruct.MOD_ID, "BuildCraft heat exchanger integration", 0);
      Object roseGoldRecipe = recipeClass.getConstructor(kindClass, ingredientClass, volumeClass, int.class, int.class)
        .newInstance(heating, exactIngredient.invoke(null, roseGold, FLUID_AMOUNT),
          fluidVolume.invoke(null, hotRoseGold, FLUID_AMOUNT), ROSE_GOLD_HEAT, HOT_ROSE_GOLD_HEAT);
      Object hotRoseGoldRecipe = recipeClass.getConstructor(kindClass, ingredientClass, volumeClass, int.class, int.class)
        .newInstance(heating, exactIngredient.invoke(null, hotRoseGold, FLUID_AMOUNT),
          fluidVolume.invoke(null, moltenGold, FLUID_AMOUNT), HOT_ROSE_GOLD_HEAT, GOLD_HEAT);
      Object coolResidueRecipe = recipeClass.getConstructor(kindClass, ingredientClass, volumeClass, int.class, int.class)
        .newInstance(cooling, exactIngredient.invoke(null, coolResidue, FLUID_AMOUNT),
          fluidVolume.invoke(null, earthSlime, FLUID_AMOUNT), 1, 0);

      ResourceLocation firstId = TConstruct.getResource("rose_gold_heating");
      ResourceLocation secondId = TConstruct.getResource("hot_rose_gold_heating");
      ResourceLocation coolResidueId = TConstruct.getResource("cool_residue_cooling");
      Class<?> recipeServiceClass = Class.forName("buildcraft.api.v2.recipe.MachineRecipeService");
      Method registerRecipe = recipeServiceClass.getMethod("register", ResourceLocation.class,
        Class.forName("buildcraft.api.v2.recipe.RecipeDefinition"), provenanceClass);
      registerRecipe.invoke(machineRecipes, firstId, roseGoldRecipe, provenance);
      registerRecipe.invoke(machineRecipes, secondId, hotRoseGoldRecipe, provenance);
      registerRecipe.invoke(machineRecipes, coolResidueId, coolResidueRecipe, provenance);
      Object snapshot = recipeServiceClass.getMethod("snapshot").invoke(machineRecipes);
      Method getRecipe = snapshot.getClass().getMethod("get", ResourceLocation.class);
      if (!isPresent(getRecipe.invoke(snapshot, firstId))
          || !isPresent(getRecipe.invoke(snapshot, secondId))
          || !isPresent(getRecipe.invoke(snapshot, coolResidueId))) {
        TConstruct.LOG.error("BuildCraft did not retain all registered Tinkers' Construct heat-exchanger recipes.");
        return;
      }
      TConstruct.LOG.info("Registered and verified BuildCraft heat-exchanger recipes for rose gold and cool residue -> earthslime.");
    } catch (ReflectiveOperationException exception) {
      TConstruct.LOG.error("Failed to register Tinkers' Construct heat-exchanger recipes with BuildCraft.", exception);
    }
  }

  private static boolean isPresent(Object optional) throws ReflectiveOperationException {
    return (boolean)optional.getClass().getMethod("isPresent").invoke(optional);
  }
}
