# Directory-Scoped Imports and Hierarchy Naming

## Problem

Two issues degrade the canvas preview experience:

1. **Import resolution fails for mod files.** Template references like `$C.@DecoratedContainer` don't resolve because `@DecoratedContainer` is defined in `Container.ui`, not `Common.ui`. The game treats importing `Common.ui` as importing the whole `Common/` directory — all sibling `.ui` files' templates become available. Our file-by-file resolver doesn't replicate this.

2. **Hierarchy tree doesn't match source file.** Elements without explicit `#id` show as `_auto_Group_3`, unresolved template references show as `_auto__VariableRefElement_1`, and a synthetic Root wrapper appears that has no game equivalent.

## Design

### Directory-Scoped Imports

When `ImportResolver` successfully resolves a `.ui` file (e.g., `Common.ui` at `Interface/Common.ui`), it also scans the file's parent directory for sibling `.ui` files and parses them into the same import scope. Importing `Common.ui` brings in `Container.ui`, `ActionButton.ui`, `FileSelector.ui`, etc. — all template definitions from sibling files become available under the same alias (e.g., `$C`).

Key behaviors:
- Only immediate siblings are scanned (not subdirectories) to avoid pulling in unrelated UI pages
- Sibling parsing uses the existing `resolveAndParse` with caching, so files parsed as siblings won't be re-parsed if imported directly elsewhere
- Each sibling file's templates and variables are merged into the import scope
- The primary file is parsed first; sibling templates don't override the primary file's definitions

### Hierarchy Naming

Three changes to element display in the hierarchy tree:

1. **No `_auto_` prefix on unnamed elements.** Elements without explicit `#id` show their type name as display text (e.g., "Group" not "_auto_Group_3"). Internally they still need unique IDs for the layout engine's IdentityHashMap and delta tracking — the `_auto_` prefix and counter remain in the internal ID, but the hierarchy tree displays the type name instead.

2. **`_VariableRefElement` shows the reference.** Unresolved template references show their variable reference text (e.g., `$C.@PageOverlay`) instead of the auto-generated ID. If the template IS resolved, it expands into its real type and this node disappears.

3. **Synthetic Root is hidden.** The parser's synthetic Root wrapper (created for multi-element files per official docs: "There can be multiple root elements") is hidden in the hierarchy. Its children display as top-level nodes. The Root still exists internally for layout calculation but the hierarchy tree skips it.

### Testing

**Import resolution tests:**
- Importing a `.ui` file makes sibling `.ui` file templates available in the same scope
- Caching prevents re-parsing sibling files already parsed elsewhere
- Only immediate siblings are scanned, not subdirectories

**Hierarchy naming tests:**
- Unnamed elements display their type name without `_auto_` prefix
- `_VariableRefElement` displays the variable reference text
- Synthetic Root children appear as top-level hierarchy nodes
