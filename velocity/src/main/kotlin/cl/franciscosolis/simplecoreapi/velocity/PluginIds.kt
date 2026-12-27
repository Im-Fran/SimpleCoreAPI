package cl.franciscosolis.simplecoreapi.velocity

import com.velocitypowered.api.proxy.ProxyServer

/** The id of the [plugin] instance, failing clearly when it is not one. */
internal fun ProxyServer.idOf(plugin: Any): String = pluginManager.fromInstance(plugin)
    .orElseThrow {
        IllegalArgumentException(
            "${plugin.javaClass.name} is not a Velocity plugin: pass the instance the proxy created " +
                "from your @Plugin class",
        )
    }
    .description.id
