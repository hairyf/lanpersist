package dev.lanpersist.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Lets {@link dev.lanpersist.LanPersist} drive the two client fields that decide whether this client
 * behaves as the host of an integrated server:
 * <ul>
 * <li>{@code pendingConnection} - the in-process connection used when rejoining the detached server,
 * the same way {@code Minecraft#doWorldLoad} hands a connection to the client;</li>
 * <li>{@code singleplayerServer} - cleared while the server runs in the background, and set again
 * after rejoining so the pause menu offers the world/LAN options again.</li>
 * </ul>
 */
@Mixin(Minecraft.class)
public interface MinecraftAccessor {
	@Mutable
	@Accessor("pendingConnection")
	void lanpersist$setPendingConnection(Connection connection);

	@Mutable
	@Accessor("isLocalServer")
	void lanpersist$setLocalServer(boolean localServer);

	@Mutable
	@Accessor("singleplayerServer")
	void lanpersist$setSingleplayerServer(IntegratedServer server);
}
