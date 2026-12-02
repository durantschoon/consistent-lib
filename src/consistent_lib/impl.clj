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

(defn- transducer-note
  "The sentence added to the opening note of a wrapper whose core counterpart
  has a transducer arity. Transducer arities are out of scope for 0.1.0;
  the note points users at clojure.core."
  [core-sym]
  (str "Transducer arity not provided; use clojure.core/" (name core-sym)
       " directly."))

(defn- core-doc-lead-in
  "The paragraph that introduces the verbatim core docstring of a wrapper whose
  core counterpart has a transducer arity. It warns, before the reader meets
  core's own text, that the transducer arity core describes is absent here."
  [core-sym]
  (str "clojure.core/" (name core-sym) "'s own docstring follows; any"
       " transducer arity it describes is not provided here."))

(defn- derived-docstring
  "Builds a wrapper docstring from the wrapped core var's own docstring.

  The consistent-lib notes come FIRST: the coll-first note, plus, when
  `omits-transducer?`, the transducer note. When `omits-transducer?`, a short
  lead-in paragraph follows, so the reader learns that the transducer arity is
  absent before reading core's text. Core's docstring then follows verbatim and
  complete, so the wrapper never documents behavior the core fn does not have;
  the notes and the lead-in are the only additions."
  [core-sym omits-transducer?]
  (let [core-doc (:doc (meta (core-var core-sym)))
        notes (cond-> (coll-first-note core-sym)
                omits-transducer? (str " " (transducer-note core-sym)))
        paragraphs (cond-> [notes]
                     (and core-doc omits-transducer?)
                     (conj (core-doc-lead-in core-sym))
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

(defn- transducer-arity?
  "True if `core-params` has the shape of a transducer arity: exactly one fixed
  parameter (the fn or count) and no collection."
  [core-params]
  (and (not (variadic-params? core-params))
       (= 1 (count core-params))))

(defn- variadic-arity-covered-by-extension?
  "True if the variadic core parameter vector `core-params` (n fixed params) is
  covered by a variadic wrapper arity with exactly n+1 fixed params.

  This is the one narrow refinement of `arity-covered?` (needed for `mapcat`:
  core `([f] [f & colls])`, wrapper `[coll f & colls]`).
  It is sound only because a call to the core variadic arity with zero rest
  args is a call with exactly n args, so the refinement additionally requires
  that core has a fixed n-param arity which is itself covered by the wrapper,
  or is the declared (omitted) transducer arity. Every call the core variadic
  arity accepts is then either that fixed arity or has at least n+1 args, which
  the wrapper's variadic arity accepts. Fixed core arities are never affected."
  [wrapper-params core-arglists omits-transducer? core-params]
  (let [core-n (fixed-param-count core-params)
        fixed-sibling-accounted-for?
        (fn [sibling-params]
          (and (not (variadic-params? sibling-params))
               (= core-n (count sibling-params))
               (or (arity-covered? wrapper-params sibling-params)
                   (and omits-transducer?
                        (transducer-arity? sibling-params)))))]
    (boolean
     (and (variadic-params? core-params)
          (some #(and (variadic-params? %)
                      (= (inc core-n) (fixed-param-count %)))
                wrapper-params)
          (some fixed-sibling-accounted-for? core-arglists)))))

(defn- validate-arity-coverage!
  "Asserts that the wrapper covers every arity of its core counterpart except,
  when `omits-transducer?` is declared, a single transducer arity.

  This keeps the arity audit (every non-transducer clojure.core arity is
  wrapped) true by construction: a wrapper cannot silently
  drop a documented clojure.core arity, and the transducer note cannot be
  claimed for a fn that has no transducer arity (or withheld from one that
  does). A variadic core arity may also be covered under the narrow rule of
  `variadic-arity-covered-by-extension?`."
  [wrapper-name core-sym wrapper-params omits-transducer?]
  (let [core-arglists (:arglists (meta (core-var core-sym)))
        covered? (fn [core-params]
                   (or (arity-covered? wrapper-params core-params)
                       (variadic-arity-covered-by-extension?
                        wrapper-params core-arglists omits-transducer?
                        core-params)))
        uncovered (remove covered? core-arglists)
        expected (if omits-transducer?
                   (and (= 1 (count uncovered))
                        (transducer-arity? (first uncovered)))
                   (empty? uncovered))]
    (when-not expected
      (throw (ex-info (str "defwrapper " wrapper-name
                           ": wrapper arities must cover every clojure.core/"
                           (name core-sym) " arity"
                           (when omits-transducer?
                             " except exactly one transducer arity"))
                      {:wrapper wrapper-name
                       :core-arglists core-arglists
                       :uncovered (vec uncovered)
                       :omits-transducer? omits-transducer?})))))

(defn- validate-permutation!
  "Asserts that `core-args` is a permutation of `params` and nothing else.

  The `&` marker is dropped from `params` first; a rest parameter `& colls` is
  represented in `core-args` by `colls`. The check is multiset equality: every
  declared parameter must appear in `core-args` exactly once, `core-args` must
  contain nothing else, and `params` must not declare any parameter twice.

  This makes \"argument order is the only permitted difference\" mechanical:
  if a spec tried to drop an argument,
  invent one, pass one twice, or pass a computed value through, the multisets
  would differ and the wrapper would fail to compile."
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
  represented in `core-args` by `colls`, so the `&` marker is dropped before
  comparing."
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
  ClojureScript) and `clojure.core/<name>` otherwise. A variadic wrapper
  delegates through `apply`, since its rest parameter is already a seq of the
  remaining arguments."
  [cljs? core-sym params core-args]
  (let [target (symbol (if cljs? "cljs.core" "clojure.core") (name core-sym))]
    (if (variadic-params? params)
      (list* `apply target core-args)
      (list* target core-args))))

(defmacro defwrapper
  "Defines a coll-first wrapper for a clojure.core fn.

  Each `arity-spec` is a pair of vectors `[params core-args]`: `params` is the
  wrapper's parameter vector (collection first), and `core-args` lists those same
  parameters in the order clojure.core expects them. `core-args` must be a
  permutation of `params` — that restriction is what keeps a wrapper a rename.

  `core-sym` defaults to `wrapper-name`, since a wrapper is named after the var
  it wraps; pass it explicitly only when the two differ.

  The specs must cover every arity of the core fn. The one permitted gap is a
  transducer arity, which must be declared by tagging the name with
  `^:omit-transducer-arity`; the docstring then says so and points at
  clojure.core. Both rules are checked at macroexpansion time, but only when
  `*check-arities*` is true (this repo's :test and :cljs-test aliases); the
  transducer tag still shapes the docstring either way.

  Always checked, whatever `*check-arities*` says: every `core-args` is a
  permutation of its `params` (each parameter passed exactly once, none
  declared twice), and at least one arity spec actually reorders
  its arguments, since a wrapper is only for fns whose clojure.core
  counterpart does not take the primary collection first.

  The generated var carries a docstring that opens with a coll-first note
  and then reproduces the wrapped var's own docstring verbatim, and literal
  :arglists describing the wrapper's own argument order. The
  `:omit-transducer-arity` tag is consumed by the macro and does not appear on
  the var.

  Expanding for ClojureScript, the wrapper delegates to cljs.core instead of
  clojure.core. The docstring and the arity check still come from the
  clojure.core var, which this macro can read on the JVM; an audit of every
  wrapped fn, including mapv, filterv, sort, reductions and run!, found its
  arities identical in cljs.core.

      (defwrapper partition
        [[coll n]          [n coll]]
        [[coll n step]     [n step coll]]
        [[coll n step pad] [n step pad coll]])

      (defwrapper ^:omit-transducer-arity take
        [[coll n] [n coll]])"
  {:arglists '([wrapper-name arity-spec+]
               [wrapper-name core-sym arity-spec+])}
  [wrapper-name & more]
  (let [[core-sym arity-specs] (if (symbol? (first more))
                                 [(first more) (rest more)]
                                 [wrapper-name more])
        ;; The ClojureScript compiler sets :ns in &env; Clojure does not.
        cljs? (boolean (:ns &env))
        omits-transducer? (boolean (:omit-transducer-arity (meta wrapper-name)))
        _ (doseq [[params core-args] arity-specs]
            (validate-permutation! wrapper-name params core-args))
        _ (when *check-arities*
            (validate-arity-coverage! wrapper-name core-sym
                                      (map first arity-specs) omits-transducer?))
        _ (validate-not-identity-only! wrapper-name arity-specs)
        arglists (apply list (map (comp vec first) arity-specs))
        bodies (map (fn [[params core-args]]
                      (list (vec params)
                            (delegation-form cljs? core-sym params core-args)))
                    arity-specs)]
    `(defn ~(with-meta wrapper-name
              {:doc (derived-docstring core-sym omits-transducer?)
               :arglists (list 'quote arglists)})
       ~@bodies)))
