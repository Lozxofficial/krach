package dev.krach.blocks.runtime

import kotlin.math.abs
import kotlin.math.floor

/**
 * A value flowing through a running block program.
 *
 * Everything coerces to everything else, the way it does in Scratch: a block never fails because a
 * number turned up where text was expected.
 */
sealed class KValue {
    data class Num(val value: Double) : KValue()

    data class Text(val value: String) : KValue()

    data class Bool(val value: Boolean) : KValue()

    /** Mutable on purpose: list blocks change a list in place, and two names can share one. */
    class KList(val items: MutableList<KValue> = mutableListOf()) : KValue() {
        override fun equals(other: Any?): Boolean = other is KList && other.items == items
        override fun hashCode(): Int = items.hashCode()
        override fun toString(): String = "KList(${items.joinToString()})"
    }

    /** What a function that never returned anything gives back. */
    data object None : KValue()

    fun asNumber(): Double = when (this) {
        is Num -> value
        is Text -> value.trim().toDoubleOrNull() ?: 0.0
        is Bool -> if (value) 1.0 else 0.0
        is KList -> items.size.toDouble()
        None -> 0.0
    }

    fun asText(): String = when (this) {
        is Num -> formatNumber(value)
        is Text -> value
        is Bool -> value.toString()
        is KList -> items.joinToString(prefix = "[", postfix = "]") { it.asText() }
        None -> ""
    }

    fun asBool(): Boolean = when (this) {
        is Bool -> value
        is Num -> value != 0.0
        is Text -> value.equals("true", ignoreCase = true) ||
            (value.trim().toDoubleOrNull()?.let { it != 0.0 } ?: false)
        is KList -> items.isNotEmpty()
        None -> false
    }

    /** True when this value should be compared as a number rather than as text. */
    fun looksNumeric(): Boolean = when (this) {
        is Num -> true
        is Bool -> false
        is Text -> value.trim().isNotEmpty() && value.trim().toDoubleOrNull() != null
        is KList -> false
        None -> false
    }

    companion object {
        val ZERO = Num(0.0)
        val EMPTY = Text("")
    }
}

/** Prints 5 rather than 5.0, which is what people expect from a block that counts things. */
fun formatNumber(value: Double): String = when {
    value.isNaN() -> "NaN"
    value == Double.POSITIVE_INFINITY -> "Infinity"
    value == Double.NEGATIVE_INFINITY -> "-Infinity"
    value == floor(value) && abs(value) < 1e15 -> value.toLong().toString()
    else -> value.toString()
}
