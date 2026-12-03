# Catalog

Four programs in this project are checked by `gradlew check`. Each one is Kotlin written in the verified subset and marked `@Verified`. The plugin emits a Lean definition, and the theorems in [lean/Proofs.lean](lean/Proofs.lean) are proved about that definition. A false theorem, or a function that no longer has the stated property, fails the build.

The proofs are about the generated Lean. The Kotlin that runs is the same source. These inputs are small on purpose: the theorems cover every value by induction, so they do not build a large list or tree.

## List

[src/main/kotlin/example/IntList.kt](src/main/kotlin/example/IntList.kt)

`append`, `reverse`, and `length` peel one `Cons` cell at a time.

```kotlin
@Verified
fun reverse(xs: IntList): IntList = when (xs) {
    is Nil -> Nil
    is Cons -> append(reverse(xs.tail), Cons(xs.head, Nil))
}
```

Proved in `lean/Proofs.lean`:

- `append xs .Nil = xs`
- `append (append a b) c = append a (append b c)`
- `reverse (append a b) = append (reverse b) (reverse a)`
- `reverse (reverse xs) = xs`
- `length (append a b) = length a + length b`, with `Int32` addition, which wraps

`reverse_reverse` is false if `reverse` returns its input unchanged. That is the kind of break these theorems are for.

## Tree

[src/main/kotlin/example/Tree.kt](src/main/kotlin/example/Tree.kt)

A binary tree is the next shape: one value and two recursive children. `mirror` swaps the children. `size` counts the nodes.

```kotlin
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
```

```lean
theorem mirror_mirror (t : Tree) : mirror (mirror t) = t := by
  induction t with
  | Leaf => simp [mirror]
  | Node left value right ihl ihr => simp [mirror, ihl, ihr]

theorem size_mirror (t : Tree) : size (mirror t) = size t := by
  induction t with
  | Leaf => simp [size, mirror]
  | Node left value right ihl ihr =>
    simp [size, mirror, ihl, ihr]
    ac_rfl
```

`ac_rfl` is there because `Int32` addition wraps and is still commutative. Swapping the two recursive calls changes the order of the adds, and the sums are still equal.

## Expressions

[src/main/kotlin/example/Expr.kt](src/main/kotlin/example/Expr.kt)

`Expr` is a sealed arithmetic expression. `eval` gives its `Int32` value. `doubleNeg` walks the expression and deletes a negation of a negation. The walk looks inside a `Neg` by matching on that inner expression, which is still structural recursion.

```kotlin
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
```

```lean
theorem eval_neg_neg (e : Expr) : eval (.Neg (.Neg e)) = eval e := by
  simp [eval, Int32.neg_neg]

theorem eval_add_comm (a b : Expr) : eval (.Add a b) = eval (.Add b a) := by
  simp [eval, Int32.add_comm]

theorem eval_doubleNeg : (e : Expr) → eval (doubleNeg e) = eval e
  | .Num _ => by simp [doubleNeg, eval]
  | .Add left right => by simp [doubleNeg, eval, eval_doubleNeg left, eval_doubleNeg right]
  | .Neg (.Num _) => by simp [doubleNeg, eval]
  | .Neg (.Add left right) => by
    simp [doubleNeg, eval, eval_doubleNeg left, eval_doubleNeg right]
  | .Neg (.Neg inner) => by
    unfold doubleNeg
    simp [eval_doubleNeg inner, eval_neg_neg]
```

`Int32.neg_neg` holds for `Int.MIN_VALUE` as well, because negation wraps: negating the minimum value yields the minimum value again. `eval_add_comm` is commutativity of wrapping addition, read off the two `Add` nodes.

## Insertion sort

[src/main/kotlin/example/Sort.kt](src/main/kotlin/example/Sort.kt)

`orderedInsert` walks an `IntList` and places `x` at the first cell that is not strictly after it. `sort` inserts each head into the sorted tail. The comparison is `<=` on `Int`, emitted as `decide (x <= head)`.

```kotlin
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
```

`Sorted` is written in Lean, not generated. A list is sorted when each cell is `<=` the next, as `Int32`.

```lean
def Sorted : IntList → Prop
  | .Nil => True
  | .Cons _ .Nil => True
  | .Cons x (.Cons y ys) => x ≤ y ∧ Sorted (.Cons y ys)

theorem sort_sorted (xs : IntList) : Sorted (sort xs) := by
  induction xs with
  | Nil =>
    unfold sort
    simp [Sorted]
  | Cons head tail ih =>
    unfold sort
    exact orderedInsert_sorted head (sort tail) ih

theorem length_sort (xs : IntList) : length (sort xs) = length xs := by
  induction xs with
  | Nil =>
    unfold sort
    simp [length]
  | Cons head tail ih =>
    unfold sort
    simp [length, length_orderedInsert, ih]
```

`orderedInsert_sorted` is the longer proof in `lean/Proofs.lean`. It is an induction on the list, then a split on `decide (x <= head)`. The branch where `x` is not `<=` the head uses the fact that `Int32` order is total, so the head is `<=` `x`. `sort_sorted` is false for a sort that drops an element or that fails to order one pair. `length_sort` is false for a sort that drops an element and happens to return a sorted shorter list.
