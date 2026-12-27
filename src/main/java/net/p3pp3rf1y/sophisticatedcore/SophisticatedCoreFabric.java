package net.p3pp3rf1y.sophisticatedcore;

import fuzs.forgeconfigapiport.fabric.api.v5.ConfigRegistry;
import fuzs.forgeconfigapiport.fabric.api.v5.ModConfigEvents;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.level.Level;
import net.neoforged.fml.config.ModConfig;
import net.p3pp3rf1y.sophisticatedcore.common.CommonEventHandler;
import net.p3pp3rf1y.sophisticatedcore.compat.CompatRegistry;
import net.p3pp3rf1y.sophisticatedcore.controller.ControllerBlockEntityBase;
import net.p3pp3rf1y.sophisticatedcore.controller.ControllerRegistrationQueue;
import net.p3pp3rf1y.sophisticatedcore.init.ModCompat;
import net.p3pp3rf1y.sophisticatedcore.init.ModCoreDataComponents;
import net.p3pp3rf1y.sophisticatedcore.init.ModFluids;
import net.p3pp3rf1y.sophisticatedcore.init.ModItems;
import net.p3pp3rf1y.sophisticatedcore.init.ModParticles;
import net.p3pp3rf1y.sophisticatedcore.init.ModPayloads;
import net.p3pp3rf1y.sophisticatedcore.init.ModRecipes;
import net.p3pp3rf1y.sophisticatedcore.inventory.StorageWrapperRepository;
import net.p3pp3rf1y.sophisticatedcore.settings.DatapackSettingsTemplateManager;
import net.p3pp3rf1y.sophisticatedcore.util.CoreFakePlayer;
import net.p3pp3rf1y.sophisticatedcore.util.RecipeHelper;
import net.p3pp3rf1y.sophisticatedcore.util.ServerAccess;
import net.p3pp3rf1y.sophisticatedcore.upgrades.jukebox.ServerStorageSoundHandler;
import net.p3pp3rf1y.sophisticatedcore.upgrades.magnet.MagnetUpgradeWrapper;

public class SophisticatedCoreFabric implements ModInitializer {
	@Override
	public void onInitialize() {
		ConfigRegistry.INSTANCE.register(SophisticatedCore.MOD_ID, ModConfig.Type.CLIENT, Config.CLIENT_SPEC);
		ConfigRegistry.INSTANCE.register(SophisticatedCore.MOD_ID, ModConfig.Type.COMMON, Config.COMMON_SPEC);
		ModConfigEvents.reloading(SophisticatedCore.MOD_ID).register(config -> {
			if (config.getSpec() == Config.COMMON_SPEC) {
				Config.COMMON.onConfigReload();
			}
		});
		ModCoreDataComponents.register();
		ModItems.register();
		ModParticles.registerParticles();
		ModFluids.registerHandlers();
		ModRecipes.registerHandlers();
		ModPayloads.registerPayloads();

		ServerAccess.register();
		ControllerRegistrationQueue.register();
		new CommonEventHandler().registerHandlers();
		MagnetUpgradeWrapper.register();
		ServerStorageSoundHandler.register();
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resourceManager, success) -> RecipeHelper.onRecipesUpdated());
		ServerLifecycleEvents.SYNC_DATA_PACK_CONTENTS.register((player, joined) -> RecipeHelper.onDataPackSync());
		ServerLevelEvents.UNLOAD.register((server, level) -> CoreFakePlayer.onDimensionUnload(level));
		ServerChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> chunk.getBlockEntities().values().forEach(be -> {
			if (be instanceof ControllerBlockEntityBase controller) {
				controller.onChunkUnloaded();
			}
		}));
		ModCompat.register();
		CompatRegistry.initCompats();
		CompatRegistry.setupCompats();

		// TODO(port): DataGenerators.gatherData was a NeoForge GatherDataEvent listener; wire it through a Fabric DataGeneratorEntrypoint.

		// Only the overworld feeds RecipeHelper on the server; NeoForge LevelEvent.Load fired for every level.
		ServerLevelEvents.LOAD.register((server, level) -> {
			if (level.dimension().equals(Level.OVERWORLD)) {
				RecipeHelper.setLevel(level);
			}
		});
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			StorageWrapperRepository.clearCache();
			Config.COMMON.saveIfChanged();
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			StorageWrapperRepository.clearCache();
			RecipeHelper.clearListeners();
		});
		ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(DatapackSettingsTemplateManager.Loader.KEY,
				DatapackSettingsTemplateManager.Loader.INSTANCE);
	}
}
