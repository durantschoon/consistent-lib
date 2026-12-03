;; clj-kondo hook for consistent-lib.impl/defwrapper — the ONLY copy.
;;
;; This file ships in the jar under
;; clj-kondo.exports/io.github.durantschoon/consistent-lib/ (clj-kondo's
;; <group-id>/<artifact-id> convention) so that consumers who import the
;; library's clj-kondo config get arity checking on wrapper calls. The repo
;; lints itself with this same file: .clj-kondo/config.edn points at this export
;; directory via :config-paths, so there is nothing to keep in sync.
;;
;; clj-kondo does not macroexpand, so without this hook every generated wrapper
;; is invisible to it: no var is registered, the parameter symbols look like
;; unresolved globals, and call sites get no arity checking at all. The hook
;; rewrites a `defwrapper` form into the `defn` it actually expands to, which
;; gives the generated wrappers exactly the static analysis hand-written defns
;; would have had — that is the point, not suppression.

(ns hooks.consistent-lib.impl
  (:require [clj-kondo.hooks-api :as api]))

(defn- rest-sym
  "The rest parameter's symbol in the parameter vector node, or nil when the
  vector declares none."
  [params-node]
  (second (drop-while #(not= '& %) (api/sexpr params-node))))

(defn- delegation-node
  "Builds the node for the wrapper body: the call that hands the arguments on
  to clojure.core. Mirrors `consistent-lib.impl/delegation-form` shape for
  shape: no rest parameter, a direct call; rest parameter last in core's
  order, `apply`; rest parameter elsewhere, `apply` with the rest parameter
  and the arguments after it joined by `clojure.core/concat`."
  [core-sym-node params-node core-args-node]
  (let [target (api/token-node
                (symbol "clojure.core" (name (api/sexpr core-sym-node))))
        args (:children core-args-node)
        rest-name (rest-sym params-node)
        rest-node? #(= rest-name (api/sexpr %))]
    (api/list-node
     (cond
       (nil? rest-name)
       (list* target args)

       (rest-node? (last args))
       (list* (api/token-node 'clojure.core/apply) target args)

       :else
       (let [[before [rest-node & after]] (split-with (complement rest-node?) args)]
         (list* (api/token-node 'clojure.core/apply) target
                (concat before
                        [(api/list-node
                          [(api/token-node 'clojure.core/concat)
                           rest-node
                           (api/vector-node (vec after))])])))))))

(defn- arity-node
  "Builds one `([params] body)` arity of the generated defn."
  [core-sym-node spec-node]
  (let [[params-node core-args-node] (:children spec-node)]
    (api/list-node
     [params-node (delegation-node core-sym-node params-node core-args-node)])))

(defn defwrapper
  "Rewrites (defwrapper name [core-sym] arity-spec+) into the equivalent defn."
  [{:keys [node]}]
  (let [[_ wrapper-name-node & more] (:children node)
        [core-sym-node spec-nodes] (if (api/vector-node? (first more))
                                     [wrapper-name-node more]
                                     [(first more) (rest more)])
        new-node (api/list-node
                  (list* (api/token-node 'clojure.core/defn)
                         wrapper-name-node
                         (map #(arity-node core-sym-node %) spec-nodes)))]
    {:node (with-meta new-node (meta node))}))

(defn defalias
  "Rewrites `(defalias name target)` into the `(def name target)` it expands to,
  so the alias is registered as a var of the namespace that declares it."
  [{:keys [node]}]
  (let [[_ name-node target-node] (:children node)]
    {:node (api/list-node
            [(api/token-node 'def) name-node target-node])}))
