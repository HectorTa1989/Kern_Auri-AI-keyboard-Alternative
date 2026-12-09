# Redline engine: the contract

One definition, three implementations (Kotlin, Swift, and the Node reference in `scripts/redline-reference.mjs`).
All three must produce identical tokens and hunks for every case in `spec/vectors/redline-*.json`.
The model returns the complete rewritten text; the client computes everything below. Never ask the model for a diff.

## 1. Normalise

Both strings are converted to Unicode NFC before anything else. Offsets are never exchanged between platforms
(UTF-16, UTF-8 and grapheme counts differ), only token indices.

## 2. Tokenise

Split the normalised text into extended grapheme clusters, then group them. Classify each cluster by its **first
scalar**:

| Class | First scalar is | Grouping |
|-------|-----------------|----------|
| `cjk` | Han (U+3400..4DBF, U+4E00..9FFF, U+F900..FAFF, U+20000..2A6DF) or Hiragana/Katakana (U+3040..30FF) | Every cluster is its own token |
| `space` | Unicode White_Space (U+0009..000D, 0020, 0085, 00A0, 1680, 2000..200A, 2028, 2029, 202F, 205F, 3000) | Consecutive `space` clusters merge into one token |
| `word` | General category L*, N* or M* (and not `cjk`) | Consecutive `word` clusters merge into one token |
| `other` | anything else (punctuation, symbols, emoji) | Every cluster is its own token |

**Joiners.** An apostrophe (U+0027), a right single quote (U+2019) or a hyphen-minus (U+002D) is absorbed into
the current `word` token when the previous cluster was part of a `word` token **and** the next cluster is `word`
class. So `don't`, `don’t`, `e-mail` and `co-op-erate` are one token each; `'quoted'` and `well - done` are not.

## 3. Diff

Longest common subsequence over the token lists, compared by exact string equality, computed with the standard
dynamic-programming table `L[i][j]` over suffixes. Backtrack from the start with these rules, in order:

1. If `a[i] == b[j]`: emit `eq`, advance both.
2. Else if `L[i+1][j] >= L[i][j+1]`: emit `del a[i]`, advance `i`. (Ties delete first.)
3. Else emit `ins b[j]`, advance `j`.
4. When one list is exhausted, emit the rest of the other as `del` or `ins`.

Complexity is O(n*m) tokens. Input is capped at 2,000 characters before this runs.

## 4. Hunks

A **run** is a maximal sequence of consecutive `del`/`ins` ops. Two adjacent runs merge into one hunk when the
`eq` segment between them is exactly one token and that token is class `space`; the separator is included in both
`del` and `ins`. A hunk is:

```json
{ "at": 2, "delCount": 1, "del": "teh", "ins": "the" }
```

- `at`: number of original tokens before the first token the hunk removes (or the insertion point).
- `delCount`: number of original tokens the hunk removes (0 for a pure insertion).
- `del`: those original tokens concatenated. `ins`: the replacement text.

## 5. Heavy

`changed` = number of non-`space` tokens among all `del` and `ins` ops (before merging). `total` = non-`space`
tokens in the original plus non-`space` tokens in the revised. The result is **heavy** when both sides have at least
one non-`space` token, at least one side has **four or more** non-`space` tokens, and `changed * 2 > total`. The size floor stops a one-word edit like `hello` to `Hello` counting as a rewrite. The UI shows before and after instead of marks when heavy.

## 6. Apply

`apply(original, hunks, accepted)` walks the original tokens. Where a hunk applies, output `ins` if the hunk's index is
in `accepted`, else `del`. Everything else is copied. Invariants every case must satisfy:

- `apply(original, hunks, all)` equals NFC(revised).
- `apply(original, hunks, none)` equals NFC(original).
- A hunk never overlaps another, and hunks are ordered by `at`.
