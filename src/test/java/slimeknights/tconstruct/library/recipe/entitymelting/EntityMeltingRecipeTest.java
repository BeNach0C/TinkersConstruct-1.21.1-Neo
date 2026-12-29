package slimeknights.tconstruct.library.recipe.entitymelting;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EntityMeltingRecipeTest {
  @Test
  void foundryOutput_distributesFullDrownedYieldAcrossDamageTicks() {
    int copper = 0;
    int gold = 0;
    float health = 20;
    while (health > 0) {
      float nextHealth = Math.max(0, health - 4);
      copper += EntityMeltingRecipe.getFoundryOutputAmount(90, 20, health, nextHealth);
      gold += EntityMeltingRecipe.getFoundryOutputAmount(10, 20, health, nextHealth);
      health = nextHealth;
    }

    assertThat(copper).isEqualTo(90);
    assertThat(gold).isEqualTo(10);
  }

  @Test
  void foundryOutput_accountsForUnevenFinalDamageTick() {
    int output = 0;
    float health = 21;
    while (health > 0) {
      float nextHealth = Math.max(0, health - 4);
      output += EntityMeltingRecipe.getFoundryOutputAmount(90, 21, health, nextHealth);
      health = nextHealth;
    }

    assertThat(output).isEqualTo(90);
  }
}
