package net.p3pp3rf1y.sophisticatedcore.controller;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.SetMultimap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.p3pp3rf1y.sophisticatedcore.util.WorldHelper;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class ControllerRegistrationQueue {
	private static final Map<ServerLevel, PendingRegistrations> PENDING = new HashMap<>();

	private ControllerRegistrationQueue() {
	}

	public static void register() {
		ServerTickEvents.END_LEVEL_TICK.register(ControllerRegistrationQueue::drain);
		ServerChunkEvents.CHUNK_LOAD.register((level, chunk, newlyGenerated) -> onChunkLoad(level, chunk.getPos()));
		ServerChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> onChunkUnload(level, chunk.getPos()));
		ServerLevelEvents.UNLOAD.register((server, level) -> PENDING.remove(level));
	}

	static void enqueue(ServerLevel level, BlockPos storagePos) {
		PendingRegistrations registrations = PENDING.computeIfAbsent(level, ignored -> new PendingRegistrations());
		registrations.ready.put(ChunkPos.containing(storagePos), storagePos.immutable());
	}

	static void onChunkLoad(ServerLevel level, ChunkPos chunkPos) {
		PendingRegistrations registrations = PENDING.get(level);
		if (registrations != null && registrations.waitingByChunk.containsKey(chunkPos)) {
			registrations.loadingChunks.add(chunkPos);
		}
	}

	static void onChunkUnload(ServerLevel level, ChunkPos chunkPos) {
		PendingRegistrations registrations = PENDING.get(level);
		if (registrations != null) {
			registrations.loadingChunks.remove(chunkPos);
			registrations.ready.removeAll(chunkPos);
			Set.copyOf(registrations.waitingByChunk.get(chunkPos)).stream()
					.filter(pos -> ChunkPos.containing(pos).equals(chunkPos)).forEach(registrations::stopWaiting);
		}
	}

	static void drain(ServerLevel level) {
		PendingRegistrations registrations = PENDING.get(level);
		if (registrations == null) {
			return;
		}

		// CHUNK_LOAD может прийти до того, как чанк станет виден через getChunkNow.
		registrations.loadingChunks.removeIf(chunkPos -> {
			if (level.getChunkSource().getChunkNow(chunkPos.x(), chunkPos.z()) == null) {
				return false;
			}
			Set.copyOf(registrations.waitingByChunk.get(chunkPos)).forEach(pos -> enqueue(level, pos));
			return true;
		});

		SetMultimap<ChunkPos, BlockPos> batch = registrations.ready;
		registrations.ready = HashMultimap.create();
		batch.asMap().forEach((chunkPos, positions) -> {
			var chunk = level.getChunkSource().getChunkNow(chunkPos.x(), chunkPos.z());
			if (chunk == null) {
				registrations.ready.putAll(chunkPos, positions);
				return;
			}
			for (BlockPos pos : positions) {
				registrations.stopWaiting(pos);
				var blockEntity = chunk.getBlockEntities().get(pos);
				if (blockEntity instanceof IControllableStorage storage && !blockEntity.isRemoved()) {
					registerStorage(level, pos, storage);
				}
			}
		});

		if (registrations.ready.isEmpty() && registrations.waitingByStorage.isEmpty() && registrations.loadingChunks.isEmpty()) {
			PENDING.remove(level);
		}
	}

	private static void registerStorage(ServerLevel level, BlockPos pos, IControllableStorage storage) {
		BlockPos controllerPos = storage.getControllerPos().orElse(null);
		if (controllerPos == null) {
			storage.tryToAddToController();
			return;
		}
		WorldHelper.getExistingBlockEntity(level, controllerPos, ControllerBlockEntityBase.class).ifPresentOrElse(controller -> {
			BlockPos controlledPos = storage.getControlledStorageBlockPos();
			if (controller.isStorageConnected(controlledPos)) {
				if (storage.hasStorageData()) {
					controller.addStorageStacksAndRegisterListeners(controlledPos);
				}
			} else {
				storage.removeControllerPos();
				storage.tryToAddToController();
			}
		}, () -> waitForChunk(level, pos, controllerPos));
	}

	static void waitForAdjacentChunks(ServerLevel level, BlockPos storagePos) {
		for (Direction direction : Direction.values()) {
			BlockPos neighbor = storagePos.relative(direction);
			waitForChunk(level, storagePos, neighbor);
			WorldHelper.getExistingBlockEntity(level, neighbor, IControllerBoundable.class).filter(IControllerBoundable::canConnectStorages)
					.flatMap(IControllerBoundable::getControllerPos).ifPresent(controllerPos -> waitForChunk(level, storagePos, controllerPos));
		}
	}

	private static void waitForChunk(ServerLevel level, BlockPos storagePos, BlockPos targetPos) {
		if (level.isInValidBounds(targetPos) && !WorldHelper.isChunkLoaded(level, targetPos)) {
			PendingRegistrations registrations = PENDING.computeIfAbsent(level, ignored -> new PendingRegistrations());
			BlockPos pos = storagePos.immutable();
			ChunkPos targetChunk = ChunkPos.containing(targetPos);
			registrations.waitingByStorage.put(pos, targetChunk);
			registrations.waitingByChunk.put(targetChunk, pos);
			// Этот индекс также позволяет убрать ожидания при выгрузке самого хранилища.
			registrations.waitingByChunk.put(ChunkPos.containing(pos), pos);
		}
	}

	private static final class PendingRegistrations {
		private SetMultimap<ChunkPos, BlockPos> ready = HashMultimap.create();
		private final Set<ChunkPos> loadingChunks = new HashSet<>();
		private final SetMultimap<BlockPos, ChunkPos> waitingByStorage = HashMultimap.create();
		private final SetMultimap<ChunkPos, BlockPos> waitingByChunk = HashMultimap.create();

		private void stopWaiting(BlockPos storagePos) {
			waitingByStorage.removeAll(storagePos).forEach(chunkPos -> waitingByChunk.remove(chunkPos, storagePos));
			waitingByChunk.remove(ChunkPos.containing(storagePos), storagePos);
		}
	}
}
