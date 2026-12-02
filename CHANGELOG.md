# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the project uses
[Semantic Versioning](https://semver.org/).

## [Unreleased]

## [0.1.0] - unreleased

First release, published as `io.github.durantschoon/consistent-lib`.

### Added

- `consistent-lib.core`: 34 collection-first wrappers for `clojure.core` sequence
  functions. Each one behaves exactly like the `clojure.core` function of the same
  name, with the primary collection moved to argument 1 (any further collections
  stay after the function, in core's order):
  - splitting and chunking: `partition`, `partition-all`, `partition-by`,
    `split-at`, `split-with`, `group-by`;
  - taking and dropping: `take`, `drop`, `take-nth`, `take-while`, `drop-while`,
    `take-last`, `drop-last`;
  - transforming: `map`, `mapv`, `map-indexed`, `mapcat`, `filter`, `filterv`,
    `remove`, `keep`, `keep-indexed`, `replace`, `sort`, `sort-by`, `interpose`;
  - reducing: `reduce`, `reductions`, `reduce-kv`, `run!`;
  - predicates: `some`, `every?`, `not-every?`, `not-any?`.
- A function is wrapped only when `clojure.core` does not already take its
  primary collection first, so `concat`, `interleave` and `subvec` are not
  wrapped.
- Every non-transducer arity of each wrapped function is covered. Multi-collection
  functions take the first collection, then the function, then the other
  collections: `(map coll f c2 c3 & colls)`, `(mapcat coll f & colls)`.
- Each wrapper's docstring opens with a consistent-lib note and then gives the
  `clojure.core` docstring verbatim; its `:arglists` show the collection-first
  order.
- ClojureScript support: `consistent-lib.core` is `.cljc` and delegates to
  `cljs.core` in ClojureScript.
- A clj-kondo config in the jar
  (`clj-kondo.exports/io.github.durantschoon/consistent-lib`), with a hook that
  gives consumers arity checking on wrapper calls.
- Requires Clojure 1.10.3 or later. The pom's Clojure dependency is 1.10.3, the
  lowest version the test suite passes on; CI runs the JVM tests on both 1.10.3
  and 1.12.3.
- Loading the library never checks the wrapped functions' arities against the
  Clojure version in use, so a newer Clojure that adds an arity to a wrapped
  function cannot stop a consumer's build; that check runs only in this repo's
  own tests.

### Not included

- Transducer arities (for example `(map f)`); use `clojure.core` directly for
  transducers. The affected wrappers say so in their docstrings.

[Unreleased]: https://github.com/durantschoon/consistent-lib/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/durantschoon/consistent-lib/releases/tag/v0.1.0
