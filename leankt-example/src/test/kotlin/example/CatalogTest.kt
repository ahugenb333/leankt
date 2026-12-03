package example

import kotlin.test.Test
import kotlin.test.assertEquals

class CatalogTest {
    @Test
    fun mirrorRoundTripKeepsSize() {
        val tree = Node(Node(Leaf, 1, Leaf), 2, Node(Leaf, 3, Leaf))
        assertEquals(tree, mirror(mirror(tree)))
        assertEquals(3, size(mirror(tree)))
    }

    @Test
    fun evalAgreesWithDoubleNegation() {
        val expr = Add(Num(1), Neg(Neg(Num(2))))
        assertEquals(3, eval(expr))
        assertEquals(eval(expr), eval(doubleNeg(expr)))
        assertEquals(eval(Add(Num(4), Num(5))), eval(Add(Num(5), Num(4))))
    }

    @Test
    fun sortOrdersAndKeepsLength() {
        val xs = Cons(3, Cons(1, Cons(2, Nil)))
        assertEquals(Cons(1, Cons(2, Cons(3, Nil))), sort(xs))
        assertEquals(3, length(sort(xs)))
    }
}
