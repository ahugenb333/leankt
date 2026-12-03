package example

import io.github.ahugenb333.leankt.Verified

@Verified
fun orderedInsert(x: Int, xs: IntList): IntList = when (xs) {
    is Nil -> Cons(x, Nil)
    is Cons -> if (x <= xs.head) Cons(x, xs) else Cons(xs.head, orderedInsert(x, xs.tail))
}

@Verified
fun sort(xs: IntList): IntList = when (xs) {
    is Nil -> Nil
    is Cons -> orderedInsert(xs.head, sort(xs.tail))
}
