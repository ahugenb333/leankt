import Lake
open Lake DSL

package «example» where
  leanOptions := #[⟨`warningAsError, true⟩]

@[default_target]
lean_lib Proofs

lean_lib Generated
