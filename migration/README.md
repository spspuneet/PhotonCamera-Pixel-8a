# Resurrected PhotonCamera migration

The branch is a bootstrap until the upstream source import completes. The pinned base is eszdman/PhotonCamera v0.9827815 (`22a111684e0ca3e5fcfbbe10a33475acfa8b4e6d`). The optimization patch contains the changes, regression test and migration notes. The import replaces only this branch's working tree; main and other branches remain unchanged. Run the following from a clean, authenticated checkout of this branch with Git identity configured:

```bash
set -euo pipefail
branch=pixel8a-eszdman-0.9827815
upstream=22a111684e0ca3e5fcfbbe10a33475acfa8b4e6d
patch=$(mktemp)
trap 'rm -f "$patch"' EXIT
git show HEAD:migration/eszdman-pixel8a-v1.patch > "$patch"
bootstrap=$(git rev-parse HEAD)
git fetch --depth=1 https://github.com/eszdman/PhotonCamera.git refs/tags/v0.9827815
test "$(git rev-parse FETCH_HEAD^{commit})" = "$upstream"
git checkout --detach "$upstream"
git am "$patch"
git merge -s ours --allow-unrelated-histories "$bootstrap" -m 'Import pinned eszdman release as independent Pixel 8a source base'
git push origin HEAD:refs/heads/$branch
```

No force push is needed. The branch remains a fast-forward descendant of the bootstrap, while the source tree and first parent follow the resurrected upstream.
