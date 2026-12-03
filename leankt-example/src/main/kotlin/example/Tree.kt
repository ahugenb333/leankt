package example

import io.github.ahugenb333.leankt.Verified

@Verified
sealed interface Tree

data object Leaf : Tree

data class Node(val left: Tree, val value: Int, val right: Tree) : Tree

@Verified
fun size(t: Tree): Int = when (t) {
    is Leaf -> 0
    is Node -> size(t.left) + size(t.right) + 1
}

@Verified
fun mirror(t: Tree): Tree = when (t) {
    is Leaf -> Leaf
    is Node -> Node(mirror(t.right), t.value, mirror(t.left))
}
