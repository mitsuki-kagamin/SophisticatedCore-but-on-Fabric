package net.p3pp3rf1y.sophisticatedcore.controller;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTypes;
import net.minecraft.world.level.chunk.LevelChunk;
import net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ControllerRegistrationQueueTest {
	private static final BlockPos STORAGE = new BlockPos(15, 64, 0);
	private static final BlockPos CONTROLLER = STORAGE.east();
	private final ServerLevel level = mock(ServerLevel.class);
	private final ServerChunkCache chunkSource = mock(ServerChunkCache.class);
	private final Map<ChunkPos, LevelChunk> visible = new HashMap<>();

	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	ControllerRegistrationQueueTest() {
		when(level.getChunkSource()).thenReturn(chunkSource);
		when(level.isInValidBounds(any())).thenReturn(true);
		when(chunkSource.getChunkNow(anyInt(), anyInt())).thenAnswer(call -> visible.get(new ChunkPos(call.getArgument(0), call.getArgument(1))));
	}

	@AfterEach
	void verifyNoBlockingLookup() {
		verify(level, never()).getBlockEntity(any());
		verify(chunkSource, atLeastOnce()).getChunkNow(anyInt(), anyInt());
		verifyNoMoreInteractions(chunkSource);
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	void linksAcrossChunkBoundaryInEitherLoadOrder(boolean controllerFirst) {
		TestStorage storage = storage(STORAGE);
		ControllerBlockEntityBase controller = controller(CONTROLLER);
		if (controllerFirst) {
			publish(controller);
		}
		storage.registerWithControllerOnLoad();
		verifyNoInteractions(chunkSource);
		ControllerRegistrationQueue.drain(level);
		assertTrue(storage.getControllerPos().isEmpty());

		publish(storage);
		ControllerRegistrationQueue.drain(level);
		if (!controllerFirst) {
			assertTrue(storage.getControllerPos().isEmpty());
			ControllerRegistrationQueue.onChunkLoad(level, ChunkPos.containing(CONTROLLER));
			ControllerRegistrationQueue.drain(level);
			assertTrue(storage.getControllerPos().isEmpty());
			publish(controller);
		}
		ControllerRegistrationQueue.drain(level);
		assertEquals(Optional.of(CONTROLLER), storage.getControllerPos());
		verify(controller).addStorage(STORAGE);
	}

	@Test
	void retriesWhenAnAdjacentStorageAlreadyKnowsADistantController() {
		BlockPos controllerPos = CONTROLLER.offset(16, 0, 0);
		TestStorage storage = storage(STORAGE);
		TestStorage neighbor = storage(CONTROLLER);
		neighbor.setControllerPos(controllerPos);
		ControllerBlockEntityBase controller = controller(controllerPos);
		publish(storage);
		publish(neighbor);
		storage.registerWithControllerOnLoad();
		ControllerRegistrationQueue.drain(level);
		assertTrue(storage.getControllerPos().isEmpty());

		publish(controller);
		ControllerRegistrationQueue.onChunkLoad(level, ChunkPos.containing(controllerPos));
		ControllerRegistrationQueue.drain(level);
		assertEquals(Optional.of(controllerPos), storage.getControllerPos());
	}

	@Test
	void preservesSavedMembershipWhileControllerIsUnavailable() {
		TestStorage storage = spy(storage(STORAGE));
		doReturn(true).when(storage).hasStorageData();
		storage.setControllerPos(CONTROLLER);
		ControllerBlockEntityBase controller = controller(CONTROLLER);
		doReturn(true).when(controller).isStorageConnected(STORAGE);
		doNothing().when(controller).addStorageStacksAndRegisterListeners(STORAGE);
		publish(storage);
		storage.registerWithControllerOnLoad();
		ControllerRegistrationQueue.drain(level);
		assertEquals(Optional.of(CONTROLLER), storage.getControllerPos());

		publish(controller);
		ControllerRegistrationQueue.onChunkLoad(level, ChunkPos.containing(CONTROLLER));
		ControllerRegistrationQueue.drain(level);
		ControllerRegistrationQueue.drain(level);
		verify(controller).addStorageStacksAndRegisterListeners(STORAGE);
		verify(controller, never()).addStorage(any());
	}

	@Test
	void doesNotRegisterAStorageThatUnloadedWhileWaiting() {
		TestStorage storage = storage(STORAGE);
		ControllerBlockEntityBase controller = controller(CONTROLLER);
		publish(storage);
		storage.registerWithControllerOnLoad();
		ControllerRegistrationQueue.drain(level);
		ChunkPos storageChunk = ChunkPos.containing(STORAGE);
		ControllerRegistrationQueue.onChunkUnload(level, storageChunk);
		visible.remove(storageChunk);

		publish(controller);
		ControllerRegistrationQueue.onChunkLoad(level, ChunkPos.containing(CONTROLLER));
		ControllerRegistrationQueue.drain(level);
		verify(controller, never()).addStorage(any());
		assertTrue(storage.getControllerPos().isEmpty());
	}

	private TestStorage storage(BlockPos pos) {
		TestStorage storage = new TestStorage(pos);
		storage.setLevel(level);
		return storage;
	}

	private ControllerBlockEntityBase controller(BlockPos pos) {
		ControllerBlockEntityBase controller = spy(new ControllerBlockEntityBase(BlockEntityTypes.CHEST, pos, Blocks.CHEST.defaultBlockState()) {
			@Override
			protected int getSearchRange() {
				return 32;
			}
		});
		controller.setLevel(level);
		return controller;
	}

	private void publish(BlockEntity blockEntity) {
		BlockPos pos = blockEntity.getBlockPos();
		LevelChunk chunk = mock(LevelChunk.class);
		when(chunk.getBlockEntities()).thenReturn(Map.of(pos, blockEntity));
		when(chunk.getBlockEntity(eq(pos), any(LevelChunk.EntityCreationType.class))).thenReturn(blockEntity);
		visible.put(ChunkPos.containing(pos), chunk);
	}

	private static class TestStorage extends BlockEntity implements IControllableStorage {
		private Optional<BlockPos> controllerPos = Optional.empty();

		private TestStorage(BlockPos pos) {
			super(BlockEntityTypes.CHEST, pos, Blocks.CHEST.defaultBlockState());
		}

		@Override
		public IStorageWrapper getStorageWrapper() {
			throw new AssertionError("Тестовое хранилище не содержит инвентаря");
		}

		@Override
		public boolean hasStorageData() {
			return false;
		}

		@Override
		public BlockPos getStorageBlockPos() {
			return getBlockPos();
		}

		@Override
		public ServerLevel getStorageBlockLevel() {
			return (ServerLevel) getLevel();
		}

		@Override
		public void setControllerPos(BlockPos pos) {
			controllerPos = Optional.of(pos);
		}

		@Override
		public Optional<BlockPos> getControllerPos() {
			return controllerPos;
		}

		@Override
		public void removeControllerPos() {
			controllerPos = Optional.empty();
		}
	}
}
