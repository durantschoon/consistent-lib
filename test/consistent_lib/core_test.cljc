(ns consistent-lib.core-test
  (:require [clojure.string :as string]
            [clojure.test :refer [deftest is testing]]
            [consistent-lib.core :as c]
            #?(:clj [consistent-lib.impl :as impl])))

(deftest partition-test
  (testing "basic partitioning"
    (is (= '((1 2) (3 4)) (c/partition [1 2 3 4] 2)))
    (is (= '((1 2 3) (4 5 6)) (c/partition [1 2 3 4 5 6] 3)))
    (is (= '() (c/partition [] 2))))
  (testing "partitioning with remainder"
    (is (= '((1 2) (3 4)) (c/partition [1 2 3 4 5] 2)))))

(deftest partition-all-test
  (testing "partition-all with complete groups"
    (is (= '((1 2) (3 4)) (c/partition-all [1 2 3 4] 2))))
  (testing "partition-all with incomplete final group"
    (is (= '((1 2) (3 4) (5)) (c/partition-all [1 2 3 4 5] 2)))))

(deftest partition-by-test
  (testing "partition by odd/even"
    (is (= '((1) (2) (3) (4)) (c/partition-by [1 2 3 4] odd?))))
  (testing "partition by identity"
    (is (= '((1 1) (2) (1) (2 2)) (c/partition-by [1 1 2 1 2 2] identity)))))

(deftest take-test
  (testing "taking elements"
    (is (= [1 2] (c/take [1 2 3 4] 2)))
    (is (= [] (c/take [1 2 3] 0)))
    (is (= [1 2 3] (c/take [1 2 3] 5)))))

(deftest drop-test
  (testing "dropping elements"
    (is (= [3 4] (c/drop [1 2 3 4] 2)))
    (is (= [1 2 3] (c/drop [1 2 3] 0)))
    (is (= [] (c/drop [1 2 3] 5)))))

(deftest take-nth-test
  (testing "taking every nth element"
    (is (= [1 3 5] (c/take-nth [1 2 3 4 5 6] 2)))
    (is (= [1] (c/take-nth [1] 2)))
    (is (= [1 4] (c/take-nth [1 2 3 4 5] 3)))))

(deftest take-while-test
  (testing "taking while predicate is true"
    (is (= [1 2] (c/take-while [1 2 3 4] #(< % 3))))
    (is (= [] (c/take-while [1 2 3] neg?)))
    (is (= [2 4 6] (c/take-while [2 4 6 7 8] even?)))))

(deftest drop-while-test
  (testing "dropping while predicate is true"
    (is (= [3 4] (c/drop-while [1 2 3 4] #(< % 3))))
    (is (= [1 2 3] (c/drop-while [1 2 3] neg?)))
    (is (= [7 8] (c/drop-while [2 4 6 7 8] even?)))))

(deftest split-at-test
  (testing "splitting at index"
    (is (= [[1 2] [3 4]] (c/split-at [1 2 3 4] 2)))
    (is (= [[] [1 2 3]] (c/split-at [1 2 3] 0)))
    (is (= [[1 2 3] []] (c/split-at [1 2 3] 5)))))

;; ---------------------------------------------------------------------------
;; Every non-transducer clojure.core arity is wrapped. Each assertion
;; compares the wrapper against the equivalent direct clojure.core call.

(deftest partition-step-arity-test
  (testing "partition [coll n step] matches clojure.core/partition [n step coll]"
    (is (= (clojure.core/partition 2 1 [1 2 3 4 5])
           (c/partition [1 2 3 4 5] 2 1)))
    (is (= (clojure.core/partition 3 2 (range 10))
           (c/partition (range 10) 3 2)))
    (is (= (clojure.core/partition 2 1 [])
           (c/partition [] 2 1)))))

(deftest partition-step-pad-arity-test
  (testing "partition [coll n step pad] matches clojure.core/partition [n step pad coll]"
    (is (= (clojure.core/partition 3 3 [:a] [1 2 3 4 5])
           (c/partition [1 2 3 4 5] 3 3 [:a])))
    (is (= (clojure.core/partition 4 4 [:x :y :z] (range 6))
           (c/partition (range 6) 4 4 [:x :y :z])))
    (is (= (clojure.core/partition 3 3 nil [1 2 3 4])
           (c/partition [1 2 3 4] 3 3 nil)))))

(deftest partition-all-step-arity-test
  (testing "partition-all [coll n step] matches clojure.core/partition-all [n step coll]"
    (is (= (clojure.core/partition-all 2 3 [1 2 3 4 5 6 7])
           (c/partition-all [1 2 3 4 5 6 7] 2 3)))
    (is (= (clojure.core/partition-all 3 1 [1 2 3 4])
           (c/partition-all [1 2 3 4] 3 1)))))

;; ---------------------------------------------------------------------------
;; Transducer policy: wrappers whose core fn has a transducer arity
;; say so in one docstring sentence; no other wrapper carries it.

(def ^:private wrappers-omitting-transducer-arity
  "Wrapper names whose clojure.core counterpart has a (1-arg) transducer arity."
  '#{partition-all partition-by take drop take-nth take-while drop-while
     interpose remove
     map filter mapcat keep map-indexed keep-indexed replace})

(defn- transducer-sentence
  "The policy sentence expected in a wrapper docstring for `wrapper-name`."
  [wrapper-name]
  (str "Transducer arity not provided; use clojure.core/" wrapper-name
       " directly."))

(deftest transducer-policy-docstring-test
  (doseq [[wrapper-name wrapper-var] (ns-publics 'consistent-lib.core)]
    (testing (str wrapper-var)
      (let [docstring (:doc (meta wrapper-var))
            mentions? (string/includes?
                       docstring (transducer-sentence wrapper-name))]
        (if (contains? wrappers-omitting-transducer-arity wrapper-name)
          (is mentions? (str wrapper-var " lacks the transducer sentence"))
          (is (not mentions?)
              (str wrapper-var " wrongly claims a transducer arity")))))))

(defn- core-doc-lead-in
  "The lead-in expected before core's verbatim docstring in a wrapper that
  omits a transducer arity."
  [wrapper-name]
  (str "clojure.core/" wrapper-name "'s own docstring follows; any transducer"
       " arity it describes is not provided here."))

(deftest transducer-lead-in-docstring-test
  (testing "only wrappers omitting a transducer arity introduce core's text with the lead-in"
    (doseq [[wrapper-name wrapper-var] (ns-publics 'consistent-lib.core)]
      (testing (str wrapper-var)
        (let [docstring (:doc (meta wrapper-var))
              lead-in? (string/includes? docstring (core-doc-lead-in wrapper-name))
              any-lead-in? (string/includes? docstring "'s own docstring follows")]
          (if (contains? wrappers-omitting-transducer-arity wrapper-name)
            (is lead-in? (str wrapper-var " lacks the core-doc lead-in"))
            (is (not any-lead-in?)
                (str wrapper-var " wrongly carries a core-doc lead-in"))))))))

(deftest notes-precede-core-text-test
  (testing "every wrapper docstring opens with the consistent-lib note"
    (doseq [[wrapper-name wrapper-var] (ns-publics 'consistent-lib.core)]
      (is (string/starts-with?
           (:doc (meta wrapper-var))
           (str "consistent-lib: coll-first wrapper for clojure.core/"
                wrapper-name " "))
          (str wrapper-var " does not open with the consistent-lib note")))))

(deftest transducer-tag-not-leaked-to-var-test
  (testing "the :omit-transducer-arity tag is consumed by defwrapper"
    (is (not-any? #(:omit-transducer-arity (meta %))
                  (vals (ns-publics 'consistent-lib.core))))))

;; The defwrapper expansion checks below are JVM-only: defwrapper is a JVM-side
;; macro, and ClojureScript's macroexpand-1 runs at compile time on a literal
;; form, so a deliberately failing expansion would break the cljs build.

#?(:clj
   (defn- expansion-error-message
     "Macroexpands `form` once and returns the message of the innermost cause of
  the exception it throws, or nil if it expands cleanly."
     [form]
     (try
       (when-not (macroexpand-1 form)
         "expanded to nil")
       (catch Exception e
         (ex-message (last (take-while some? (iterate ex-cause e))))))))

;; The arity-coverage check runs only while consistent-lib.impl/*check-arities*
;; is true. The :test alias turns it on via a system property; the
;; tests below bind it explicitly so they do not depend on how the suite was
;; launched.

#?(:clj
   (deftest defwrapper-arity-coverage-check-test
     (binding [impl/*check-arities* true]
       (testing "control: a correctly declared wrapper expands cleanly"
         (is (nil? (expansion-error-message
                    '(consistent-lib.impl/defwrapper ^:omit-transducer-arity take
                       [[coll n] [n coll]])))))
       (testing "a wrapper that drops a non-transducer core arity fails to expand"
         (is (string/includes?
              (str (expansion-error-message
                    '(consistent-lib.impl/defwrapper partition
                       [[coll n] [n coll]])))
              "must cover every clojure.core/partition arity")))
       (testing "claiming a transducer arity the core fn lacks fails to expand"
         (is (string/includes?
              (str (expansion-error-message
                    '(consistent-lib.impl/defwrapper ^:omit-transducer-arity some
                       [[coll pred] [pred coll]])))
              "except exactly one transducer arity")))
       (testing "omitting the transducer arity without declaring it fails to expand"
         (is (string/includes?
              (str (expansion-error-message
                    '(consistent-lib.impl/defwrapper take
                       [[coll n] [n coll]])))
              "must cover every clojure.core/take arity"))))))

#?(:clj
   (deftest defwrapper-arity-check-off-test
     (binding [impl/*check-arities* false]
       (testing "with the check off, a spec that drops a core arity expands (consumer-safe)"
         (is (nil? (expansion-error-message
                    '(consistent-lib.impl/defwrapper partition
                       [[coll n] [n coll]]))))
         (is (nil? (expansion-error-message
                    '(consistent-lib.impl/defwrapper take
                       [[coll n] [n coll]])))))
       (testing "with the check off, a non-permutation spec still fails to expand"
         (is (string/includes?
              (str (expansion-error-message
                    '(consistent-lib.impl/defwrapper ^:omit-transducer-arity take
                       [[coll n] [n n]])))
              "must be a permutation of the parameters"))))))

#?(:clj
   (deftest defwrapper-permutation-check-always-on-test
     (doseq [check? [true false]]
       (binding [impl/*check-arities* check?]
         (testing (str "a non-permutation spec fails to expand, *check-arities* " check?)
           (is (string/includes?
                (str (expansion-error-message
                      '(consistent-lib.impl/defwrapper ^:omit-transducer-arity take
                         [[coll n] [n]])))
                "must be a permutation of the parameters")))))))

;; The permutation check compares multisets, not sets, so a spec that
;; passes an argument twice, or declares a parameter twice, fails to expand.

#?(:clj
   (deftest defwrapper-duplicated-arguments-rejected-test
     (doseq [check? [true false]]
       (binding [impl/*check-arities* check?]
         (testing (str "a delegation that passes a fixed param twice fails to expand, *check-arities* " check?)
           (is (string/includes?
                (str (expansion-error-message
                      '(consistent-lib.impl/defwrapper ^:omit-transducer-arity take
                         [[coll n] [n coll coll]])))
                "must be a permutation of the parameters")))
         (testing (str "a delegation that passes a rest param twice fails to expand, *check-arities* " check?)
           (is (string/includes?
                (str (expansion-error-message
                      '(consistent-lib.impl/defwrapper ^:omit-transducer-arity mapcat
                         [[coll f & colls] [f coll colls colls]])))
                "must be a permutation of the parameters")))
         (testing (str "a param vector that declares a param twice fails to expand, *check-arities* " check?)
           (is (string/includes?
                (str (expansion-error-message
                      '(consistent-lib.impl/defwrapper ^:omit-transducer-arity take
                         [[coll coll] [coll coll]])))
                "must be a permutation of the parameters")))
         (testing (str "valid specs, including a variadic one, still expand, *check-arities* " check?)
           (is (nil? (expansion-error-message
                      '(consistent-lib.impl/defwrapper ^:omit-transducer-arity take
                         [[coll n] [n coll]]))))
           (is (nil? (expansion-error-message
                      '(consistent-lib.impl/defwrapper partition
                         [[coll n] [n coll]]
                         [[coll n step] [n step coll]]
                         [[coll n step pad] [n step pad coll]]))))
           (is (nil? (expansion-error-message
                      '(consistent-lib.impl/defwrapper ^:omit-transducer-arity mapcat
                         [[coll f & colls] [f coll colls]])))))))))

#?(:clj
   (deftest defwrapper-identity-only-rejected-test
     (doseq [check? [true false]]
       (binding [impl/*check-arities* check?]
         (testing (str "an identity-only spec fails to expand, *check-arities* " check?)
           (is (string/includes?
                (str (expansion-error-message
                      '(consistent-lib.impl/defwrapper some
                         [[pred coll] [pred coll]])))
                (str "defwrapper some: every arity passes its arguments in the"
                     " declared order; a wrapper is only for fns whose"
                     " clojure.core counterpart does not take the primary"
                     " collection first"))))
         (testing (str "a variadic identity-only spec (& zs vs zs) fails to expand, *check-arities* " check?)
           (is (string/includes?
                (str (expansion-error-message
                      '(consistent-lib.impl/defwrapper concat
                         [[] []]
                         [[x] [x]]
                         [[x y] [x y]]
                         [[x y & zs] [x y zs]])))
                "a wrapper is only for fns whose clojure.core counterpart")))
         (testing (str "a mixed spec (identity [coll] plus a reordering arity) expands, *check-arities* " check?)
           (is (nil? (expansion-error-message
                      '(consistent-lib.impl/defwrapper sort
                         [[coll] [coll]]
                         [[coll comp] [comp coll]]))))
           (is (nil? (expansion-error-message
                      '(consistent-lib.impl/defwrapper drop-last
                         [[coll] [coll]]
                         [[coll n] [n coll]])))))))))

;; ---------------------------------------------------------------------------
;; Variadic extension rule: a variadic core arity with n fixed params is
;; covered by a variadic wrapper arity with n+1 fixed params, provided core also
;; has a fixed n-param arity that is covered or is the declared transducer
;; arity. Nothing broader.

#?(:clj
   (deftest defwrapper-variadic-extension-coverage-test
     (binding [impl/*check-arities* true]
       (testing "accepts the mapcat shape: core ([f] [f & colls]), wrapper [coll f & colls]"
         (is (nil? (expansion-error-message
                    '(consistent-lib.impl/defwrapper ^:omit-transducer-arity mapcat
                       [[coll f & colls] [f coll colls]])))))
       ;; The [x y] arity reorders ([y x]) so that this spec is not
       ;; identity-only, which defwrapper now always rejects. Coverage is unchanged.
       (testing "accepts when the fixed n-param sibling is covered rather than omitted"
         (is (nil? (expansion-error-message
                    '(consistent-lib.impl/defwrapper max
                       [[x] [x]]
                       [[x y] [y x]]
                       [[x y z & more] [x y z more]])))))
       (testing "rejects when the fixed n-param sibling is neither covered nor omitted"
         (is (string/includes?
              (str (expansion-error-message
                    '(consistent-lib.impl/defwrapper max
                       [[x] [x]]
                       [[x y z & more] [x y z more]])))
              "must cover every clojure.core/max arity")))
       (testing "the mapcat shape without the transducer declaration is rejected"
         (is (string/includes?
              (str (expansion-error-message
                    '(consistent-lib.impl/defwrapper mapcat
                       [[coll f & colls] [f coll colls]])))
              "must cover every clojure.core/mapcat arity")))
       (testing "only n+1 fixed params qualify, not n+2"
         (is (string/includes?
              (str (expansion-error-message
                    '(consistent-lib.impl/defwrapper ^:omit-transducer-arity mapcat
                       [[coll f c2 & colls] [f coll c2 colls]])))
              "except exactly one transducer arity")))
       (testing "still rejects a wrapper that drops a fixed core arity"
         (is (string/includes?
              (str (expansion-error-message
                    '(consistent-lib.impl/defwrapper ^:omit-transducer-arity map
                       [[coll f c2 & colls] [f coll c2 colls]])))
              "except exactly one transducer arity"))))))

;; ---------------------------------------------------------------------------
;; Coll-first wrappers for fn-first core fns. Each assertion compares
;; the wrapper against the equivalent direct clojure.core call.

(deftest map-test
  (testing "basic: one collection"
    (is (= (clojure.core/map inc [1 2 3]) (c/map [1 2 3] inc))))
  (testing "empty collection"
    (is (= (clojure.core/map inc []) (c/map [] inc))))
  (testing "multi-coll: first coll first, fn second, remaining colls after"
    (is (= (clojure.core/map + [1 2] [10 20])
           (c/map [1 2] + [10 20])))
    (is (= (clojure.core/map vector [1 2 3] [:a :b] ["x" "y" "z"])
           (c/map [1 2 3] vector [:a :b] ["x" "y" "z"])))
    (is (= (clojure.core/map + [1 2] [10 20] [100 200] [1000 2000] [5 5])
           (c/map [1 2] + [10 20] [100 200] [1000 2000] [5 5])))))

(deftest filter-test
  (testing "basic"
    (is (= (clojure.core/filter even? [1 2 3 4]) (c/filter [1 2 3 4] even?))))
  (testing "empty collection"
    (is (= (clojure.core/filter even? []) (c/filter [] even?)))))

(deftest mapcat-test
  (testing "basic: one collection"
    (is (= (clojure.core/mapcat reverse [[1 2] [3 4]])
           (c/mapcat [[1 2] [3 4]] reverse))))
  (testing "empty collection"
    (is (= (clojure.core/mapcat reverse []) (c/mapcat [] reverse))))
  (testing "multi-coll: first coll first, fn second, remaining colls after"
    (is (= (clojure.core/mapcat list [1 2] [:a :b])
           (c/mapcat [1 2] list [:a :b])))
    (is (= (clojure.core/mapcat vector [1 2] [:a :b] ["x" "y"])
           (c/mapcat [1 2] vector [:a :b] ["x" "y"])))))

(deftest keep-test
  (testing "basic"
    (is (= (clojure.core/keep {:a 1 :c 3} [:a :b :c])
           (c/keep [:a :b :c] {:a 1 :c 3}))))
  (testing "empty collection"
    (is (= (clojure.core/keep identity []) (c/keep [] identity)))))

(deftest map-indexed-test
  (testing "basic"
    (is (= (clojure.core/map-indexed vector [:a :b :c])
           (c/map-indexed [:a :b :c] vector))))
  (testing "empty collection"
    (is (= (clojure.core/map-indexed vector []) (c/map-indexed [] vector)))))

(deftest keep-indexed-test
  (testing "basic"
    (let [f (fn [i x] (when (odd? i) x))]
      (is (= (clojure.core/keep-indexed f [:a :b :c :d])
             (c/keep-indexed [:a :b :c :d] f)))))
  (testing "empty collection"
    (is (= (clojure.core/keep-indexed vector []) (c/keep-indexed [] vector)))))

(deftest every?-test
  (testing "basic"
    (is (= (clojure.core/every? even? [2 4]) (c/every? [2 4] even?)))
    (is (= (clojure.core/every? even? [2 3]) (c/every? [2 3] even?))))
  (testing "empty collection"
    (is (= (clojure.core/every? even? []) (c/every? [] even?)))))

(deftest not-every?-test
  (testing "basic"
    (is (= (clojure.core/not-every? even? [2 4]) (c/not-every? [2 4] even?)))
    (is (= (clojure.core/not-every? even? [2 3]) (c/not-every? [2 3] even?))))
  (testing "empty collection"
    (is (= (clojure.core/not-every? even? []) (c/not-every? [] even?)))))

(deftest not-any?-test
  (testing "basic"
    (is (= (clojure.core/not-any? odd? [2 4]) (c/not-any? [2 4] odd?)))
    (is (= (clojure.core/not-any? odd? [2 3]) (c/not-any? [2 3] odd?))))
  (testing "empty collection"
    (is (= (clojure.core/not-any? odd? []) (c/not-any? [] odd?)))))

(deftest sort-by-test
  (testing "basic: keyfn only"
    (is (= (clojure.core/sort-by count ["ccc" "a" "bb"])
           (c/sort-by ["ccc" "a" "bb"] count))))
  (testing "keyfn and comparator"
    (is (= (clojure.core/sort-by count > ["ccc" "a" "bb"])
           (c/sort-by ["ccc" "a" "bb"] count >))))
  (testing "empty collection"
    (is (= (clojure.core/sort-by count []) (c/sort-by [] count)))
    (is (= (clojure.core/sort-by count > []) (c/sort-by [] count >)))))

(deftest take-last-test
  (testing "basic"
    (is (= (clojure.core/take-last 2 [1 2 3 4]) (c/take-last [1 2 3 4] 2)))
    (is (= (clojure.core/take-last 5 [1 2]) (c/take-last [1 2] 5))))
  (testing "empty collection"
    (is (= (clojure.core/take-last 2 []) (c/take-last [] 2)))))

(deftest drop-last-test
  (testing "basic: default n"
    (is (= (clojure.core/drop-last [1 2 3 4]) (c/drop-last [1 2 3 4]))))
  (testing "basic: explicit n"
    (is (= (clojure.core/drop-last 2 [1 2 3 4]) (c/drop-last [1 2 3 4] 2))))
  (testing "empty collection"
    (is (= (clojure.core/drop-last []) (c/drop-last [])))
    (is (= (clojure.core/drop-last 2 []) (c/drop-last [] 2)))))

(deftest replace-test
  (testing "basic: coll is primary, smap is the lookup table"
    (is (= (clojure.core/replace {:a 1 :b 2} [:a :b :c])
           (c/replace [:a :b :c] {:a 1 :b 2})))
    (is (= (clojure.core/replace [:zero :one :two] [0 2 5])
           (c/replace [0 2 5] [:zero :one :two]))))
  (testing "empty collection"
    (is (= (clojure.core/replace {:a 1} []) (c/replace [] {:a 1})))))

;; ---------------------------------------------------------------------------
;; The one cljs-vs-JVM divergence found while porting. ClojureScript
;; does not check arity on fn calls, so (reduce f []) with an f that has no
;; 0-arity does not throw: `-` returns NaN, `max` returns nil. In each case the
;; wrapper does exactly what its own platform's core does.

(deftest reduce-empty-coll-no-init-platform-divergence-test
  (testing "(c/reduce [] f) matches (reduce f []) for an f with no 0-arity"
    #?(:clj  (do (is (thrown? clojure.lang.ArityException (c/reduce [] -)))
                 (is (thrown? clojure.lang.ArityException (reduce - [])))
                 (is (thrown? clojure.lang.ArityException (c/reduce [] max)))
                 (is (thrown? clojure.lang.ArityException (reduce max []))))
       :cljs (do (is (js/isNaN (c/reduce [] -)))
                 (is (js/isNaN (reduce - [])))
                 (is (nil? (c/reduce [] max)))
                 (is (nil? (reduce max [])))))))

(deftest reduce-kv-test
  (testing "basic"
    (let [f (fn [acc k v] (assoc acc v k))]
      (is (= (clojure.core/reduce-kv f {} {:a 1 :b 2})
             (c/reduce-kv {:a 1 :b 2} f {})))))
  (testing "empty collection"
    (is (= (clojure.core/reduce-kv + 0 {}) (c/reduce-kv {} + 0)))))

;; ---------------------------------------------------------------------------
;; mapv, filterv, sort, reductions, run!. Each assertion compares the
;; wrapper against the equivalent direct clojure.core call.

(deftest mapv-test
  (testing "basic: one collection"
    (is (= (clojure.core/mapv inc [1 2 3]) (c/mapv [1 2 3] inc))))
  (testing "empty collection"
    (is (= (clojure.core/mapv inc []) (c/mapv [] inc))))
  (testing "multi-coll: first coll first, fn second, remaining colls after"
    (is (= (clojure.core/mapv + [1 2] [10 20])
           (c/mapv [1 2] + [10 20])))
    (is (= (clojure.core/mapv vector [1 2 3] [:a :b] ["x" "y" "z"])
           (c/mapv [1 2 3] vector [:a :b] ["x" "y" "z"])))
    (is (= (clojure.core/mapv + [1 2] [10 20] [100 200] [1000 2000] [5 5])
           (c/mapv [1 2] + [10 20] [100 200] [1000 2000] [5 5])))))

(deftest filterv-test
  (testing "basic"
    (is (= (clojure.core/filterv even? [1 2 3 4]) (c/filterv [1 2 3 4] even?))))
  (testing "empty collection"
    (is (= (clojure.core/filterv even? []) (c/filterv [] even?)))))

(deftest sort-test
  (testing "basic: natural order"
    (is (= (clojure.core/sort [3 1 2]) (c/sort [3 1 2]))))
  (testing "basic: explicit comparator"
    (is (= (clojure.core/sort > [3 1 2]) (c/sort [3 1 2] >))))
  (testing "empty collection"
    (is (= (clojure.core/sort []) (c/sort [])))
    (is (= (clojure.core/sort > []) (c/sort [] >)))))

(deftest reductions-test
  (testing "basic: no init"
    (is (= (clojure.core/reductions + [1 2 3]) (c/reductions [1 2 3] +))))
  (testing "basic: with init"
    (is (= (clojure.core/reductions conj [] [1 2 3])
           (c/reductions [1 2 3] conj []))))
  (testing "empty collection"
    (is (= (clojure.core/reductions + []) (c/reductions [] +)))
    (is (= (clojure.core/reductions + 10 []) (c/reductions [] + 10)))))

(deftest run!-test
  (testing "basic: same side effects in the same order, same return value"
    (let [core-calls (atom [])
          wrapper-calls (atom [])]
      (is (= (clojure.core/run! #(swap! core-calls conj %) [1 2 3])
             (c/run! [1 2 3] #(swap! wrapper-calls conj %))))
      (is (= [1 2 3] @core-calls @wrapper-calls))))
  (testing "empty collection"
    (let [core-calls (atom [])
          wrapper-calls (atom [])]
      (is (= (clojure.core/run! #(swap! core-calls conj %) [])
             (c/run! [] #(swap! wrapper-calls conj %))))
      (is (= [] @core-calls @wrapper-calls)))))
