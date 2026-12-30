package app.olauncher.helper

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

private const val OPERATORS = "+-−*/×÷xX"

// Numbers alone are ordinary app searches. Only arithmetic input holds back auto-launch.
internal fun isCalculationInput(text: String): Boolean =
    text.any { it in OPERATORS } && text.any { it.isDigit() } && text.all {
        it.isDigit() || it.isWhitespace() || it in OPERATORS || it in ".()="
    }

internal fun calculate(text: String): String? {
    if (text.length !in 3..200) return null
    // Keep the completed expression visible while the next operand is being typed.
    val input = text.trimEnd()
    val last = input.lastOrNull() ?: return null
    val expression = if (last in OPERATORS || last == '.' || last == '=') input.dropLast(1) else input
    return Expression(expression).evaluate()
}

private class Expression(private val input: String) {
    private var position = 0
    private var hasOperation = false
    private var repeatingDivision = false

    fun evaluate(): String? {
        val result = sum() ?: return null
        skipSpaces()
        if (!hasOperation || position != input.length) return null
        // Round repeating decimals only at the end, so 1 / 3 * 3 displays as 1.
        val value = if (repeatingDivision && result.scale() > 10) {
            val places = maxOf(10, result.scale() - result.precision() + 10)
            result.setScale(places, RoundingMode.HALF_UP)
        } else result
        return value.stripTrailingZeros().toPlainString()
    }

    private fun sum(): BigDecimal? {
        var value = product() ?: return null
        while (true) {
            value = when {
                take('+') -> value + (product() ?: return null)
                take('-') || take('−') -> value - (product() ?: return null)
                else -> return value
            }
            hasOperation = true
        }
    }

    private fun product(): BigDecimal? {
        var value = factor() ?: return null
        while (true) {
            value = when {
                take('*') || take('×') || take('x') || take('X') -> value * (factor() ?: return null)
                take('/') || take('÷') -> divide(value, factor() ?: return null) ?: return null
                else -> return value
            }
            hasOperation = true
        }
    }

    private fun divide(value: BigDecimal, divisor: BigDecimal): BigDecimal? {
        if (divisor.signum() == 0) return null
        return try {
            value.divide(divisor)
        } catch (_: ArithmeticException) {
            repeatingDivision = true
            value.divide(divisor, MathContext.DECIMAL128)
        }
    }

    private fun factor(): BigDecimal? {
        val negative = take('-') || take('−')
        val value = if (take('(')) {
            val nested = sum() ?: return null
            if (!take(')')) return null
            nested
        } else {
            val start = position
            while (input.getOrNull(position)?.isDigit() == true) position++
            if (input.getOrNull(position) == '.') {
                position++
                if (input.getOrNull(position)?.isDigit() != true) return null
                while (input.getOrNull(position)?.isDigit() == true) position++
            }
            if (position == start) return null
            input.substring(start, position).toBigDecimalOrNull() ?: return null
        }
        return if (negative) value.negate() else value
    }

    private fun take(character: Char): Boolean {
        skipSpaces()
        if (input.getOrNull(position) != character) return false
        position++
        return true
    }

    private fun skipSpaces() {
        while (input.getOrNull(position)?.isWhitespace() == true) position++
    }
}
