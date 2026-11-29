#!/usr/bin/env bash
# Records Mirada's reachability metadata for the native image (the pom's `native` profile) with
# GraalVM's tracing agent: reflection, resources, JNI and the FFM downcalls a run actually uses.
#
# Two tours (com.mirada.perf.Tour), with the properties sidebar and the thumbnail strip open: the
# test fixtures (one file of every format) and the format matrix (every variant: bit depths, grey,
# CMYK, alpha, compressions; scripts/make-format-matrix.sh). Together they reach every decoder,
# ImageIO's plugins and the JDK's native image code behind them (JNI), the libheif and libjxl
# bindings, the EXIF reader, the stylesheets and the icon. Each image shown is also copied
# (-Dmirada.tourCopies), for the clipboard's natives, which nothing else on a tour reaches. The
# second run merges into the first, a third writes one image in every format the editor saves
# (com.mirada.edit.Encoder's main), and a fourth asks GitHub for the latest release, as the update
# check does (com.mirada.update.UpdateService's main).
# It runs from the class path, as the native image is built. JavaFX's own metadata comes from StaticFX.
#
# Afterwards: JavaFX's own native libraries are dropped from the resources (StaticFX links them in), and
# both Cupertino themes are kept, whichever one the run happened to use.
#
# Each platform's AWT reaches its own JNI (Windows' calls back into java.awt.Toolkit as it loads, for
# one), so the committed file is the union of runs on Linux, macOS and Windows. MIRADA_METADATA_MERGE=1
# merges this run into the committed file instead of replacing it; the Native metadata workflow does
# that on macOS and Windows, and native-image-configure joins the results (docs/reference/native-image.md).
#
# Usage: GRAALVM_HOME=~/.sdkman/candidates/java/25.4.4.1+1-graal scripts/native-metadata.sh
set -euo pipefail

graal="${GRAALVM_HOME:?set GRAALVM_HOME to an Oracle GraalVM 25.4}"
cd "$(dirname "$0")/.."
out=src/main/resources/META-INF/native-image/com.mirada/mirada

./mvnw -q -B compile
./mvnw -q -B dependency:build-classpath -Dmdep.outputFile=target/native-classpath.txt -Dmdep.includeScope=runtime
separator=":"
case "$(uname -s)" in MINGW* | MSYS* | CYGWIN*) separator=";" ;; esac
classpath="target/classes$separator$(cat target/native-classpath.txt)"

config="$(mktemp -d)"
trap 'rm -rf "$config"' EXIT
# The settings and a bookmark as JSON, so the run reads both shapes: Jackson fills ConfigJson's
# classes by reflection, and the metadata must list them (docs/gotchas.md).
printf '{"schemaVersion": 5, "start.info": true, "start.thumbnails": true}\n' > "$config/settings.json"
printf '{"schemaVersion": 3, "marks": [{"path": "/nowhere.jpg", "bookmark": true, "note": "a"}]}\n' \
    > "$config/bookmarks.json"

mkdir -p "$out"
agent="config-output-dir"
[ "${MIRADA_METADATA_MERGE:-}" = 1 ] && agent="config-merge-dir"
for folder in src/test/resources/com/mirada/image src/test/resources/com/mirada/matrix; do
    MIRADA_CONFIG_DIR="$config" MIRADA_PERF_TOUR=1 MIRADA_PERF_TOUR_PAUSE=600 \
        "$graal/bin/java" \
        -agentlib:native-image-agent=$agent="$out" \
        --enable-native-access=ALL-UNNAMED \
        -Dmirada.codecs=target/codecs -Dmirada.tourCopies=true \
        -cp "$classpath" com.mirada.Launcher "$folder"
    agent="config-merge-dir"
done
# The editor's writers (JPEG's goes through JNI), which no tour reaches.
encoded="$(mktemp -d)"
"$graal/bin/java" -agentlib:native-image-agent=config-merge-dir="$out" -Djava.awt.headless=true \
    -cp "$classpath" com.mirada.edit.Encoder "$encoded"
rm -rf "$encoded"
# The update check: HttpClient, TLS and the security providers behind them, which no tour reaches
# (the tours never check). Asks GitHub once.
"$graal/bin/java" -agentlib:native-image-agent=config-merge-dir="$out" \
    -cp "$classpath" com.mirada.update.UpdateService

python="$(command -v python3 || command -v python)"
"$python" - "$out/reachability-metadata.json" <<'PY'
import json, sys
path = sys.argv[1]
data = json.load(open(path))
native = (".so", ".dylib", ".dll")
resources = [r for r in data.get("resources", []) if not str(r.get("glob", "")).endswith(native)]
# JavaFX on Windows looks for a theme file in every locale, and the agent records each look: one glob.
themes = "com/sun/glass/ui/win/themes"
if any(str(r.get("glob", "")).startswith(themes) for r in resources):
    resources = [r for r in resources if not str(r.get("glob", "")).startswith(themes)]
    resources.append({"glob": themes + "*.properties"})
globs = {r.get("glob") for r in resources}
# Mirada's own stylesheets precompiled (PERF-17, -Pdist), which a run from the plain classes never reads.
for theme in ("atlantafx/base/theme/cupertino-light.bss", "atlantafx/base/theme/cupertino-dark.bss",
              "com/mirada/styles/*.bss",
              # The Editora themes' sheets, read only at a UI zoom other than 100 % or with no .bss.
              "com/mirada/styles/editora-light.css", "com/mirada/styles/editora-dark.css",
              "com/mirada/styles/editora-roles.css"):
    if theme not in globs:
        resources.append({"glob": theme})
data["resources"] = resources
json.dump(data, open(path, "w"), indent=2)
PY
echo "metadata in $out:"
ls -la "$out"
