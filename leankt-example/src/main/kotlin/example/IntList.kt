package example

import io.github.ahugenb333.leankt.Verified

@Verified
sealed interface IntList

data object Nil : IntList

data class Cons(val head: Int, val tail: IntList) : IntList

@Verified
fun append(xs: IntList, ys: IntList): IntList = when (xs) {
    is Nil -> ys
    is Cons -> Cons(xs.head, append(xs.tail, ys))
}

@Verified
fun reverse(xs: IntList): IntList = when (xs) {
    is Nil -> Nil
    is Cons -> append(reverse(xs.tail), Cons(xs.head, Nil))
}

@Verified
fun length(xs: IntList): Int = when (xs) {
    is Nil -> 0
    is Cons -> length(xs.tail) + 1
}
