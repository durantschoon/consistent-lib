;; Transducer arities: every wrapper whose clojure.core counterpart has a
;; one-argument transducer form has that same form, passed through unchanged.
;;
;; Each `defspec` below builds the transducer through the wrapper and through
;; clojure.core with the same generated argument, applies both to the same
;; generated collection with `into`, and asserts that the two OUTCOMES are
;; equal. An outcome is the fully realized result together with its class, or
;; (when the call throws) the exception's class and message, exactly as
;; equivalence_test defines it. Results are never clamped or massaged.
;;
;; The generators and outcome helper here are this namespace's own; the ones in
;; equivalence_test are private to it.

(ns consistent-lib.transducer-test
  (:require [clojure.test :refer [deftest is testing]]
            [clojure.test.check.clojure-test :refer [defspec]]
            [clojure.test.check.generators :as gen]
            [clojure.test.check.properties :as prop]
            [clojure.walk :as walk]
            [consistent-lib.core :as c]))

;; ---------------------------------------------------------------------------
;; Outcome comparison

(def ^:private num-trials
  "Generated cases per property. Each property must run at least 100 cases."
  200)

#?(:cljs
   (defn- nan->keyword
     "Replaces NaN with a keyword, so two identical NaN outcomes compare equal
     (NaN is not `=` to itself)."
     [x]
     (if (and (number? x) (js/isNaN x)) ::nan x)))

