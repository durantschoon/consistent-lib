(ns consistent-lib.core-test
  (:require [clojure.string :as string]
            [clojure.test :refer [deftest is testing]]
            [consistent-lib.core :as c]))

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

(deftest subvec-start-arity-test
  (testing "subvec [coll start] matches clojure.core/subvec [v start]"
    (is (= (clojure.core/subvec [1 2 3 4] 2)
           (c/subvec [1 2 3 4] 2)))
    (is (= (clojure.core/subvec [1 2 3] 0)
           (c/subvec [1 2 3] 0)))
    (is (= (clojure.core/subvec [1 2 3] 3)
           (c/subvec [1 2 3] 3)))))

;; ---------------------------------------------------------------------------
;; Transducer policy: wrappers whose core fn has a transducer arity
;; say so in one docstring sentence; no other wrapper carries it.

(def ^:private wrappers-omitting-transducer-arity
  "Wrapper names whose clojure.core counterpart has a (1-arg) transducer arity."
  '#{partition-all partition-by take drop take-nth take-while drop-while
     interpose remove})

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

(deftest transducer-tag-not-leaked-to-var-test
  (testing "the :omit-transducer-arity tag is consumed by defwrapper"
    (is (not-any? #(:omit-transducer-arity (meta %))
                  (vals (ns-publics 'consistent-lib.core))))))

(defn- expansion-error-message
  "Macroexpands `form` once and returns the message of the innermost cause of
  the exception it throws, or nil if it expands cleanly."
  [form]
  (try
    (when-not (macroexpand-1 form)
      "expanded to nil")
    (catch Exception e
      (ex-message (last (take-while some? (iterate ex-cause e)))))))

(deftest defwrapper-arity-coverage-check-test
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
         "must cover every clojure.core/take arity"))))
