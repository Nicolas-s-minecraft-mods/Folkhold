#!/usr/bin/env bash
# Make the files of the modpack of a published release for the site, with names that do not contain the version:
# - pack.toml, index.toml and the files of the index: the packwiz pack with the Folkhold jars of the release.
# - folkhold-instance.zip: a Prism Launcher instance that updates itself from pack.toml (see dev-instance.sh).
# - folkhold.mrpack: the .mrpack file of the release.
# The pack comes from modpack/ at the tag of the release and from the jars of the release. The script does not build
# the mods. Needs packwiz, gh and the tag of the release in the local repository (git fetch --tags).
#
# Usage: scripts/release-pack.sh <OWNER/NAME> <tag> <output folder> <URL of the output folder on the site>
set -euo pipefail

if [ $# -ne 4 ]; then
    echo "Usage: $0 <OWNER/NAME> <tag> <output folder> <URL of the output folder on the site>" >&2
    exit 2
fi

root="$(cd "$(dirname "$0")/.." && pwd)"
repo="$1"
tag="$2"
out="$(realpath -m "$3")"
url="${4%/}"

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
mkdir "$work/source" "$work/release"

# export-modpack.sh and dev-instance.sh read modpack/ and the jars from the folder of their own version.
git -C "$root" archive "refs/tags/$tag" modpack scripts | tar -x -C "$work/source"
gh release download "$tag" --repo "$repo" --dir "$work/release" --pattern 'folkhold_*.jar' --pattern '*.mrpack'
for jar in "$work"/release/folkhold_*.jar; do
    module="$(basename "$jar")"
    module="${module#folkhold_}"
    libs="$work/source/${module%%-*}/build/libs"
    mkdir -p "$libs"
    cp "$jar" "$libs/"
done

"$work/source/scripts/export-modpack.sh" "$work/export.mrpack" "${tag#v}" "$out"
"$work/source/scripts/dev-instance.sh" "$out/folkhold-instance.zip" "$url/pack.toml" Folkhold
cp "$work"/release/*.mrpack "$out/folkhold.mrpack"
echo "Pack of the release $tag written to $out"
