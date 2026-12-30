package mcexp.smoke;

import com.google.inject.Inject;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.proxy.ProxyServer;
import net.elytrium.limboapi.api.Limbo;
import net.elytrium.limboapi.api.LimboFactory;
import net.elytrium.limboapi.api.LimboSessionHandler;
import net.elytrium.limboapi.api.chunk.Dimension;
import net.elytrium.limboapi.api.event.LoginLimboRegisterEvent;

public final class SmokeWorld {
  private final ProxyServer server;

  @Inject
  public SmokeWorld(ProxyServer server) {
    this.server = server;
  }

  @Subscribe
  public void onLogin(LoginLimboRegisterEvent event) {
    LimboFactory factory = (LimboFactory) this.server.getPluginManager().getPlugin("limboapi")
        .flatMap(container -> container.getInstance()).orElseThrow();
    var world = factory.createVirtualWorld(Dimension.OVERWORLD, 0.5, 65, 0.5, 0, 0);
    world.setBlock(0, 64, 0, factory.createSimpleBlock(
        "minecraft:waxed_weathered_copper_trapdoor[facing=south,half=top,open=true,powered=false,waterlogged=false]"));
    Limbo limbo = factory.createLimbo(world).setName("SmokeWorld");
    event.addOnJoinCallback(() -> limbo.spawnPlayer(event.getPlayer(), new LimboSessionHandler() { }));
  }
}
