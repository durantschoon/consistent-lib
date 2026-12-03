(ns consistent-lib.ocd-test
  (:require [clojure.test :refer [deftest is testing]]
            [consistent-lib.ocd :as c]
            #?(:clj [consistent-lib.core :as core])))

(deftest wrappers-are-core-wrappers-test
  (testing "the coll-first wrappers behave like consistent-lib.core's"
    (is (= [2 3 4] (c/map [1 2 3] inc)))
    (is (= [1 2] (c/take [1 2 3] 2)))
    (is (= {true [1 3] false [2]} (c/group-by [1 2 3] odd?)))
    (is (= 30 (-> (range 10) (c/transduce (comp (c/map inc) (c/filter even?)) + 0))))))

(deftest coll-first-aliases-test
  (testing "fns clojure.core already takes coll-first work under c/"
    (is (= [1 2 3] (c/conj [1 2] 3)))
    (is (= {:a 1 :b 2} (c/assoc {:a 1} :b 2)))
    (is (= {:a 2} (c/update {:a 1} :a inc)))
    (is (= 1 (c/get {:a 1} :a)))
    (is (= 3 (c/count [1 2 3])))
    (is (= 1 (c/first [1 2 3])))
    (is (= {:a 1} (c/select-keys {:a 1 :b 2} [:a])))
    (is (= [3 2 1] (vec (c/reverse [1 2 3]))))
    (is (= [1 2 3 4] (c/concat [1 2] [3 4]))))
  (testing "a whole pipeline starts every call with c/"
    (is (= ["1" "2"]
           (-> {:a 0}
               (c/update :a inc)
               (c/assoc :b 2)
               c/vals
               (c/map str)
               (c/sort))))))

#?(:clj
   (deftest aliases-are-the-same-fn-test
     (testing "an alias is clojure.core's own fn; a wrapper is consistent-lib.core's"
       (is (identical? clojure.core/conj @#'c/conj))
       (is (identical? clojure.core/assoc @#'c/assoc))
       (is (identical? @#'core/map @#'c/map))
       (is (identical? @#'core/take @#'c/take)))
     (testing "metadata is carried over from the target"
       (is (= (:doc (meta #'clojure.core/conj)) (:doc (meta #'c/conj))))
       (is (= (:arglists (meta #'clojure.core/conj)) (:arglists (meta #'c/conj))))
       (is (= (:doc (meta #'core/map)) (:doc (meta #'c/map)))))
     (testing "ocd is a superset of consistent-lib.core"
       (is (every? (set (keys (ns-publics 'consistent-lib.ocd)))
                   (keys (ns-publics 'consistent-lib.core)))))
     (testing "every public var has a docstring"
       (is (every? (comp seq :doc meta) (vals (ns-publics 'consistent-lib.ocd)))))))
