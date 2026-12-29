package dev.pneumono.client.mixin;

import dev.pneumono.core.HelperThreads;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ThreadFactory;

/** All helper threads of the game are made here. Mods that change how many there are replace these methods, and take care of the priorities themselves. */
@Mixin(Util.class)
abstract class UtilMixin {
	@ModifyArg(method = "makeExecutor", require = 0, at = @At(value = "INVOKE", target = "Ljava/util/concurrent/ForkJoinPool;<init>(ILjava/util/concurrent/ForkJoinPool$ForkJoinWorkerThreadFactory;Ljava/lang/Thread$UncaughtExceptionHandler;Z)V"))
	private static ForkJoinPool.ForkJoinWorkerThreadFactory pneumono$knowHelpers(ForkJoinPool.ForkJoinWorkerThreadFactory game) {
		return pool -> HelperThreads.OF_THE_GAME.add(game.newThread(pool));
	}

	@ModifyArg(method = "makeIoExecutor", require = 0, at = @At(value = "INVOKE", target = "Ljava/util/concurrent/Executors;newCachedThreadPool(Ljava/util/concurrent/ThreadFactory;)Ljava/util/concurrent/ExecutorService;"))
	private static ThreadFactory pneumono$knowFileHelpers(ThreadFactory game) {
		return work -> HelperThreads.OF_THE_GAME.add(game.newThread(work));
	}
}
