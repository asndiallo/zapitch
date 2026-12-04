package app.zapitch.presentation.profile

import app.zapitch.domain.usecase.PinRules

public enum class NewPinStep { Choose, Confirm, Retry }

/** A new PIN typed twice, so a slip on the remote can't lock anyone out. */
internal data class NewPin(
    val step: NewPinStep = NewPinStep.Choose,
    private val first: String = "",
    private val typed: String = "",
) {
    val typedCount: Int get() = typed.length

    /** The PIN, once it was typed the same both times. */
    var chosen: String? = null
        private set

    fun type(digit: Int): NewPin {
        val next = typed + digit
        if (next.length < PinRules.LENGTH) return copy(typed = next)
        return when {
            step != NewPinStep.Confirm -> NewPin(NewPinStep.Confirm, first = next)
            next == first -> NewPin(step).also { it.chosen = next }
            else -> NewPin(NewPinStep.Retry)
        }
    }

    fun delete(): NewPin = copy(typed = typed.dropLast(1))

    override fun toString(): String = "NewPin($step, redacted)"
}
