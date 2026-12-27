package cl.franciscosolis.simplecoreapi.modules.dialog

import kotlin.math.roundToLong
import kotlin.math.sign

/**
 * One input of a dialog form. [L] is the text type of the platform: Adventure's `Component` on
 * Paper, a legacy `String` on Spigot.
 *
 * The [key] identifies the value in [FormValues] and may only hold letters, digits and `_`.
 */
public sealed class FormField<out L>(public val key: String, public val label: L) {

    init {
        require(KEY.matches(key)) { "Invalid field key: '$key'" }
    }

    /** [value], as sent by a client, converted to the type of this field, or `null` if unacceptable. */
    internal abstract fun parse(value: Any?): Any?

    /** A single line of text of at most [maxLength] characters, without `§`. It may be empty. */
    public class Text<out L>(
        key: String,
        label: L,
        public val initial: String = "",
        public val maxLength: Int = 32,
    ) : FormField<L>(key, label) {

        init {
            require(maxLength > 0) { "maxLength must be positive: $maxLength" }
            require(initial.length <= maxLength) { "initial is longer than maxLength" }
        }

        override fun parse(value: Any?): String? =
            (value as? String)?.takeIf { text -> text.length <= maxLength && text.none { it.isISOControl() || it == '§' } }
    }

    /** A checkbox. */
    public class Toggle<out L>(key: String, label: L, public val initial: Boolean = false) : FormField<L>(key, label) {

        // Booleans travel as an NBT byte, which some platforms hand over as the number 0 or 1.
        override fun parse(value: Any?): Boolean? = when {
            value is Boolean -> value
            value is Number && value.toDouble() == 0.0 -> false
            value is Number && value.toDouble() == 1.0 -> true
            else -> null
        }
    }

    /**
     * A slider between [min] and [max], both included. With a [step], values are rounded to the
     * nearest [initial] ± n steps, which are the positions the client offers.
     */
    public class Range<out L>(
        key: String,
        label: L,
        public val min: Float,
        public val max: Float,
        public val initial: Float = min,
        public val step: Float? = null,
    ) : FormField<L>(key, label) {

        init {
            require(min.isFinite() && max.isFinite() && min < max) { "Invalid range: $min..$max" }
            require(initial in min..max) { "initial is out of range: $initial" }
            require(step == null || (step.isFinite() && step > 0)) { "Invalid step: $step" }
        }

        // NaN is in no range, so it is rejected too.
        override fun parse(value: Any?): Float? {
            val number = (value as? Number)?.toFloat()?.takeIf { it in min..max } ?: return null
            if (step == null) return number
            val steps = ((number.toDouble() - initial) / step).roundToLong()
            // Rounding may land just outside: the last valid position is one step closer to initial.
            return position(steps, step).takeIf { it in min..max } ?: position(steps - steps.sign, step)
        }

        private fun position(steps: Long, step: Float): Float = (initial + steps * step.toDouble()).toFloat()
    }

    /** One choice among [options]: the value is the chosen [Choice.id]. */
    public class Option<out L>(
        key: String,
        label: L,
        public val options: List<Choice<L>>,
        public val initial: String? = null,
    ) : FormField<L>(key, label) {

        init {
            require(options.isNotEmpty()) { "An option field needs options" }
            require(options.map { it.id }.toSet().size == options.size) { "Duplicate option id" }
            require(initial == null || options.any { it.id == initial }) { "Unknown initial option: $initial" }
        }

        override fun parse(value: Any?): String? = options.firstOrNull { it.id == value }?.id
    }

    /** An entry of an [Option] field. */
    public class Choice<out L>(public val id: String, public val label: L)

    private companion object {
        val KEY = Regex("[A-Za-z0-9_]+")
    }
}

/** The validated answers of a form, by field key. Asking for a wrong key or type throws. */
public class FormValues private constructor(private val values: Map<String, Any>) {

    /** Value of a [FormField.Text], or the chosen id of a [FormField.Option]. */
    public fun text(key: String): String = get(key)

    /** Value of a [FormField.Toggle]. */
    public fun toggle(key: String): Boolean = get(key)

    /** Value of a [FormField.Range]. */
    public fun number(key: String): Float = get(key)

    private inline fun <reified T> get(key: String): T =
        requireNotNull(values[key] as? T) { "No ${T::class.simpleName} field named '$key'" }

    public companion object {

        /**
         * Validates what a client sent, which cannot be trusted. [raw] gives the received value of
         * a field, or `null`.
         *
         * @return `null` if any field is missing, of the wrong type, too long or out of range.
         */
        public fun parse(fields: List<FormField<*>>, raw: (FormField<*>) -> Any?): FormValues? =
            FormValues(fields.associate { it.key to (it.parse(raw(it)) ?: return null) })
    }
}
