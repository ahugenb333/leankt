import Lean
import Generated.«example».Expr
import Generated.«example».IntList
import Generated.«example».Sort
import Generated.«example».Tree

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

def Sorted : IntList → Prop
  | .Nil => True
  | .Cons _ .Nil => True
  | .Cons x (.Cons y ys) => x ≤ y ∧ Sorted (.Cons y ys)

private theorem decide_le {a b : Int32} (h : decide (a <= b) = true) : a ≤ b :=
  of_decide_eq_true h

private theorem decide_not_le {a b : Int32} (h : ¬ decide (a <= b) = true) : b ≤ a := by
  have hfalse : decide (a <= b) = false := Bool.eq_false_iff.mpr h
  have hlt : b < a := Int32.not_le.mp (of_decide_eq_false hfalse)
  rw [Int32.lt_iff_toInt_lt] at hlt
  rw [Int32.le_iff_toInt_le]
  exact Int.le_of_lt hlt

theorem orderedInsert_sorted (x : Int32) (xs : IntList) (h : Sorted xs) : Sorted (orderedInsert x xs) := by
  induction xs with
  | Nil =>
    unfold orderedInsert
    simp [Sorted]
  | Cons head tail ih =>
    cases tail with
    | Nil =>
      unfold orderedInsert
      split
      · next hx => simpa [Sorted] using decide_le hx
      · next hx =>
        unfold orderedInsert
        simpa [Sorted] using decide_not_le hx
    | Cons y ys =>
      have hhead : head ≤ y := by simpa [Sorted] using h.1
      have htail : Sorted (.Cons y ys) := by simpa [Sorted] using h.2
      unfold orderedInsert
      split
      · next hx =>
        simpa [Sorted] using And.intro (decide_le hx) (And.intro hhead htail)
      · next hx =>
        have hxhead : head ≤ x := decide_not_le hx
        have hins : Sorted (orderedInsert x (.Cons y ys)) := ih htail
        unfold orderedInsert at hins ⊢
        split
        · next hy =>
          simp [hy, Sorted] at hins ⊢
          exact And.intro hxhead hins
        · next hy =>
          simp [hy, Sorted] at hins ⊢
          exact And.intro hhead hins

theorem sort_sorted (xs : IntList) : Sorted (sort xs) := by
  induction xs with
  | Nil =>
    unfold sort
    simp [Sorted]
  | Cons head tail ih =>
    unfold sort
    exact orderedInsert_sorted head (sort tail) ih

theorem length_orderedInsert (x : Int32) (xs : IntList) : length (orderedInsert x xs) = length xs + 1 := by
  induction xs with
  | Nil =>
    unfold orderedInsert
    simp [length]
  | Cons head tail ih =>
    unfold orderedInsert
    split <;> simp [length, ih] <;> ac_rfl

theorem length_sort (xs : IntList) : length (sort xs) = length xs := by
  induction xs with
  | Nil =>
    unfold sort
    simp [length]
  | Cons head tail ih =>
    unfold sort
    simp [length, length_orderedInsert, ih]

open Lean Elab Command in
/-- Reject escape hatches in this file, and require public theorems to talk about generated code. -/
elab "guard_proofs" : command => do
  let env ← getEnv
  -- Axioms the kernel and the standard library are allowed to contribute.
  -- `sorryAx` is absent. `native_decide` adds a fresh axiom, so it is absent too.
  let allowed : Array Name := #[`propext, `Classical.choice, `Quot.sound]
  let mut errors : Array MessageData := #[]
  for (name, info) in env.constants.toList do
    if env.isImportedConst name then continue
    if !info.isTheorem then continue
    -- Equation lemmas for local definitions such as `Sorted.eq_1` are generated by Lean.
    if let .str _ suffix := name then
      if "eq_".isPrefixOf suffix && (suffix.drop 3).isNat then continue
    for ax in (← collectAxioms name) do
      if !allowed.contains ax then
        errors := errors.push m!"{name} depends on axiom {ax}"
    if !isPrivateName name then
      let mentionsGenerated := info.type.getUsedConstants.any fun n =>
        match env.getModuleIdxFor? n with
        | some idx =>
          (`Generated).isPrefixOf env.header.moduleNames[idx]! && (env.find? n).any (·.isDefinition)
        | none => false
      if !mentionsGenerated then
        errors := errors.push m!"{name} does not mention a generated definition"
  unless errors.isEmpty do
    throwError m!"Proof guard failed:\n{MessageData.joinSep errors.toList "\n"}"

guard_proofs
