package cl.franciscosolis.simplecoreapi.modules.placeholder

import java.util.logging.Level
import java.util.logging.Logger

private val IDENTIFIER = Regex("[a-z0-9-]+")

/** Whether [identifier] can name a PlaceholderAPI expansion: `_` separates it from the parameters. */
public fun isPlaceholderIdentifier(identifier: String): Boolean = IDENTIFIER.matches(identifier)

/** What [resolver] answers for [params]. A failure is logged and leaves the placeholder unresolved. */
public fun answerPlaceholder(logger: Logger, params: String, resolver: (String) -> String?): String? =
    runCatching { resolver(params) }
        .onFailure { logger.log(Level.SEVERE, "Placeholder '$params' failed", it) }
        .getOrNull()
