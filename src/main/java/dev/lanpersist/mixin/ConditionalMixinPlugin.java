package dev.lanpersist.mixin;

import java.util.List;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Applies the compatibility mixins only when the mod they patch is actually installed, so the mod
 * stays loadable in vanilla-ish setups.
 *
 * <p>The check goes through Fabric's mod list on purpose: loading the other mod's class from here
 * fails while Mixin is still preparing configs, which silently skipped the mixin in an earlier build.
 */
public class ConditionalMixinPlugin implements IMixinConfigPlugin {
	@Override
	public void onLoad(String mixinPackage) {
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		if (mixinClassName.endsWith("CarpetServerMixin")) {
			boolean apply = isModLoaded("carpet");
			LoggerFactory.getLogger("lanpersist").info("Carpet compatibility mixin {}", apply ? "enabled" : "not needed");
			return apply;
		}

		return true;
	}

	@Override
	public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
	}

	@Override
	public List<String> getMixins() {
		return null;
	}

	@Override
	public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}

	@Override
	public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}

	private static boolean isModLoaded(String modId) {
		try {
			return FabricLoader.getInstance().isModLoaded(modId);
		} catch (Throwable t) {
			return false;
		}
	}
}
