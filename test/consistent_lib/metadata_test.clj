;; Metadata fidelity rule: every public var carries a docstring and
;; accurate :arglists, and every arity that takes a collection takes it first
;; (a one-parameter transducer arity takes no collection). These tests are deliberately independent of HOW the
;; wrappers are defined — they read the vars, not the source — so they keep
;; holding if the definition strategy ever changes again.

(ns consistent-lib.metadata-test
  (:require [clojure.string :as string]
            [clojure.test :refer [deftest is testing]]
            [consistent-lib.core]))

(def ^:private expected-public-count
  "The current public surface of consistent-lib.core. Asserted so that
  adding or losing a wrapper is a deliberate, visible change."
  37)

(defn- public-vars
  "The public vars of consistent-lib.core, in a stable (name) order."
  []
  (->> (ns-publics 'consistent-lib.core)
       (sort-by key)
       (map val)))

(deftest public-surface-count-test
  (testing "consistent-lib.core's public surface is exactly the documented wrappers"
    (is (= expected-public-count (count (public-vars))))))

(deftest every-public-var-has-a-docstring-test
  (doseq [wrapper-var (public-vars)]
    (testing (str wrapper-var)
      (let [docstring (:doc (meta wrapper-var))]
        (is (and (string? docstring) (seq docstring))
            (str wrapper-var " has no docstring"))))))

(deftest every-docstring-contains-core-docstring-verbatim-test
  (testing "core's docstring text is reproduced verbatim and complete"
    (doseq [wrapper-var (public-vars)]
      (let [core-sym (symbol "clojure.core" (name (symbol wrapper-var)))
            core-doc (:doc (meta (resolve core-sym)))
            docstring (:doc (meta wrapper-var))]
        (testing (str wrapper-var)
          (is (string? core-doc) (str core-sym " has no docstring"))
          (is (string/includes? docstring core-doc)
              (str wrapper-var " does not contain " core-sym "'s docstring"))
          (is (string/ends-with? docstring core-doc)
              (str wrapper-var " does not end with " core-sym "'s docstring")))))))

(deftest every-public-var-has-arglists-test
  (doseq [wrapper-var (public-vars)]
    (testing (str wrapper-var)
      (let [arglists (:arglists (meta wrapper-var))]
        (is (and (seq arglists) (every? vector? arglists))
            (str wrapper-var " has no :arglists"))))))

(deftest every-public-var-is-coll-first-test
  (testing "every arity that takes a collection takes it as argument 1; a one-parameter arity is a transducer arity"
    ;; The exact set of transducer arities is pinned by transducer_test.cljc's shape test.
    (doseq [wrapper-var (public-vars)
            arglist (:arglists (meta wrapper-var))]
      (testing (str wrapper-var " " arglist)
        (is (or (contains? #{'coll '&} (first arglist))
                (= 1 (count arglist)))
            (str wrapper-var " does not take the collection first"))))))
