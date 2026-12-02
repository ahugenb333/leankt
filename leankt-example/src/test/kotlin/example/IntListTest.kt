package example

import kotlin.test.Test
import kotlin.test.assertEquals

class IntListTest {
    @Test
    fun reverseRoundTrip() {
        val xs = Cons(1, Cons(2, Cons(3, Nil)))
        assertEquals(xs, reverse(reverse(xs)))
    }

    @Test
    fun lengthAdds() {
        val a = Cons(1, Cons(2, Nil))
        val b = Cons(3, Nil)
        assertEquals(3, length(append(a, b)))
    }
}
