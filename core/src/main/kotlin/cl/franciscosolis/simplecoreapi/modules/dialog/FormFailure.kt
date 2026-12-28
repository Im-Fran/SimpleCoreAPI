package cl.franciscosolis.simplecoreapi.modules.dialog

/** Why a form ended without an answer the caller can use. */
public enum class FormFailure {
    /** The answer had a missing, mistyped, too long or out of range value. */
    INVALID,

    /** The timeout passed without an answer. */
    EXPIRED,
}
