package net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.emi;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.EncoderException;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.p3pp3rf1y.sophisticatedcore.common.gui.StorageContainerMenuBase;
import net.p3pp3rf1y.sophisticatedcore.upgrades.crafting.CraftingUpgradeContainer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EmiTransferRecipePayloadTest {
	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		var components = DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, 64).build();
		for (var item : List.of(Items.GOLD_INGOT, Items.REDSTONE, Items.DIAMOND)) {
			item.builtInRegistryHolder().bindComponents(components);
		}
	}

	@Test
	void largeInventoryFitsWireLimitAndKeepsLateIngredients() {
		SimpleContainer inventory = new SimpleContainer(695);
		for (int index = 0; index < 680; index++) {
			inventory.setItem(index, new ItemStack(Items.GOLD_INGOT));
		}
		inventory.setItem(692, new ItemStack(Items.REDSTONE));
		inventory.setItem(693, new ItemStack(Items.REDSTONE));
		inventory.setItem(694, new ItemStack(Items.DIAMOND));
		List<Slot> slots = slots(inventory);
		List<ItemStack> ingredients = List.of(new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.REDSTONE),
				new ItemStack(Items.DIAMOND), new ItemStack(Items.REDSTONE));

		List<Integer> uncapped = slots.stream().map(slot -> slot.index).toList();
		assertThrows(EncoderException.class, () -> roundTrip(uncapped, ingredients));
		List<Integer> selected = EmiTransferRecipePayload.getPacketSourceSlots(slots, ingredients);
		assertEquals(512, selected.size());
		assertEquals(512, selected.stream().distinct().count());
		assertTrue(selected.containsAll(List.of(0, 692, 693, 694)));
		var decoded = roundTrip(selected, ingredients);
		assertEquals(selected, decoded.slots());

		List<Slot> grid = slots(new SimpleContainer(ingredients.size()));
		for (int index = 0; index < grid.size(); index++) {
			grid.get(index).index = slots.size() + index;
		}
		var menu = mock(StorageContainerMenuBase.class);
		when(menu.getTotalSlotsNumber()).thenReturn(slots.size() + grid.size());
		when(menu.getSlot(anyInt())).thenAnswer(invocation -> {
			int index = invocation.getArgument(0);
			return index < slots.size() ? slots.get(index) : grid.get(index - slots.size());
		});
		when(menu.isStorageInventorySlot(anyInt())).thenAnswer(invocation -> (int) invocation.getArgument(0) < slots.size());
		var crafting = mock(CraftingUpgradeContainer.class);
		when(crafting.getRecipeSlots()).thenReturn(grid);
		when(crafting.getSlots()).thenReturn(grid);
		when(menu.getOpenOrFirstCraftingContainer(RecipeType.CRAFTING)).thenReturn(Optional.of(crafting));
		var player = mock(ServerPlayer.class);
		player.containerMenu = menu;
		var context = mock(ServerPlayNetworking.Context.class);
		when(context.player()).thenReturn(player);

		EmiTransferRecipePayload.handlePayload(decoded, context);
		for (int index = 0; index < grid.size(); index++) {
			assertTrue(ItemStack.matches(ingredients.get(index), grid.get(index).getItem()));
		}
		assertTrue(inventory.getItem(694).isEmpty());
	}

	@Test
	void smallInventoryKeepsAllSlotsAndTheirOrder() {
		assertEquals(List.of(0, 1, 2), EmiTransferRecipePayload.getPacketSourceSlots(slots(new SimpleContainer(3)), List.of()));
	}

	private static List<Slot> slots(SimpleContainer inventory) {
		return IntStream.range(0, inventory.getContainerSize()).mapToObj(index -> {
			Slot slot = new Slot(inventory, index, 0, 0);
			slot.index = index;
			return slot;
		}).toList();
	}

	private static EmiTransferRecipePayload roundTrip(List<Integer> slots, List<ItemStack> ingredients) {
		var payload = new EmiTransferRecipePayload(ResourceKey.create(Registries.RECIPE, Identifier.withDefaultNamespace("stick")),
				Identifier.withDefaultNamespace("crafting"), 0, slots, List.of(695, 696, 697, 698), 699, ingredients, false);
		var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
		try {
			EmiTransferRecipePayload.STREAM_CODEC.encode(buffer, payload);
			return EmiTransferRecipePayload.STREAM_CODEC.decode(buffer);
		} finally {
			buffer.release();
		}
	}
}
