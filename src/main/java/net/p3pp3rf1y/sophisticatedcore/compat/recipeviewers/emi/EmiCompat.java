package net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.emi;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.Slot;
import net.p3pp3rf1y.sophisticatedcore.compat.ICompat;
import net.p3pp3rf1y.sophisticatedcore.common.gui.SettingsContainerMenu;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.CommonPayloads;

public class EmiCompat implements ICompat {
	@Override
	public void init() {
		SettingsContainerMenu.setConstructCallback(menu -> menu.addInternalCompatibilitySlot(new EmiAnchorSlot()));
		CommonPayloads.registerPackets();
	}

	@Override
	public void setup() {
		//noop
	}

	private static class EmiAnchorSlot extends Slot {
		public EmiAnchorSlot() {
			super(new SimpleContainer(1), 0, -10000, -10000);
		}

		@Override
		public boolean isActive() {
			return false;
		}
	}
}
