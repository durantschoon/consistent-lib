;; Wrapper generation for consistent-lib.
;;
;; The library's unifying rule is that a wrapper is a pure, transparent rename of
;; its clojure.core counterpart and that argument order is the ONLY permitted
;; difference. `defwrapper` encodes exactly
;; that much freedom and no more: it can permute the arguments of a core fn, and
;; it can do nothing else. A wrapper therefore cannot quietly grow behavior of its
;; own, and its docstring and :arglists are derived rather than transcribed, so
;; they cannot drift away from the var being wrapped.

(ns ^:no-doc consistent-lib.impl
  "INTERNAL. Macro support for defining coll-first wrappers over clojure.core.

  This namespace is an implementation detail of consistent-lib. It is not part
  of the public API: `defwrapper` and everything else here may change or
  disappear in any release, and none of it is covered by the library's
  append-only promise. It exists only so that `consistent-lib.core` can declare
  wrappers as data (name + argument permutation) instead of hand-writing
  delegation, docstrings and :arglists. Consumers should never require it.

  `*check-arities*` is public only so that this repo's own tests can bind it;
  like everything else here it is internal and unsupported.")

(def ^:dynamic *check-arities*
  "When true, `defwrapper` checks at macroexpansion time that a wrapper covers
  every arity of its clojure.core counterpart (see `validate-arity-coverage!`).

  INTERNAL. Defaults to the JVM system property `consistent-lib.check-arities`,
  read once when this namespace loads, and is false when the property is unset.
  This repo's :test and :cljs-test aliases set the property to true, so the
  check runs wherever the library is developed. A consumer's build, which
  macroexpands `consistent-lib.core` against the consumer's own Clojure, does
  not set it, so a future Clojure that adds an arity to a wrapped fn cannot
  break the consumer's build. A REPL started without those aliases does not
  check arities either."
  (Boolean/parseBoolean (System/getProperty "consistent-lib.check-arities" "false")))

(defn- core-var
  "Resolves the clojure.core var named by `core-sym`.

  `core-sym` may be bare (`partition`) or qualified (`clojure.core/partition`);
  only its name is used, because a wrapper always wraps the core var of the same
  name. Throws at macroexpansion time if no such var exists, which turns a typo
  into a compile error rather than a silently doc-less wrapper."
  [core-sym]
  (let [qualified (symbol "clojure.core" (name core-sym))]
    (or (resolve qualified)
        (throw (ex-info (str "defwrapper: no such var " qualified)
                        {:core-sym core-sym})))))

(defn- coll-first-note
  "The one-line note that opens every derived docstring."
  [core-sym]
  (str "consistent-lib: coll-first wrapper for clojure.core/" (name core-sym)
       " — same behavior, collection first (see :arglists above)."))

(defn- derived-docstring
  "Builds a wrapper docstring from the wrapped core var's own docstring.

  The coll-first note comes FIRST; core's docstring then follows verbatim and
  complete, so the wrapper never documents behavior the core fn does not have.
  The note is the only addition."
  [core-sym]
  (let [core-doc (:doc (meta (core-var core-sym)))
        paragraphs (cond-> [(coll-first-note core-sym)]
                     core-doc (conj core-doc))]
    (apply str (interpose "\n\n  " paragraphs))))

(defn- rest-arg?
  "True if `sym` is the variadic marker in a parameter vector."
  [sym]
  (= '& sym))

(defn- variadic-params?
  "True if `params` declares a rest argument."
  [params]
  (boolean (some rest-arg? params)))

(defn- fixed-param-count
  "The number of parameters in `params` before any rest argument."
  [params]
  (count (take-while (complement rest-arg?) params)))

(defn- arity-covered?
  "True if some wrapper parameter vector in `wrapper-params` accepts every call
  that the core parameter vector `core-params` accepts.

  A fixed core arity is covered by a wrapper arity with the same number of
  parameters, or by a variadic wrapper arity needing no more fixed parameters.
  A variadic core arity can only be covered by a variadic wrapper arity."
  [wrapper-params core-params]
  (let [core-n (fixed-param-count core-params)
        core-variadic? (variadic-params? core-params)]
    (boolean
     (some (fn [params]
             (if (variadic-params? params)
               (<= (fixed-param-count params) core-n)
               (and (not core-variadic?)
                    (= (count params) core-n))))
           wrapper-params))))

(defn- variadic-arity-covered-by-extension?
  "True if the variadic core parameter vector `core-params` (n fixed params) is
  covered by a variadic wrapper arity with exactly n+1 fixed params.

  This is the one narrow refinement of `arity-covered?` (needed for `mapcat`:
  core `([f] [f & colls])`, wrapper `[coll f & colls]`).
  It is sound only because a call to the core variadic arity with zero rest
  args is a call with exactly n args, so the refinement additionally requires
  that core has a fixed n-param arity which is itself covered by the wrapper
  (for `mapcat`, the wrapper's `[f]`). Every call the core variadic arity
  accepts is then either that fixed arity or has at least n+1 args, which the
  wrapper's variadic arity accepts. Fixed core arities are never affected."
  [wrapper-params core-arglists core-params]
  (let [core-n (fixed-param-count core-params)
        fixed-sibling-covered?
        (fn [sibling-params]
          (and (not (variadic-params? sibling-params))
               (= core-n (count sibling-params))
               (arity-covered? wrapper-params sibling-params)))]
    (boolean
     (and (variadic-params? core-params)
          (some #(and (variadic-params? %)
                      (= (inc core-n) (fixed-param-count %)))
                wrapper-params)
          (some fixed-sibling-covered? core-arglists)))))

(defn- validate-arity-coverage!
  "Asserts that the wrapper covers every arity of its core counterpart,
  transducer arities included.

  This keeps the arity audit (every clojure.core arity is wrapped) true by
  construction: a wrapper cannot silently drop a documented clojure.core
  arity. A variadic core arity may also be covered under the narrow rule of
  `variadic-arity-covered-by-extension?`."
  [wrapper-name core-sym wrapper-params]
  (let [core-arglists (:arglists (meta (core-var core-sym)))
        covered? (fn [core-params]
                   (or (arity-covered? wrapper-params core-params)
                       (variadic-arity-covered-by-extension?
                        wrapper-params core-arglists core-params)))
        uncovered (remove covered? core-arglists)]
    (when (seq uncovered)
      (throw (ex-info (str "defwrapper " wrapper-name
                           ": wrapper arities must cover every clojure.core/"
                           (name core-sym) " arity")
                      {:wrapper wrapper-name
                       :core-arglists core-arglists
                       :uncovered (vec uncovered)})))))

(defn- validate-permutation!
  "Asserts that `core-args` is a permutation of `params` and nothing else.

  The `&` marker is dropped from `params` first; a rest parameter `& colls` is
  represented in `core-args` by `colls`, at whatever position core expects
  those arguments (`delegation-form` passes them there). The check is multiset
  equality: every declared parameter must appear in `core-args` exactly once,
  `core-args` must contain nothing else, and `params` must not declare any
  parameter twice.

  This makes \"argument order is the only permitted difference\" mechanical:
  if a spec tried to drop an argument, invent one, pass one twice, or pass a
  computed value through, the multisets would differ and the wrapper would fail
  to compile."
  [wrapper-name params core-args]
  (let [declared (frequencies (remove rest-arg? params))
        passed (frequencies core-args)]
    (when-not (and (= declared passed)
                   (every? #{1} (vals declared)))
      (throw (ex-info (str "defwrapper " wrapper-name
                           ": delegation args must be a permutation of the "
                           "parameters (argument order is the only permitted "
                           "difference)")
                      {:wrapper wrapper-name
                       :params params
                       :core-args core-args})))))

(defn- identity-permutation?
  "True if `core-args` passes the parameters in `params` in their declared
  order, i.e. the arity spec reorders nothing. A rest parameter `& colls` is
  represented in `core-args` by `colls`, wherever core expects it, so the `&`
  marker is dropped before comparing; a spec that moves the rest parameter
  away from last place is therefore a reordering."
  [params core-args]
  (= (vec (remove rest-arg? params)) (vec core-args)))

(defn- validate-not-identity-only!
  "Asserts that at least one arity spec actually reorders its arguments.

  This is the README inclusion rule made mechanical: a function is wrapped only
  when clojure.core does not already take its primary collection first. A
  wrapper whose every arity is the identity permutation would be a wrapper over
  a coll-first core fn, so it fails to compile. A wrapper with at least one
  reordering arity may still have identity arities (e.g. `sort`'s `[coll]`)."
  [wrapper-name arity-specs]
  (when (every? (fn [[params core-args]]
                  (identity-permutation? params core-args))
                arity-specs)
    (throw (ex-info (str "defwrapper " wrapper-name
                         ": every arity passes its arguments in the declared "
                         "order; a wrapper is only for fns whose clojure.core "
                         "counterpart does not take the primary collection "
                         "first")
                    {:wrapper wrapper-name
                     :arity-specs (vec arity-specs)}))))

(defn- delegation-form
  "Builds the body that hands `core-args` to the wrapped core fn.

  The target is `cljs.core/<name>` when `cljs?` (the macro is expanding for
  ClojureScript) and `clojure.core/<name>` otherwise. The rest parameter, if
  any, is passed wherever `core-args` places it, in one of three shapes:

  - no rest parameter: `(target args...)`;
  - rest parameter last in `core-args`: `(apply target args...)`, since the
    rest parameter is already a seq of the remaining arguments;
  - rest parameter elsewhere, e.g. `[[coll & xforms] [xforms coll]]`:
    `(apply target <args before it>... (concat <rest> [<args after it>...]))`,
    so the arguments after it still reach core in core's order."
  [cljs? core-sym params core-args]
  (let [target (symbol (if cljs? "cljs.core" "clojure.core") (name core-sym))
        rest-sym (second (drop-while (complement rest-arg?) params))]
    (cond
      (nil? rest-sym)               (list* target core-args)
      (= rest-sym (last core-args)) (list* `apply target core-args)
      :else (let [[before [_ & after]] (split-with #(not= rest-sym %) core-args)]
              (list* `apply target
                     (concat before [(list `concat rest-sym (vec after))]))))))

(defmacro defwrapper
  "Defines a coll-first wrapper for a clojure.core fn.

  Each `arity-spec` is a pair of vectors `[params core-args]`: `params` is the
  wrapper's parameter vector (collection first), and `core-args` lists those same
  parameters in the order clojure.core expects them. `core-args` must be a
  permutation of `params` — that restriction is what keeps a wrapper a rename.

  `core-sym` defaults to `wrapper-name`, since a wrapper is named after the var
  it wraps; pass it explicitly only when the two differ.

  The specs must cover every arity of the core fn, a transducer arity
  included: core's one-argument transducer form is wrapped as an identity spec
  such as `[[f] [f]]`. Coverage is checked at macroexpansion time, but only
  when `*check-arities*` is true (this repo's :test and :cljs-test aliases).

  Always checked, whatever `*check-arities*` says: every `core-args` is a
  permutation of its `params` (each parameter passed exactly once, none
  declared twice), and at least one arity spec actually reorders
  its arguments, since a wrapper is only for fns whose clojure.core
  counterpart does not take the primary collection first.

  The generated var carries a docstring that opens with a coll-first note
  and then reproduces the wrapped var's own docstring verbatim, and literal
  :arglists describing the wrapper's own argument order.

  Expanding for ClojureScript, the wrapper delegates to cljs.core instead of
  clojure.core. The docstring and the arity check still come from the
  clojure.core var, which this macro can read on the JVM; an audit of every
  wrapped fn, including mapv, filterv, sort, reductions and run!, found its
  arities identical in cljs.core.

      (defwrapper partition
        [[coll n]          [n coll]]
        [[coll n step]     [n step coll]]
        [[coll n step pad] [n step pad coll]])

      (defwrapper take
        [[n]      [n]]
        [[coll n] [n coll]])"
  {:arglists '([wrapper-name arity-spec+]
               [wrapper-name core-sym arity-spec+])}
  [wrapper-name & more]
  (let [[core-sym arity-specs] (if (symbol? (first more))
                                 [(first more) (rest more)]
                                 [wrapper-name more])
        ;; The ClojureScript compiler sets :ns in &env; Clojure does not.
        cljs? (boolean (:ns &env))
        _ (doseq [[params core-args] arity-specs]
            (validate-permutation! wrapper-name params core-args))
        _ (when *check-arities*
            (validate-arity-coverage! wrapper-name core-sym
                                      (map first arity-specs)))
        _ (validate-not-identity-only! wrapper-name arity-specs)
        arglists (apply list (map (comp vec first) arity-specs))
        bodies (map (fn [[params core-args]]
                      (list (vec params)
                            (delegation-form cljs? core-sym params core-args)))
                    arity-specs)]
    `(defn ~(with-meta wrapper-name
              {:doc (derived-docstring core-sym)
               :arglists (list 'quote arglists)})
       ~@bodies)))

(defmacro defalias
  "Defines `alias-name` as the very same fn as the var named by `target`.

  `target` must be a qualified symbol naming a fn var: `clojure.core/conj`, or
  a wrapper such as `consistent-lib.core/map`. The alias is a plain `def` of
  that fn, so it IS the target (`identical?` holds on the JVM) and adds no
  behavior of its own. Its docstring and :arglists are copied from the target
  var, so they cannot drift. `alias-name` must be the target's own name: an
  alias exists to put a name under the c/ prefix, never to rename it.

  Expanding for ClojureScript, a `clojure.core` target delegates to the
  `cljs.core` var of the same name; the metadata still comes from the JVM var.
  Throws at macroexpansion time for an unresolvable target or a macro, which
  turns a typo into a compile error.

      (defalias conj clojure.core/conj)
      (defalias map consistent-lib.core/map)"
  {:arglists '([alias-name target])}
  [alias-name target]
  (let [target-var (or (and (qualified-symbol? target) (requiring-resolve target))
                       (throw (ex-info (str "defalias: no such var " target)
                                       {:target target})))
        _ (when (:macro (meta target-var))
            (throw (ex-info (str "defalias: " target " is a macro; only fns can be aliased")
                            {:target target})))
        _ (when (not= (name alias-name) (name target))
            (throw (ex-info (str "defalias: " alias-name " must be named like its target " target)
                            {:alias-name alias-name :target target})))
        cljs? (boolean (:ns &env))
        value (if (and cljs? (= "clojure.core" (namespace target)))
                (symbol "cljs.core" (name target))
                target)
        {:keys [doc arglists]} (meta target-var)]
    `(def ~(with-meta alias-name
             (cond-> {:arglists (list 'quote arglists)}
               doc (assoc :doc doc)))
       ~value)))
