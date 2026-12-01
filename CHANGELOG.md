# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the project uses
[Semantic Versioning](https://semver.org/).

## [Unreleased]

## [0.1.0] - unreleased

First release, published as `io.github.durantschoon/consistent-lib`.

### Added

- `consistent-lib.core`: 32 collection-first wrappers for `clojure.core` sequence
  functions. Each one behaves exactly like the `clojure.core` function of the same
  name, with the primary collection moved to argument 1:
  - splitting and chunking: `partition`, `partition-all`, `partition-by`,
    `split-at`, `split-with`, `group-by`;
  - taking and dropping: `take`, `drop`, `take-nth`, `take-while`, `drop-while`,
    `take-last`, `drop-last`, `subvec`;
  - transforming: `map`, `map-indexed`, `mapcat`, `filter`, `remove`, `keep`,
    `keep-indexed`, `replace`, `sort-by`, `interpose`;
  - combining: `concat`, `interleave`;
  - reducing: `reduce`, `reduce-kv`;
  - predicates: `some`, `every?`, `not-every?`, `not-any?`.
- Every non-transducer arity of each wrapped function is covered. Multi-collection
  functions take the first collection, then the function, then the other
  collections: `(map coll f c2 c3 & colls)`, `(mapcat coll f & colls)`.
- Each wrapper's docstring is the `clojure.core` docstring plus a note, and its
  `:arglists` show the collection-first order.
- ClojureScript support: `consistent-lib.core` is `.cljc` and delegates to
  `cljs.core` in ClojureScript.
- A clj-kondo config in the jar (`clj-kondo.exports`), with a hook that gives
  consumers arity checking on wrapper calls.

### Not included

- Transducer arities (for example `(map f)`); use `clojure.core` directly for
  transducers. The affected wrappers say so in their docstrings.

[Unreleased]: https://github.com/durantschoon/consistent-lib/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/durantschoon/consistent-lib/releases/tag/v0.1.0
