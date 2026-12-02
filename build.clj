;; Release build for consistent-lib (tools.build).
;;
;;     clojure -T:build jar       ; target/consistent-lib-<version>.jar (+ pom)
;;     clojure -T:build install   ; jar, then install into ~/.m2
;;     clojure -T:build deploy    ; jar, then push to Clojars
;;
;; `deploy` reads CLOJARS_USERNAME and CLOJARS_PASSWORD (a Clojars deploy
;; token, not the account password) from the environment.
;;
;; The pom is generated, never tracked: `write-pom` writes it under
;; target/classes/META-INF/maven/<group>/<artifact>/pom.xml, so it ships inside
;; the jar and target/ (gitignored) holds the only copy on disk.

(ns build
  "tools.build targets for consistent-lib: jar, install, deploy."
  (:require [clojure.tools.build.api :as b]
            [deps-deploy.deps-deploy :as dd]))

(def lib
  "Maven coordinates (group/artifact) the library is published under."
  'io.github.durantschoon/consistent-lib)

(def version
  "Release version. Bump here (and in CHANGELOG.md / README.md) per release."
  "0.1.0")

(def class-dir
  "Staging directory whose contents become the jar."
  "target/classes")

(def jar-file
  "Path of the built jar."
  (format "target/%s-%s.jar" (name lib) version))

(def scm-url
  "Public source repository; also the project URL in the pom."
  "https://github.com/durantschoon/consistent-lib")

(defn- basis
  "The project basis from deps.edn (no aliases): :paths [\"src\" \"resources\"]
  and the single runtime dep, org.clojure/clojure. Computed per call so that a
  target run never sees a stale deps.edn."
  []
  (b/create-basis {:project "deps.edn"}))

(def pom-data
  "Extra pom elements: description, URL and license. The license matches the
  LICENSE file at the repo root (Eclipse Public License 2.0)."
  [[:description
    "Coll-first wrappers for clojure.core sequence functions: the same fns with the primary collection moved to argument 1 (any further collections stay after the function, in core's order), so everything threads with ->."]
   [:url scm-url]
   [:licenses
    [:license
     [:name "Eclipse Public License 2.0"]
     [:url "https://www.eclipse.org/legal/epl-2.0/"]]]])

(defn- pom-path
  "Location of the generated pom inside the class dir."
  []
  (b/pom-path {:lib lib :class-dir class-dir}))

(defn clean
  "Deletes target/."
  [_]
  (b/delete {:path "target"}))

(defn jar
  "Builds target/consistent-lib-<version>.jar from src/ and resources/, with a
  generated pom and the LICENSE file inside it. Source-only jar: nothing is AOT-compiled, so the
  .cljc and .clj files ship as-is and work for both Clojure and
  ClojureScript consumers."
  [_]
  (clean nil)
  (let [project-basis (basis)]
    (b/write-pom {:class-dir class-dir
                  :lib lib
                  :version version
                  :basis project-basis
                  :src-dirs ["src"]
                  :resource-dirs ["resources"]
                  :scm {:url scm-url
                        :connection "scm:git:https://github.com/durantschoon/consistent-lib.git"
                        :developerConnection "scm:git:ssh://git@github.com/durantschoon/consistent-lib.git"
                        :tag (str "v" version)}
                  :pom-data pom-data})
    (b/copy-dir {:src-dirs ["src" "resources"]
                 :target-dir class-dir})
    ;; Ship the license text at the jar root, next to the sources.
    (b/copy-file {:src "LICENSE"
                  :target (str class-dir "/LICENSE")})
    (b/jar {:class-dir class-dir
            :jar-file jar-file})
    (println "Built" jar-file)))

(defn install
  "Builds the jar, then installs it into the local Maven repository (~/.m2)."
  [_]
  (jar nil)
  (b/install {:basis (basis)
              :lib lib
              :version version
              :jar-file jar-file
              :class-dir class-dir})
  (println "Installed" lib version "into the local Maven repository"))

(defn deploy
  "Builds the jar, then deploys it to Clojars. Requires CLOJARS_USERNAME and
  CLOJARS_PASSWORD (a deploy token) in the environment."
  [_]
  (jar nil)
  (dd/deploy {:installer :remote
              :artifact (b/resolve-path jar-file)
              :pom-file (pom-path)}))
