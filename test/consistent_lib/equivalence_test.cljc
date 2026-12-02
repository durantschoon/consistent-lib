;; Generative equivalence tests: the library's whole contract, checked as
;; properties.
;;
;; Every public var of consistent-lib.core promises to be a pure rename of the
;; clojure.core fn of the same name, with argument order as the only
;; difference. Each `defspec` below generates arguments, calls the wrapper with
;; them in coll-first order, calls the clojure.core fn with the same values in
;; core's order, and asserts that the two OUTCOMES are equal. An outcome is the
;; fully realized result together with its class, or (when the call throws) the
;; exception's class and message. Comparing outcomes rather than bare values
;; means a wrapper must also fail exactly the way core fails, e.g.
;; `(c/reduce [] -)` and `(reduce - [])` must both throw the same ArityException.
;;
;; Generators only shape INPUTS (valid sizes, indices, fn pools). Results are
;; never clamped or massaged: if a wrapper mis-permuted an arity, the property
;; is what fails.
;;
;; `spec-per-public-var-test` enumerates `ns-publics` of consistent-lib.core and
;; requires a spec named `<wrapper>-equivalence` for each one, so a new wrapper
;; cannot ship without a property.

(ns consistent-lib.equivalence-test
  (:require [clojure.string :as string]
            [clojure.test :refer [deftest is testing]]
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
     "Replaces NaN with a keyword. On ClojureScript a fn called with too few
     args does not throw: `(reduce - [])` calls `(-)`, which returns NaN. NaN
     is not `=` to itself, so without this two identical NaN outcomes would
     compare unequal. (On the JVM the same call throws ArityException.)"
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

(defn- reverse-compare
  "`compare` with its arguments swapped: a descending comparator."
  [a b]
  (compare b a))

(defn- when-even-index
  "x when index i is even, else nil — an indexed fn for keep-indexed."
  [i x]
  (when (even? i) x))

(defn- sum-kv
  "A reduce-kv fn adding key and value into a numeric accumulator."
  [acc k v]
  (+ acc k v))

(defn- conj-kv
  "A reduce-kv fn collecting [k v] pairs into a vector accumulator."
  [acc k v]
  (conj acc [k v]))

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

(def ^:private gen-variadic-fn
  "Pure fns accepting any number (>= 1) of int arguments."
  (gen/elements [+ - * max min vector list str]))

(def ^:private gen-mapcat-fn
  "Pure variadic fns returning a collection (str returns a seqable string)."
  (gen/elements [vector list str]))

(def ^:private gen-indexed-fn
  "Pure fns of (index, item)."
  (gen/elements [+ - vector max when-even-index]))

(def ^:private gen-reduce-fn
  "Pure two-argument reducing fns; `-`, `max` and `min` throw on an empty
  coll with no init (on the JVM; see `nan->keyword` for ClojureScript), which
  the outcome comparison covers too."
  (gen/elements [+ - * max min vector]))

(def ^:private gen-count
  "A count/index for fns that accept any int: includes negatives and values
  past the end."
  (gen/choose -2 30))

(def ^:private gen-positive-count
  "A count for fns that loop forever on n <= 0 (partition, partition-all,
  take-nth): 1 and up."
  (gen/choose 1 12))

;; ---------------------------------------------------------------------------
;; Specs: one per public var of consistent-lib.core, named <wrapper>-equivalence

(defspec partition-equivalence num-trials
  (prop/for-all [coll gen-coll
                 n gen-positive-count
                 step gen-positive-count
                 pad gen-coll
                 arity (gen/elements [2 3 4])]
                (case arity
                  2 (equivalent? #(c/partition coll n) #(partition n coll))
                  3 (equivalent? #(c/partition coll n step) #(partition n step coll))
                  4 (equivalent? #(c/partition coll n step pad)
                                 #(partition n step pad coll)))))

(defspec partition-all-equivalence num-trials
  (prop/for-all [coll gen-coll
                 n gen-positive-count
                 step gen-positive-count
                 arity (gen/elements [2 3])]
                (case arity
                  2 (equivalent? #(c/partition-all coll n) #(partition-all n coll))
                  3 (equivalent? #(c/partition-all coll n step)
                                 #(partition-all n step coll)))))

(defspec partition-by-equivalence num-trials
  (prop/for-all [coll gen-coll
                 f gen-unary-fn]
                (equivalent? #(c/partition-by coll f) #(partition-by f coll))))

(defspec take-equivalence num-trials
  (prop/for-all [coll gen-coll
                 n gen-count]
                (equivalent? #(c/take coll n) #(take n coll))))

(defspec drop-equivalence num-trials
  (prop/for-all [coll gen-coll
                 n gen-count]
                (equivalent? #(c/drop coll n) #(drop n coll))))

(defspec take-nth-equivalence num-trials
  (prop/for-all [coll gen-coll
                 n gen-positive-count]
                (equivalent? #(c/take-nth coll n) #(take-nth n coll))))

(defspec take-while-equivalence num-trials
  (prop/for-all [coll gen-coll
                 pred gen-pred]
                (equivalent? #(c/take-while coll pred) #(take-while pred coll))))

(defspec drop-while-equivalence num-trials
  (prop/for-all [coll gen-coll
                 pred gen-pred]
                (equivalent? #(c/drop-while coll pred) #(drop-while pred coll))))

(defspec split-at-equivalence num-trials
  (prop/for-all [coll gen-coll
                 idx gen-count]
                (equivalent? #(c/split-at coll idx) #(split-at idx coll))))

(defspec split-with-equivalence num-trials
  (prop/for-all [coll gen-coll
                 pred gen-pred]
                (equivalent? #(c/split-with coll pred) #(split-with pred coll))))

(def ^:private gen-group-by-input
  "A [coll f] pair for group-by: int collections and sets with an int fn, or a
  map with a fn over map entries."
  (gen/one-of
   [(gen/tuple (gen/one-of [gen-coll (gen/set gen-elem)]) gen-unary-fn)
    (gen/tuple (gen/map gen-elem gen-elem)
               (gen/elements [key val first second count]))]))

(defspec group-by-equivalence num-trials
  (prop/for-all [[coll f] gen-group-by-input]
                (equivalent? #(c/group-by coll f) #(group-by f coll))))

(defspec interpose-equivalence num-trials
  (prop/for-all [coll gen-coll
                 separator (gen/one-of [gen-elem (gen/return :sep)])]
                (equivalent? #(c/interpose coll separator) #(interpose separator coll))))

(defspec some-equivalence num-trials
  (prop/for-all [coll gen-coll
                 pred (gen/one-of [gen-pred (gen/return identity)])]
                (equivalent? #(c/some coll pred) #(some pred coll))))

(defspec remove-equivalence num-trials
  (prop/for-all [coll gen-coll
                 pred gen-pred]
                (equivalent? #(c/remove coll pred) #(remove pred coll))))

(defspec reduce-equivalence num-trials
  (prop/for-all [coll gen-coll
                 f gen-reduce-fn
                 init gen-elem
                 arity (gen/elements [2 3])]
                (case arity
                  2 (equivalent? #(c/reduce coll f) #(reduce f coll))
                  3 (equivalent? #(c/reduce coll f init) #(reduce f init coll)))))

(defspec map-equivalence num-trials
  (prop/for-all [coll gen-coll
                 f gen-variadic-fn
                 extras (gen/vector gen-coll 0 4)]
                (let [[c2 c3 c4 c5] extras]
                  (case (count extras)
                    0 (equivalent? #(c/map coll f) #(map f coll))
                    1 (equivalent? #(c/map coll f c2) #(map f coll c2))
                    2 (equivalent? #(c/map coll f c2 c3) #(map f coll c2 c3))
                    3 (equivalent? #(c/map coll f c2 c3 c4) #(map f coll c2 c3 c4))
                    4 (equivalent? #(c/map coll f c2 c3 c4 c5)
                                   #(map f coll c2 c3 c4 c5))))))

(defspec filter-equivalence num-trials
  (prop/for-all [coll gen-coll
                 pred gen-pred]
                (equivalent? #(c/filter coll pred) #(filter pred coll))))

(defspec mapcat-equivalence num-trials
  (prop/for-all [coll gen-coll
                 f gen-mapcat-fn
                 extras (gen/vector gen-coll 0 4)]
                (let [[c2 c3 c4 c5] extras]
                  (case (count extras)
                    0 (equivalent? #(c/mapcat coll f) #(mapcat f coll))
                    1 (equivalent? #(c/mapcat coll f c2) #(mapcat f coll c2))
                    2 (equivalent? #(c/mapcat coll f c2 c3) #(mapcat f coll c2 c3))
                    3 (equivalent? #(c/mapcat coll f c2 c3 c4)
                                   #(mapcat f coll c2 c3 c4))
                    4 (equivalent? #(c/mapcat coll f c2 c3 c4 c5)
                                   #(mapcat f coll c2 c3 c4 c5))))))

(defspec keep-equivalence num-trials
  (prop/for-all [coll gen-coll
                 f (gen/elements [odd-or-nil #{0 1 2} identity inc odd?])]
                (equivalent? #(c/keep coll f) #(keep f coll))))

(defspec map-indexed-equivalence num-trials
  (prop/for-all [coll gen-coll
                 f gen-indexed-fn]
                (equivalent? #(c/map-indexed coll f) #(map-indexed f coll))))

(defspec keep-indexed-equivalence num-trials
  (prop/for-all [coll gen-coll
                 f gen-indexed-fn]
                (equivalent? #(c/keep-indexed coll f) #(keep-indexed f coll))))

(defspec every?-equivalence num-trials
  (prop/for-all [coll gen-coll
                 pred gen-pred]
                (equivalent? #(c/every? coll pred) #(every? pred coll))))

(defspec not-every?-equivalence num-trials
  (prop/for-all [coll gen-coll
                 pred gen-pred]
                (equivalent? #(c/not-every? coll pred) #(not-every? pred coll))))

(defspec not-any?-equivalence num-trials
  (prop/for-all [coll gen-coll
                 pred gen-pred]
                (equivalent? #(c/not-any? coll pred) #(not-any? pred coll))))

(defspec sort-by-equivalence num-trials
  (prop/for-all [coll gen-coll
                 keyfn (gen/elements [identity - str odd? mod3])
                 ;; keyfns whose keys are numbers, so every comparator applies
                 numeric-keyfn (gen/elements [identity - inc mod3])
                 comparator (gen/elements [compare < > reverse-compare])
                 arity (gen/elements [2 3])]
                (case arity
                  2 (equivalent? #(c/sort-by coll keyfn) #(sort-by keyfn coll))
                  3 (equivalent? #(c/sort-by coll numeric-keyfn comparator)
                                 #(sort-by numeric-keyfn comparator coll)))))

(defspec take-last-equivalence num-trials
  (prop/for-all [coll gen-coll
                 n gen-count]
                (equivalent? #(c/take-last coll n) #(take-last n coll))))

(defspec drop-last-equivalence num-trials
  (prop/for-all [coll gen-coll
                 n gen-count
                 arity (gen/elements [1 2])]
                (case arity
                  1 (equivalent? #(c/drop-last coll) #(drop-last coll))
                  2 (equivalent? #(c/drop-last coll n) #(drop-last n coll)))))

(defspec replace-equivalence num-trials
  (prop/for-all [coll gen-coll
                 ;; a map lookup table, or a vector (index -> replacement)
                 smap (gen/one-of [(gen/map gen-elem gen-elem) gen-vector])]
                (equivalent? #(c/replace coll smap) #(replace smap coll))))

(def ^:private gen-reduce-kv-input
  "A [coll f init] triple: an associative coll (map, vector, or nil) and a
  reduce-kv fn with an init of the matching accumulator type."
  (gen/let [coll (gen/one-of [(gen/map gen-elem gen-elem)
                              gen-vector
                              (gen/elements [nil {} []])])
            [f init] (gen/one-of [(gen/fmap #(vector sum-kv %) gen-elem)
                                  (gen/return [conj-kv []])])]
    [coll f init]))

(defspec reduce-kv-equivalence num-trials
  (prop/for-all [[coll f init] gen-reduce-kv-input]
                (equivalent? #(c/reduce-kv coll f init) #(reduce-kv f init coll))))

;; mapv, filterv, sort, reductions, run!

(defspec mapv-equivalence num-trials
  (prop/for-all [coll gen-coll
                 f gen-variadic-fn
                 extras (gen/vector gen-coll 0 4)]
                (let [[c2 c3 c4 c5] extras]
                  (case (count extras)
                    0 (equivalent? #(c/mapv coll f) #(mapv f coll))
                    1 (equivalent? #(c/mapv coll f c2) #(mapv f coll c2))
                    2 (equivalent? #(c/mapv coll f c2 c3) #(mapv f coll c2 c3))
                    3 (equivalent? #(c/mapv coll f c2 c3 c4) #(mapv f coll c2 c3 c4))
                    4 (equivalent? #(c/mapv coll f c2 c3 c4 c5)
                                   #(mapv f coll c2 c3 c4 c5))))))

(defspec filterv-equivalence num-trials
  (prop/for-all [coll gen-coll
                 pred gen-pred]
                (equivalent? #(c/filterv coll pred) #(filterv pred coll))))

(defspec sort-equivalence num-trials
  (prop/for-all [coll gen-coll
                 comparator (gen/elements [< > compare reverse-compare])
                 arity (gen/elements [1 2])]
                (case arity
                  1 (equivalent? #(c/sort coll) #(sort coll))
                  2 (equivalent? #(c/sort coll comparator) #(sort comparator coll)))))

(defspec reductions-equivalence num-trials
  (prop/for-all [coll gen-coll
                 f gen-reduce-fn
                 init gen-elem
                 arity (gen/elements [2 3])]
                (case arity
                  2 (equivalent? #(c/reductions coll f) #(reductions f coll))
                  3 (equivalent? #(c/reductions coll f init)
                                 #(reductions f init coll)))))

(defn- run!-outcome
  "Calls `call-with-proc` with a recording proc and returns the outcome of that
  call together with the sequence of side-effect calls the proc saw, recorded
  in a fresh atom. The proc records `(f x)` for each element x and, when
  `stop-on-zero?`, returns a `reduced` on a zero element (run! honors it)."
  [call-with-proc f stop-on-zero?]
  (let [calls (atom [])
        proc (fn [x]
               (swap! calls conj (f x))
               (when (and stop-on-zero? (zero? x))
                 (reduced :stop)))
        result (outcome #(call-with-proc proc))]
    [result @calls]))

(defspec run!-equivalence num-trials
  (prop/for-all [coll gen-coll
                 f gen-unary-fn
                 stop-on-zero? gen/boolean]
                (= (run!-outcome #(c/run! coll %) f stop-on-zero?)
                   (run!-outcome #(run! % coll) f stop-on-zero?))))

;; sequence, transduce

(def ^:private xf-inc
  "A mapping transducer."
  (map inc))

(def ^:private xf-odd
  "A filtering transducer."
  (filter odd?))

(def ^:private xf-take-3
  "A stateful transducer that terminates early."
  (take 3))

(def ^:private xf-dedupe
  "A stateful transducer without early termination."
  (dedupe))

(def ^:private xf-pipeline
  "A composed transducer: map, filter, then take."
  (comp (map inc) (filter even?) (take 3)))

(def ^:private xf-vector
  "A mapping transducer that accepts several inputs per step, for the
  multi-collection arity of sequence."
  (map vector))

(def ^:private xf-plus
  "A mapping transducer that accepts several inputs per step."
  (map +))

(def ^:private gen-xform
  "Transducers drawn from a fixed pool of named ones."
  (gen/elements [xf-inc xf-odd xf-take-3 xf-dedupe xf-pipeline
                 xf-vector xf-plus]))

(def ^:private gen-transduce-fn
  "Reducing fns with a 0-arity (init), 1-arity (completion) and 2-arity
  (step), so transduce can call all three."
  (gen/elements [+ * conj vector str]))

(defspec sequence-equivalence num-trials
  (prop/for-all [coll gen-coll
                 xform gen-xform
                 extras (gen/vector gen-coll 1 3)
                 arity (gen/elements [1 2 3])]
                (case arity
                  1 (equivalent? #(c/sequence coll) #(sequence coll))
                  2 (equivalent? #(c/sequence coll xform) #(sequence xform coll))
                  3 (equivalent? #(apply c/sequence coll xform extras)
                                 #(apply sequence xform coll extras)))))

(defspec transduce-equivalence num-trials
  (prop/for-all [coll gen-coll
                 xform gen-xform
                 f gen-transduce-fn
                 init (gen/one-of [gen-elem (gen/return [])])
                 arity (gen/elements [3 4])]
                (case arity
                  3 (equivalent? #(c/transduce coll xform f) #(transduce xform f coll))
                  4 (equivalent? #(c/transduce coll xform f init)
                                 #(transduce xform f init coll)))))

(defn- eduction-outcome
  "Calls `thunk`, which returns an eduction, and describes what happened as
  `[:value class realized]`, where `class` is the eduction's own class and
  `realized` its `vec`, or as the generic exception outcome when the call or
  the realization throws. Two eductions are never `=`, even over the same
  input and transducers, so the generic `outcome` cannot compare them."
  [thunk]
  (let [result (outcome #(let [ed (thunk)] [(class-of ed) (vec ed)]))]
    (if (= :value (first result))
      (into [:value] (nth result 2))
      result)))

(defspec eduction-equivalence num-trials
  (prop/for-all [coll gen-coll
                 xforms (gen/vector gen-xform 0 3)]
                (= (eduction-outcome #(apply c/eduction coll xforms))
                   (eduction-outcome #(apply eduction (concat xforms [coll]))))))

;; ---------------------------------------------------------------------------
;; Completeness: a property for every public var, and nothing else

(def ^:private spec-suffix "-equivalence")

(defn- spec-targets
  "The wrapper names covered by a `<wrapper>-equivalence` defspec in this ns."
  []
  (->> (ns-publics 'consistent-lib.equivalence-test)
       (keep (fn [[sym spec-var]]
               (let [spec-name (name sym)]
                 (when (and (:test (meta spec-var))
                            (string/ends-with? spec-name spec-suffix))
                   (symbol (subs spec-name 0 (- (count spec-name)
                                                (count spec-suffix))))))))
       set))

(deftest spec-per-public-var-test
  (let [public-names (set (keys (ns-publics 'consistent-lib.core)))
        targets (spec-targets)]
    (testing "every public var of consistent-lib.core has an equivalence spec"
      (is (= public-names targets)))
    (testing "spec count equals public-var count"
      (is (= (count public-names) (count targets))))))
