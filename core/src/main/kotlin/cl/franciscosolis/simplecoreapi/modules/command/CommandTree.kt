package cl.franciscosolis.simplecoreapi.modules.command

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.StringReader
import com.mojang.brigadier.arguments.ArgumentType
import com.mojang.brigadier.builder.ArgumentBuilder
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.builder.RequiredArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.exceptions.CommandSyntaxException
import com.mojang.brigadier.suggestion.SuggestionsBuilder

/*
 * A thin Kotlin layer over Brigadier, the command library every supported platform ships. The same
 * tree works everywhere:
 *
 * ```kotlin
 * val home = command<S>("home") {
 *     literal("set") {
 *         argument("name", StringArgumentType.word()) {
 *             suggest { listOf("base", "farm") }
 *             runs { ctx -> save(StringArgumentType.getString(ctx, "name")) }
 *         }
 *     }
 *     choice(listOf("list", "clear")) { action -> runs { run(action) } }
 * }
 * ```
 */

/** The root of a command tree. */
public fun <S> command(name: String, build: LiteralArgumentBuilder<S>.() -> Unit): LiteralArgumentBuilder<S> =
    LiteralArgumentBuilder.literal<S>(name).apply(build)

/** A subcommand: a fixed word. */
public fun <S> ArgumentBuilder<S, *>.literal(name: String, build: LiteralArgumentBuilder<S>.() -> Unit) {
    then(command(name, build))
}

/** A typed argument, read with `ctx.getArgument(name, ...)` or the getters of its [type]. */
public fun <S, T> ArgumentBuilder<S, *>.argument(
    name: String,
    type: ArgumentType<T>,
    build: RequiredArgumentBuilder<S, T>.() -> Unit,
) {
    then(RequiredArgumentBuilder.argument<S, T>(name, type).apply(build))
}

/** One of [options], as a subcommand each: anything else is rejected and all are suggested. */
public fun <S> ArgumentBuilder<S, *>.choice(
    options: Collection<String>,
    build: LiteralArgumentBuilder<S>.(option: String) -> Unit,
) {
    options.forEach { option -> literal(option) { build(option) } }
}

/** What happens when the command ends here. */
public fun <S> ArgumentBuilder<S, *>.runs(action: (CommandContext<S>) -> Unit) {
    executes {
        action(it)
        1
    }
}

/** Suggests the [values] that start with what has been typed. */
public fun <S, T> RequiredArgumentBuilder<S, T>.suggest(values: (CommandContext<S>) -> Iterable<String>) {
    suggests { context, builder ->
        values(context)
            .filter { it.startsWith(builder.remaining, ignoreCase = true) }
            .forEach(builder::suggest)
        builder.buildFuture()
    }
}

/**
 * Everything up to the next space, whatever the characters. For platforms that parse commands on
 * the server only: clients cannot be told about it, so it must not reach Paper or Velocity.
 */
public object TokenArgumentType : ArgumentType<String> {
    override fun parse(reader: StringReader): String {
        val start = reader.cursor
        while (reader.canRead() && reader.peek() != ' ') reader.skip()
        return reader.string.substring(start, reader.cursor)
    }
}

/**
 * Runs and completes a tree from the `args` of a classic command, for Spigot and BungeeCord, whose
 * API has no Brigadier registration.
 */
public class CommandTree<S>(command: LiteralArgumentBuilder<S>) {

    private val dispatcher = CommandDispatcher<S>()
    private val root = dispatcher.register(command)

    /** The name of the root literal. */
    public val name: String = root.name

    /** Runs the command. A syntax error is explained to [reply] together with the usage. */
    public fun execute(source: S, args: Array<String>, reply: (String) -> Unit) {
        try {
            dispatcher.execute((listOf(name) + args).joinToString(" ").trimEnd(), source)
        } catch (e: CommandSyntaxException) {
            reply(e.message ?: "Invalid command")
            dispatcher.getSmartUsage(root, source).values.forEach { reply("/$name $it") }
        }
    }

    /** What can replace the last of [args]. */
    public fun suggest(source: S, args: Array<String>): List<String> {
        val input = "$name " + args.joinToString(" ")
        val start = input.lastIndexOf(' ') + 1
        val context = dispatcher.parse(input, source).context
        val at = context.findSuggestionContext(input.length)
        val from = minOf(at.startPos, input.length)
        // Not getCompletionSuggestions: it also offers the nodes the source is not allowed to use.
        return at.parent.children
            .filter { it.canUse(source) }
            .flatMap { node ->
                runCatching {
                    node.listSuggestions(context.build(input), SuggestionsBuilder(input, from)).join().list
                }.getOrDefault(emptyList())
            }
            .filter { it.range.start >= start }
            .map { it.apply(input).substring(start) }
            .distinct()
    }
}
