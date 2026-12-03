package example

import io.github.ahugenb333.leankt.Verified

@Verified
sealed interface Expr

data class Num(val n: Int) : Expr

data class Add(val left: Expr, val right: Expr) : Expr

data class Neg(val inner: Expr) : Expr

@Verified
fun eval(e: Expr): Int = when (e) {
    is Num -> e.n
    is Add -> eval(e.left) + eval(e.right)
    is Neg -> -eval(e.inner)
}

@Verified
fun doubleNeg(e: Expr): Expr = when (e) {
    is Num -> e
    is Add -> Add(doubleNeg(e.left), doubleNeg(e.right))
    is Neg -> {
        val x = e.inner
        when (x) {
            is Num -> Neg(x)
            is Add -> Neg(Add(doubleNeg(x.left), doubleNeg(x.right)))
            is Neg -> doubleNeg(x.inner)
        }
    }
}
