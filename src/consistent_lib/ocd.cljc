;; The "c/ for everything" namespace.
;;
;; consistent-lib.core holds only the fns whose argument order had to change.
;; This namespace is a superset of it: every consistent-lib.core var, plus an
;; alias for each clojure.core fn that already takes its primary collection
;; first, so that with
;;
;;     (:require [consistent-lib.ocd :as c])
;;
;; every sequence/collection call in a pipeline can start with c/, and nobody
;; has to remember which functions needed wrapping.
;;
;; Every var here is the SAME fn object as the one it names (see
;; `consistent-lib.impl/defalias`), so this namespace adds no behavior and no
;; argument-order change beyond what consistent-lib.core already makes.
;;
;; The list is literal, not enumerated by a macro, so that clj-kondo (which
;; does not macroexpand) sees every var. `ocd-test` keeps the wrapper half in
;; step with consistent-lib.core.

(ns consistent-lib.ocd
  "Every collection fn under one alias: `consistent-lib.core`'s coll-first
  wrappers plus aliases for the `clojure.core` fns that were already coll-first.

      (ns my.app
        (:require [consistent-lib.ocd :as c]))

      (-> {:a 1}
          (c/assoc :b 2)
          (c/update :a inc)
          c/vals
          (c/map str))

  A superset of `consistent-lib.core`: use one or the other as the alias, not
  both. The coll-first wrappers are the same vars as in `consistent-lib.core`,
  and each alias is the `clojure.core` fn itself, so behavior and docstrings
  are core's own.

  Not included, because which argument is the primary collection is not clear
  or the fn is not portable or deterministic: `merge-with`, `cons`, `tree-seq`,
  `into-array`, `apply`, `pmap`, `random-sample`, `doall`, `dorun`. Use those
  from `clojure.core`.

  Same caution as `consistent-lib.core`: alias it, do not `:refer :all` it."
  ;; Every name here is also a clojure.core name; none may be referred.
  (:refer-clojure :exclude [drop drop-last drop-while eduction every? filter filterv
                            group-by interpose keep keep-indexed map map-indexed mapcat
                            mapv not-any? not-every? partition partition-all partition-by
                            reduce reduce-kv reductions remove replace run! sequence some
                            sort sort-by split-at split-with take take-last take-nth
                            take-while transduce get get-in find contains? nth select-keys
                            count first second next rest last butlast ffirst fnext nfirst
                            nnext peek pop seq vec set keys vals empty not-empty empty?
                            rseq reverse distinct dedupe flatten frequencies shuffle cycle
                            rand-nth conj assoc assoc-in dissoc disj update update-in
                            subvec concat interleave into zipmap merge])
  ;; defalias is a JVM-side macro (impl.clj); ClojureScript must load it
  ;; with :require-macros.
  (:require [consistent-lib.core])
  #?(:clj  (:require [consistent-lib.impl :refer [defalias]])
     :cljs (:require-macros [consistent-lib.impl :refer [defalias]])))

;; ---------------------------------------------------------------------------
;; consistent-lib.core's coll-first wrappers, re-exported.

(defalias drop consistent-lib.core/drop)
(defalias drop-last consistent-lib.core/drop-last)
(defalias drop-while consistent-lib.core/drop-while)
(defalias eduction consistent-lib.core/eduction)
(defalias every? consistent-lib.core/every?)
(defalias filter consistent-lib.core/filter)
(defalias filterv consistent-lib.core/filterv)
(defalias group-by consistent-lib.core/group-by)
(defalias interpose consistent-lib.core/interpose)
(defalias keep consistent-lib.core/keep)
(defalias keep-indexed consistent-lib.core/keep-indexed)
(defalias map consistent-lib.core/map)
(defalias map-indexed consistent-lib.core/map-indexed)
(defalias mapcat consistent-lib.core/mapcat)
(defalias mapv consistent-lib.core/mapv)
(defalias not-any? consistent-lib.core/not-any?)
(defalias not-every? consistent-lib.core/not-every?)
(defalias partition consistent-lib.core/partition)
(defalias partition-all consistent-lib.core/partition-all)
(defalias partition-by consistent-lib.core/partition-by)
(defalias reduce consistent-lib.core/reduce)
(defalias reduce-kv consistent-lib.core/reduce-kv)
(defalias reductions consistent-lib.core/reductions)
(defalias remove consistent-lib.core/remove)
(defalias replace consistent-lib.core/replace)
(defalias run! consistent-lib.core/run!)
(defalias sequence consistent-lib.core/sequence)
(defalias some consistent-lib.core/some)
(defalias sort consistent-lib.core/sort)
(defalias sort-by consistent-lib.core/sort-by)
(defalias split-at consistent-lib.core/split-at)
(defalias split-with consistent-lib.core/split-with)
(defalias take consistent-lib.core/take)
(defalias take-last consistent-lib.core/take-last)
(defalias take-nth consistent-lib.core/take-nth)
(defalias take-while consistent-lib.core/take-while)
(defalias transduce consistent-lib.core/transduce)

;; ---------------------------------------------------------------------------
;; clojure.core fns that already take their primary collection first: looking things up and taking them apart.

(defalias get clojure.core/get)
(defalias get-in clojure.core/get-in)
(defalias find clojure.core/find)
(defalias contains? clojure.core/contains?)
(defalias nth clojure.core/nth)
(defalias select-keys clojure.core/select-keys)
(defalias count clojure.core/count)
(defalias first clojure.core/first)
(defalias second clojure.core/second)
(defalias next clojure.core/next)
(defalias rest clojure.core/rest)
(defalias last clojure.core/last)
(defalias butlast clojure.core/butlast)
(defalias ffirst clojure.core/ffirst)
(defalias fnext clojure.core/fnext)
(defalias nfirst clojure.core/nfirst)
(defalias nnext clojure.core/nnext)
(defalias peek clojure.core/peek)
(defalias pop clojure.core/pop)

;; ---------------------------------------------------------------------------
;; clojure.core fns that already take their primary collection first: converting and reshaping.

(defalias seq clojure.core/seq)
(defalias vec clojure.core/vec)
(defalias set clojure.core/set)
(defalias keys clojure.core/keys)
(defalias vals clojure.core/vals)
(defalias empty clojure.core/empty)
(defalias not-empty clojure.core/not-empty)
(defalias empty? clojure.core/empty?)
(defalias rseq clojure.core/rseq)
(defalias reverse clojure.core/reverse)
(defalias distinct clojure.core/distinct)
(defalias dedupe clojure.core/dedupe)
(defalias flatten clojure.core/flatten)
(defalias frequencies clojure.core/frequencies)
(defalias shuffle clojure.core/shuffle)
(defalias cycle clojure.core/cycle)
(defalias rand-nth clojure.core/rand-nth)

;; ---------------------------------------------------------------------------
;; clojure.core fns that already take their primary collection first: adding to and removing from.

(defalias conj clojure.core/conj)
(defalias assoc clojure.core/assoc)
(defalias assoc-in clojure.core/assoc-in)
(defalias dissoc clojure.core/dissoc)
(defalias disj clojure.core/disj)
(defalias update clojure.core/update)
(defalias update-in clojure.core/update-in)
(defalias subvec clojure.core/subvec)

;; ---------------------------------------------------------------------------
;; clojure.core fns that already take their primary collection first: combining.

(defalias concat clojure.core/concat)
(defalias interleave clojure.core/interleave)
(defalias into clojure.core/into)
(defalias zipmap clojure.core/zipmap)
(defalias merge clojure.core/merge)
