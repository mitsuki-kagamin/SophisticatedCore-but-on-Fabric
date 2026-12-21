package net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.emi;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.p3pp3rf1y.sophisticatedcore.SophisticatedCore;
import net.p3pp3rf1y.sophisticatedcore.common.gui.StorageContainerMenuBase;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.CraftingContainerRecipeTransferHandlerServer;
import net.p3pp3rf1y.sophisticatedcore.util.StreamCodecHelper;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public record EmiTransferRecipePayload(ResourceKey<Recipe<?>> recipeId, Identifier recipeTypeId, int action, List<Integer> slots, List<Integer> crafting, int output, List<ItemStack> stacks, boolean maxTransfer) implements CustomPacketPayload {
	static final int MAX_SOURCE_SLOTS = 512;
	public static final Type<EmiTransferRecipePayload> TYPE = new Type<>(SophisticatedCore.getIdentifier("emi_transfer_recipe"));
	public static final StreamCodec<RegistryFriendlyByteBuf, EmiTransferRecipePayload> STREAM_CODEC = StreamCodecHelper.composite(
			ResourceKey.streamCodec(Registries.RECIPE),
			EmiTransferRecipePayload::recipeId,
			Identifier.STREAM_CODEC,
			EmiTransferRecipePayload::recipeTypeId,
			ByteBufCodecs.INT,
			EmiTransferRecipePayload::action,
			ByteBufCodecs.INT.apply(ByteBufCodecs.list(MAX_SOURCE_SLOTS)),
			EmiTransferRecipePayload::slots,
			ByteBufCodecs.INT.apply(ByteBufCodecs.list(9)),
			EmiTransferRecipePayload::crafting,
			ByteBufCodecs.INT,
			EmiTransferRecipePayload::output,
			ItemStack.OPTIONAL_STREAM_CODEC.apply(ByteBufCodecs.list(9)),
			EmiTransferRecipePayload::stacks,
			ByteBufCodecs.BOOL,
			EmiTransferRecipePayload::maxTransfer,
			EmiTransferRecipePayload::new);

	static List<Integer> getPacketSourceSlots(List<Slot> inventory, List<ItemStack> ingredients) {
		int limit = EmiTransferRecipePayload.MAX_SOURCE_SLOTS;
		if (inventory.size() <= limit) {
			return inventory.stream().map(slot -> slot.index).toList();
		}

		// Reserve enough sources for one complete set before adding more stacks for bulk transfer.
		List<ItemStack> required = new ArrayList<>(ingredients.stream().filter(stack -> !stack.isEmpty()).toList());
		Set<Integer> selected = new LinkedHashSet<>();
		List<Integer> extraIngredients = new ArrayList<>();
		for (Slot slot : inventory) {
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) {
				continue;
			}
			if (ingredients.stream().noneMatch(ingredient -> ItemStack.isSameItemSameComponents(stack, ingredient))) {
				continue;
			}
			int available = stack.getCount();
			for (var iterator = required.iterator(); iterator.hasNext() && available > 0; ) {
				if (ItemStack.isSameItemSameComponents(stack, iterator.next())) {
					iterator.remove();
					available--;
				}
			}
			if (available < stack.getCount()) {
				selected.add(slot.index);
			} else {
				extraIngredients.add(slot.index);
			}
		}
		for (int index : extraIngredients) {
			if (selected.size() == limit) {
				return List.copyOf(selected);
			}
			selected.add(index);
		}
		// Keep room for returning items that were already in the crafting grid.
		for (boolean empty : new boolean[] {true, false}) {
			for (Slot slot : inventory) {
				if (selected.size() == limit) {
					return List.copyOf(selected);
				}
				if (slot.getItem().isEmpty() == empty) {
					selected.add(slot.index);
				}
			}
		}
		return List.copyOf(selected);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handlePayload(EmiTransferRecipePayload payload, ServerPlayNetworking.Context context) {
		RecipeType<?> recipeType = BuiltInRegistries.RECIPE_TYPE.getValue(payload.recipeTypeId);
		if (recipeType == null) {
			return;
		}

		Player player = context.player();
		if (!(player.containerMenu instanceof StorageContainerMenuBase<?> container)
				|| !CraftingContainerRecipeTransferHandlerServer.setItemsWithStacks(player, payload.recipeId, recipeType, payload.stacks,
						payload.crafting, payload.slots, payload.maxTransfer)) {
			return;
		}

		Slot output = container.getOpenOrFirstCraftingContainer(recipeType).map(crafting -> crafting.getSlots().getLast()).orElse(null);
		if (output != null && output.index == payload.output) {
			if (payload.action == 1) {
				container.clicked(output.index, 0, ContainerInput.PICKUP, player);
			} else if (payload.action == 2) {
				container.clicked(output.index, 0, ContainerInput.QUICK_MOVE, player);
			}
		}
	}
}
