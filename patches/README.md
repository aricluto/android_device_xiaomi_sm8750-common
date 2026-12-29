# SM8750 patches

Device patches for the Xiaomi SM8750 Neoteric tree.
Each directory maps to one upstream project via `.project` and contains
`*.patch` against the base commit listed in `bases.tsv`.

Apply after `repo sync`:

```bash
./apply-patches.sh --check   # report state only
./apply-patches.sh           # apply pending patches
```

The script skips patches already present in the working tree
(`git apply --reverse --check`) and refuses to apply when a project's HEAD
differs from its recorded base commit.

Optional feature patches (UI/lyrics/AOD/MiFace customizations, etc.) are
maintained separately.