(defn- realize
  "Fully realizes `value`, including lazy seqs nested inside it, so that any
  exception a lazy result would throw is thrown here, inside `outcome`."
  [value]
  (walk/postwalk #?(:clj identity :cljs nan->keyword) value))

(def ^:private class-of
  "The class of a value (JVM) or its constructor (ClojureScript, which has no
  `class`)."
  #?(:clj class :cljs type))

(defn- outcome
  "Calls `thunk` and describes what happened as data: `[:value class realized]`
  on success, `[:threw class message]` on an exception."
  [thunk]
  (try
    (let [value (thunk)]
      [:value (class-of value) (realize value)])
    (catch #?(:clj Exception :cljs :default) e
      [:threw (class-of e) (ex-message e)])))

(defn- equivalent?
  "True if the wrapper call and the clojure.core call (each given as a thunk)
  have the same outcome."
  [wrapper-thunk core-thunk]
  (= (outcome wrapper-thunk) (outcome core-thunk)))

;; ---------------------------------------------------------------------------
;; Named pure fns for the fn pools (named so shrunk failures print readably)

(defn- mod3
  "x mod 3 — a many-to-one key fn."
  [x]
  (mod x 3))

(defn- odd-or-nil
  "x when x is odd, else nil — exercises keep's nil filtering."
  [x]
  (when (odd? x) x))

(defn- when-even-index
  "x when index i is even, else nil — an indexed fn for keep-indexed."
  [i x]
  (when (even? i) x))

;; ---------------------------------------------------------------------------
;; Generators

(def ^:private gen-elem
  "Collection elements: small integers."
  gen/small-integer)

(def ^:private gen-vector
  (gen/vector gen-elem))

(def ^:private gen-coll
  "Sequential inputs of small ints: vectors, lists, lazy seqs, and every
  flavor of empty collection (including nil)."
  (gen/one-of
   [gen-vector
    (gen/fmap #(apply list %) gen-vector)
    (gen/fmap #(map identity %) gen-vector)
    (gen/elements [[] '() nil (lazy-seq nil) #{}])]))

(def ^:private gen-pred
  "Pure predicates over ints (a set is a pred returning the element or nil)."
  (gen/elements [odd? even? pos? neg? zero? #{0 1 2}]))

(def ^:private gen-unary-fn
  "Pure one-argument fns over ints."
  (gen/elements [inc dec - identity str odd? mod3]))

(def ^:private gen-mapcat-fn
  "Pure fns returning a collection (str returns a seqable string)."
  (gen/elements [vector list str]))

(def ^:private gen-keep-fn
  "Pure fns for keep, some returning nil."
  (gen/elements [odd-or-nil #{0 1 2} identity inc odd?]))

(def ^:private gen-indexed-fn
  "Pure fns of (index, item)."
  (gen/elements [+ - vector max when-even-index]))

(def ^:private gen-count
  "A count for take and drop: includes negatives and values past the end."
  (gen/choose -2 30))

(def ^:private gen-positive-count
  "A count for partition-all and take-nth: 1 and up."
  (gen/choose 1 12))

(def ^:private gen-separator
  "A separator for interpose."
  (gen/one-of [gen-elem (gen/return :sep)]))

(def ^:private gen-smap
  "A replace table: a map lookup table, or a vector (index -> replacement)."
  (gen/one-of [(gen/map gen-elem gen-elem) gen-vector]))

;; ---------------------------------------------------------------------------
;; Specs: one per wrapper with a transducer arity, named
;; <wrapper>-transducer-equivalence

(defspec partition-all-transducer-equivalence num-trials
  (prop/for-all [coll gen-coll
                 n gen-positive-count]
                (equivalent? #(into [] (c/partition-all n) coll)
                             #(into [] (clojure.core/partition-all n) coll))))

(defspec partition-by-transducer-equivalence num-trials
  (prop/for-all [coll gen-coll
                 f gen-unary-fn]
                (equivalent? #(into [] (c/partition-by f) coll)
                             #(into [] (clojure.core/partition-by f) coll))))

(defspec take-transducer-equivalence num-trials
  (prop/for-all [coll gen-coll
                 n gen-count]
                (equivalent? #(into [] (c/take n) coll)
                             #(into [] (clojure.core/take n) coll))))

(defspec drop-transducer-equivalence num-trials
  (prop/for-all [coll gen-coll
                 n gen-count]
                (equivalent? #(into [] (c/drop n) coll)
                             #(into [] (clojure.core/drop n) coll))))

(defspec take-nth-transducer-equivalence num-trials
  (prop/for-all [coll gen-coll
                 n gen-positive-count]
                (equivalent? #(into [] (c/take-nth n) coll)
                             #(into [] (clojure.core/take-nth n) coll))))

(defspec take-while-transducer-equivalence num-trials
  (prop/for-all [coll gen-coll
                 pred gen-pred]
                (equivalent? #(into [] (c/take-while pred) coll)
                             #(into [] (clojure.core/take-while pred) coll))))

(defspec drop-while-transducer-equivalence num-trials
  (prop/for-all [coll gen-coll
                 pred gen-pred]
                (equivalent? #(into [] (c/drop-while pred) coll)
                             #(into [] (clojure.core/drop-while pred) coll))))

(defspec interpose-transducer-equivalence num-trials
  (prop/for-all [coll gen-coll
                 separator gen-separator]
                (equivalent? #(into [] (c/interpose separator) coll)
                             #(into [] (clojure.core/interpose separator) coll))))

(defspec remove-transducer-equivalence num-trials
  (prop/for-all [coll gen-coll
                 pred gen-pred]
                (equivalent? #(into [] (c/remove pred) coll)
                             #(into [] (clojure.core/remove pred) coll))))

(defspec map-transducer-equivalence num-trials
  (prop/for-all [coll gen-coll
                 f gen-unary-fn]
                (equivalent? #(into [] (c/map f) coll)
                             #(into [] (clojure.core/map f) coll))))

(defspec filter-transducer-equivalence num-trials
  (prop/for-all [coll gen-coll
                 pred gen-pred]
                (equivalent? #(into [] (c/filter pred) coll)
                             #(into [] (clojure.core/filter pred) coll))))

(defspec mapcat-transducer-equivalence num-trials
  (prop/for-all [coll gen-coll
                 f gen-mapcat-fn]
                (equivalent? #(into [] (c/mapcat f) coll)
                             #(into [] (clojure.core/mapcat f) coll))))

(defspec keep-transducer-equivalence num-trials
  (prop/for-all [coll gen-coll
                 f gen-keep-fn]
                (equivalent? #(into [] (c/keep f) coll)
                             #(into [] (clojure.core/keep f) coll))))

(defspec map-indexed-transducer-equivalence num-trials
  (prop/for-all [coll gen-coll
                 f gen-indexed-fn]
                (equivalent? #(into [] (c/map-indexed f) coll)
                             #(into [] (clojure.core/map-indexed f) coll))))

(defspec keep-indexed-transducer-equivalence num-trials
  (prop/for-all [coll gen-coll
                 f gen-indexed-fn]
                (equivalent? #(into [] (c/keep-indexed f) coll)
                             #(into [] (clojure.core/keep-indexed f) coll))))

(defspec replace-transducer-equivalence num-trials
  (prop/for-all [coll gen-coll
                 smap gen-smap]
                (equivalent? #(into [] (c/replace smap) coll)
                             #(into [] (clojure.core/replace smap) coll))))

;; ---------------------------------------------------------------------------
;; Arity shape

(def ^:private wrappers-with-transducer-arity
  "Wrapper names whose clojure.core counterpart has a one-argument transducer
  arity, which the wrapper therefore has too."
  '#{partition-all partition-by take drop take-nth take-while drop-while
     interpose remove
     map filter mapcat keep map-indexed keep-indexed replace})

(defn- one-element-arglists
  "The one-parameter vectors among `wrapper-var`'s :arglists."
  [wrapper-var]
  (filter #(= 1 (count %)) (:arglists (meta wrapper-var))))

(deftest transducer-arity-shape-test
  (doseq [[wrapper-name wrapper-var] (ns-publics 'consistent-lib.core)]
    (testing (str wrapper-var)
      (let [singles (one-element-arglists wrapper-var)]
        (if (contains? wrappers-with-transducer-arity wrapper-name)
          (do
            (is (= 1 (count singles))
                (str wrapper-var " should have exactly one one-parameter arity"))
            (is (not= '[coll] (first singles))
                (str wrapper-var "'s transducer arity should not take coll")))
          (is (every? #(= '[coll] %) singles)
              (str wrapper-var "'s one-parameter arity should be [coll]")))))))

;; ---------------------------------------------------------------------------
;; The README pipelines

(deftest readme-pipelines-test
  (testing "a transducer pipeline threads coll-first through sequence"
    (is (= '(2 4 6)
           (-> (range 10)
               (c/sequence (comp (c/map inc) (c/filter even?) (c/take 3)))))))
  (testing "a transducer pipeline threads coll-first through transduce"
    (is (= 30
           (-> (range 10)
               (c/transduce (comp (c/map inc) (c/filter even?)) + 0)))))
  (testing "a transducer pipeline threads coll-first through eduction"
    (is (= [2 4 6 8 10]
           (-> (range 10)
               (c/eduction (c/map inc) (c/filter even?))
               vec)))))
