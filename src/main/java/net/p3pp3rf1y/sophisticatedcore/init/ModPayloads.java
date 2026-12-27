package net.p3pp3rf1y.sophisticatedcore.init;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.emi.EmiTransferRecipePayload;
import net.p3pp3rf1y.sophisticatedcore.linkedstorage.LinkedStorageContentsPayload;
import net.p3pp3rf1y.sophisticatedcore.linkedstorage.LinkedStorageSettingsPayload;
import net.p3pp3rf1y.sophisticatedcore.linkedstorage.RequestLinkedStorageContentsPayload;
import net.p3pp3rf1y.sophisticatedcore.network.*;
import net.p3pp3rf1y.sophisticatedcore.upgrades.jukebox.PlayDiscPayload;
import net.p3pp3rf1y.sophisticatedcore.upgrades.jukebox.StopDiscPlaybackPayload;
import net.p3pp3rf1y.sophisticatedcore.upgrades.tank.TankClickPayload;

public class ModPayloads {
	private ModPayloads() {
	}

	/**
	 * Registers every payload type on both sides and the server-side receivers. Call from the common ModInitializer.
	 */
	public static void registerPayloads() {
		serverbound(EmiTransferRecipePayload.TYPE, EmiTransferRecipePayload.STREAM_CODEC, EmiTransferRecipePayload::handlePayload);
		serverbound(SyncContainerClientDataPayload.TYPE, SyncContainerClientDataPayload.STREAM_CODEC, SyncContainerClientDataPayload::handlePayload);
		serverbound(TransferFullSlotPayload.TYPE, TransferFullSlotPayload.STREAM_CODEC, TransferFullSlotPayload::handlePayload);
		clientbound(SyncContainerStacksPayload.TYPE, SyncContainerStacksPayload.STREAM_CODEC);
		serverbound(SetViewWindowPayload.TYPE, SetViewWindowPayload.STREAM_CODEC, SetViewWindowPayload::handlePayload);
		serverbound(SearchRequestPayload.TYPE, SearchRequestPayload.STREAM_CODEC, SearchRequestPayload::handlePayload);
		clientbound(SearchResultPayload.TYPE, SearchResultPayload.STREAM_CODEC);
		clientbound(SyncSlotRangePayload.TYPE, SyncSlotRangePayload.STREAM_CODEC);
		clientbound(SyncWindowedModePayload.TYPE, SyncWindowedModePayload.STREAM_CODEC);
		clientbound(SyncSlotStackPayload.TYPE, SyncSlotStackPayload.STREAM_CODEC);
		clientbound(SyncCraftingResultsPayload.TYPE, SyncCraftingResultsPayload.STREAM_CODEC);
		clientbound(SyncRecentCraftedResultsPayload.TYPE, SyncRecentCraftedResultsPayload.STREAM_CODEC);
		clientbound(SyncPlayerSettingsPayload.TYPE, SyncPlayerSettingsPayload.STREAM_CODEC);
		clientbound(PlayDiscPayload.TYPE, PlayDiscPayload.STREAM_CODEC);
		clientbound(StopDiscPlaybackPayload.TYPE, StopDiscPlaybackPayload.STREAM_CODEC);
		serverbound(TankClickPayload.TYPE, TankClickPayload.STREAM_CODEC, TankClickPayload::handlePayload);
		serverbound(TransferItemsPayload.TYPE, TransferItemsPayload.STREAM_CODEC, TransferItemsPayload::handlePayload);
		clientbound(SyncTemplateSettingsPayload.TYPE, SyncTemplateSettingsPayload.STREAM_CODEC);
		clientbound(SyncAdditionalSlotInfoPayload.TYPE, SyncAdditionalSlotInfoPayload.STREAM_CODEC);
		clientbound(SyncEmptySlotIconsPayload.TYPE, SyncEmptySlotIconsPayload.STREAM_CODEC);
		clientbound(SyncSlotChangeErrorPayload.TYPE, SyncSlotChangeErrorPayload.STREAM_CODEC);
		clientbound(SyncDatapackSettingsTemplatePayload.TYPE, SyncDatapackSettingsTemplatePayload.STREAM_CODEC);
		clientbound(EmitConsumableClientParticlesAndSoundsPayload.TYPE, EmitConsumableClientParticlesAndSoundsPayload.STREAM_CODEC);
		clientbound(SyncBlockHighlightsPayload.TYPE, SyncBlockHighlightsPayload.STREAM_CODEC);
		serverbound(RequestLinkerCraftingDiagnosticsPayload.TYPE, RequestLinkerCraftingDiagnosticsPayload.STREAM_CODEC,
				RequestLinkerCraftingDiagnosticsPayload::handlePayload);
		clientbound(SyncLinkerCraftingDiagnosticsPayload.TYPE, SyncLinkerCraftingDiagnosticsPayload.STREAM_CODEC);
		clientbound(LinkedStorageContentsPayload.TYPE, LinkedStorageContentsPayload.STREAM_CODEC);
		clientbound(LinkedStorageSettingsPayload.TYPE, LinkedStorageSettingsPayload.STREAM_CODEC);
		serverbound(RequestLinkedStorageContentsPayload.TYPE, RequestLinkedStorageContentsPayload.STREAM_CODEC,
				RequestLinkedStorageContentsPayload::handlePayload);
	}

	private static <T extends CustomPacketPayload> void serverbound(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
			ServerPlayNetworking.PlayPayloadHandler<T> handler) {
		PayloadTypeRegistry.serverboundPlay().register(type, codec);
		ServerPlayNetworking.registerGlobalReceiver(type, handler);
	}

	private static <T extends CustomPacketPayload> void clientbound(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
		PayloadTypeRegistry.clientboundPlay().register(type, codec);
	}
}
