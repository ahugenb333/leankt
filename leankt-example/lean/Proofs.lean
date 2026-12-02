import Generated.«example».IntList

open «example»

theorem append_nil (xs : IntList) : append xs .Nil = xs := by
  induction xs with
  | Nil => rfl
  | Cons head tail ih => simp [append, ih]

theorem append_assoc (a b c : IntList) : append (append a b) c = append a (append b c) := by
  induction a with
  | Nil => rfl
  | Cons head tail ih => simp [append, ih]

theorem reverse_append (a b : IntList) : reverse (append a b) = append (reverse b) (reverse a) := by
  induction a with
  | Nil => simp [reverse, append, append_nil]
  | Cons head tail ih => simp [reverse, append, append_assoc, ih]

theorem reverse_reverse (xs : IntList) : reverse (reverse xs) = xs := by
  induction xs with
  | Nil => simp [reverse]
  | Cons head tail ih => simp [reverse, reverse_append, append, ih]

theorem length_append (a b : IntList) : length (append a b) = length a + length b := by
  induction a with
  | Nil => simp [length, append]
  | Cons head tail ih =>
    simp [length, append, ih]
    ac_rfl
