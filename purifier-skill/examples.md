# Purification examples

## Loop over a sealed list

Before:

```kotlin
fun reverse(xs: IntList): IntList {
    var acc: IntList = Nil
    var cur = xs
    while (cur is Cons) {
        acc = Cons(cur.head, acc)
        cur = cur.tail
    }
    return acc
}
```

After:

```kotlin
@Verified
fun reverse(xs: IntList): IntList = when (xs) {
    is Nil -> Nil
    is Cons -> append(reverse(xs.tail), Cons(xs.head, Nil))
}
```

`while` and `var` stay out. The loop peels `Cons`, so it becomes structural recursion. This reverse is the same function as the one in `leankt-example`.

## File read around a pure core

Before:

```kotlin
fun reversedLines(path: Path): List<String> {
    val lines = Files.readAllLines(path)
    val out = ArrayList<String>()
    for (i in lines.indices.reversed()) out.add(lines[i])
    return out
}
```

After: `Files.readAllLines` and `List<String>` stay in the shell. There is no verified core to extract until the caller represents the lines as a verified type such as `IntList` or a sealed list of a verified element type. Do not invent a `String` translation. Say so in the ledger.
