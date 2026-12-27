package cl.franciscosolis.simplecoreapi.velocity

import cl.franciscosolis.simplecoreapi.Platform
import cl.franciscosolis.simplecoreapi.SimpleCoreAPI
import cl.franciscosolis.simplecoreapi.module.ModuleManager
import cl.franciscosolis.simplecoreapi.velocity.modules.messaging.ChannelFilter
import com.google.inject.Inject
import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.connection.PluginMessageEvent
import com.velocitypowered.api.event.player.ServerPostConnectEvent
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent
import com.velocitypowered.api.plugin.annotation.DataDirectory
import com.velocitypowered.api.proxy.ProxyServer
import java.nio.file.Path
import java.util.logging.Logger

/**
 * Velocity plugin that initializes SimpleCoreAPI. The proxy creates it from
 * `velocity-plugin.json`.
 *
 * It loads no modules: each one is instantiated when the first plugin asks for it.
 */
public class VelocityBootstrap @Inject constructor(
    /** The proxy SimpleCoreAPI is running on. */
    public val server: ProxyServer,
    private val logger: Logger,
    @param:DataDirectory private val dataDirectory: Path,
) {

    /** Runs before the handlers of the other plugins: the higher the priority, the earlier. */
    @Subscribe(priority = Short.MAX_VALUE)
    public fun onProxyInitialize(event: ProxyInitializeEvent) {
        instance = this
        SimpleCoreAPI.init(Platform.VELOCITY, logger, dataDirectory.toFile())
        // Instantiates no module: clients must not reach the messaging channel in any case.
        ChannelFilter.install(server)
    }

    /** Runs last, so no other plugin lets a message of the messaging channel through again. */
    @Subscribe(priority = Short.MIN_VALUE)
    public fun onPluginMessage(event: PluginMessageEvent) {
        ChannelFilter.onPluginMessage(event)
    }

    @Subscribe
    public fun onServerPostConnect(event: ServerPostConnectEvent) {
        ChannelFilter.onServerConnected(event)
    }

    /** Runs after the handlers of the other plugins, which may still use their modules. */
    @Subscribe(priority = Short.MIN_VALUE)
    public fun onProxyShutdown(event: ProxyShutdownEvent) {
        ModuleManager.disableAll()
        SimpleCoreAPI.reset()
    }

    public companion object {

        /** The plugin instance, available from the moment the proxy initializes it. */
        public lateinit var instance: VelocityBootstrap
            private set
    }
}
