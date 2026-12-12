package com.mrboomdev.catlauncher.data

import com.udojava.evalex.Expression
import com.udojava.evalex.Function as EvalFunction
import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * Evaluates arithmetic typed into the search field, so the drawer can preview
 * a calculator answer above the search bar.
 *
 * Parsing and evaluation are done by EvalEx, which brings functions like
 * `SQRT`, `LOG`, `LOG10`, `ABS`, `MIN`, `MAX`, `ROUND`, the trigonometric
 * functions and the `PI` / `e` constants on top of the usual operators.
 *
 * Trigonometric functions take degrees, like a pocket calculator
 * (`SIN(30)` is `0.5`); the `R` variants (`SINR`, `COSR`, `TANR`) take
 * radians.
 */
object MathExpression {
    private const val MAX_LENGTH = 120
    /** Significant digits of the preview; enough to hide floating point noise. */
    private const val PRECISION = 11
    private const val MAX_ABS_VALUE = "1e15"

    private val maxAbsValue = BigDecimal(MAX_ABS_VALUE)
    private val plainNumber = Regex("^-?\\d+(\\.\\d+)?$")
    private val operators = charArrayOf('+', '-', '*', '/', '%', '^')

    /** Returns the formatted result, or null when the text is not arithmetic. */
    fun evaluate(text: String): String? {
        val expression = text.trim()
            .replace('×', '*')
            .replace('÷', '/')

        if(expression.isEmpty() || expression.length > MAX_LENGTH) return null
        if(!looksLikeMath(expression)) return null

        // Commas separate function arguments (MIN(3,7)), so a decimal comma
        // is only tried as a fallback when the expression does not parse.
        var value = evalOrNull(expression)

        if(value == null && expression.contains(',')) {
            value = evalOrNull(expression.replace(',', '.'))
        }

        if(value == null) return null
        if(value.abs() > maxAbsValue) return null

        return value.toPlainString()
    }

    private fun looksLikeMath(expression: String): Boolean {
        // A lone number is not an equation worth previewing
        if(plainNumber.matches(expression)) return false

        return expression.any { it in operators } || expression.contains('(')
    }

    private fun evalOrNull(text: String): BigDecimal? {
        return try {
            eval(text)
        } catch(_: Throwable) {
            null
        }
    }

    private fun eval(text: String): BigDecimal {
        val expression = Expression(text)
        expression.setPrecision(PRECISION)

        expression.addFunction(TrigFunction("sin") { sin(Math.toRadians(it)) })
        expression.addFunction(TrigFunction("cos") { cos(Math.toRadians(it)) })
        expression.addFunction(TrigFunction("tan") { tan(Math.toRadians(it)) })

        expression.addFunction(TrigFunction("sinr") { sin(it) })
        expression.addFunction(TrigFunction("cosr") { cos(it) })
        expression.addFunction(TrigFunction("tanr") { tan(it) })

        return expression.eval()
            .round(MathContext(PRECISION))
            .stripTrailingZeros()
    }

    /**
     * Single argument numeric function. The degree based trigonometric
     * functions are the same names EvalEx itself uses, just re-registered
     * on top of the built-in radian versions.
     */
    private class TrigFunction(
        private val name: String,
        private val apply: (Double) -> Double
    ) : EvalFunction {
        override fun getName(): String = name
        override fun getNumParams(): Int = 1
        override fun numParamsVaries(): Boolean = false
        override fun isBooleanFunction(): Boolean = false

        override fun eval(values: List<BigDecimal>): BigDecimal {
            return BigDecimal(apply(values[0].toDouble()))
                .round(MathContext(PRECISION))
        }

        override fun lazyEval(values: List<Expression.LazyNumber>): Expression.LazyNumber {
            val result = eval(values.map { it.eval() })

            return object : Expression.LazyNumber {
                override fun eval(): BigDecimal = result
                override fun getString(): String = result.toPlainString()
            }
        }
    }
}
