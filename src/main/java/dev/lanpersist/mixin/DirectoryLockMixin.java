package dev.lanpersist.mixin;

import dev.lanpersist.LanPersist;
import java.nio.file.Path;
import net.minecraft.util.DirectoryLock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DirectoryLock.class)
public abstract class DirectoryLockMixin {
	/**
	 * The singleplayer world list asks this for every world and drops a world entirely when the check
	 * throws. While our detached server holds the lock, the check throws
	 * {@code OverlappingFileLockException} (the same game process already owns the lock), so the world
	 * the player is hosting would silently disappear from the list.
	 *
	 * <p>Reporting it as unlocked keeps the entry normal and clickable; the actual join goes through
	 * {@code WorldOpenFlowsMixin}, which rejoins the running server instead of opening the folder again.
	 */
	@Inject(method = "isLocked", at = @At("HEAD"), cancellable = true)
	private static void lanpersist$hideDetachedLock(Path path, CallbackInfoReturnable<Boolean> cir) {
		if (LanPersist.isDetachedWorldPath(path)) {
			cir.setReturnValue(false);
		}
	}
}
