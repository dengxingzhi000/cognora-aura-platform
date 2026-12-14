# Deployment Rollback Runbook

Applies to the services deployed by `.github/workflows/maven-build.yml`
(`deploy-dev` / `deploy-prod`) and to the release images published by
`.github/workflows/release-docker.yml`.

## Decide the target first

| Situation | Roll back to | How |
|-----------|--------------|-----|
| Bad production rollout (crash-loop, readiness failing) | previous ReplicaSet | `kubectl rollout undo` |
| Bad release that must be replaced everywhere | previous `vX.Y.Z` image | `kubectl set image ...:<previous tag>` |
| Config / secret regression | previous ConfigMap / Secret revision | re-apply the previous manifest |

Never delete a published tag or rewrite a release: tags are immutable. Pull the
release out of circulation by marking it as a pre-release (step 3).

## 1. Kubernetes-level rollback (fastest)

```bash
# platform-auth, platform-gateway and platform-system are the services deploy-prod rolls
kubectl rollout undo deployment/platform-auth -n scm-prod
kubectl rollout undo deployment/platform-gateway -n scm-prod
kubectl rollout undo deployment/platform-system -n scm-prod

# or pin a specific revision
kubectl rollout undo deployment/platform-auth -n scm-prod --to-revision=3

# verify
kubectl rollout status deployment/platform-auth -n scm-prod
kubectl get pods -n scm-prod -l app=platform-auth
```

## 2. Release-level rollback (previous GHCR tag)

```bash
# 1. Find the previous good release (newest first)
gh release list --limit 5

# 2. Verify the image you are about to deploy was built by this repo
gh attestation verify \
  oci://ghcr.io/<owner>/cognora-aura-platform/platform-auth:v2.5.0 \
  --repo <owner>/<repo>

# 3. Point the deployments at the previous tag
kubectl set image deployment/platform-auth \
  platform-auth=ghcr.io/<owner>/cognora-aura-platform/platform-auth:v2.5.0 -n scm-prod
kubectl set image deployment/platform-gateway \
  platform-gateway=ghcr.io/<owner>/cognora-aura-platform/platform-gateway:v2.5.0 -n scm-prod
kubectl set image deployment/platform-system \
  platform-system=ghcr.io/<owner>/cognora-aura-platform/platform-system:v2.5.0 -n scm-prod

kubectl rollout status deployment/platform-auth -n scm-prod
kubectl rollout status deployment/platform-gateway -n scm-prod
kubectl rollout status deployment/platform-system -n scm-prod
```

The `release-manifest.txt` attached to that release lists the exact
`service@sha256:...` digests, so you can pin a digest instead of a tag:

```bash
kubectl set image deployment/platform-auth \
  platform-auth=ghcr.io/<owner>/cognora-aura-platform/platform-auth@sha256:<digest> -n scm-prod
```

## 3. Take the bad release out of circulation

```bash
# Mark it as a pre-release so "Latest" points at the previous good release,
# and say why in the title. Do not delete the tag.
gh release edit v2.6.0 --prerelease --title "v2.6.0 (rolled back)"
```

Then open an issue with the failure evidence and fix forward on `master`
(a new patch release, e.g. `v2.6.1`).

## 4. Code-level rollback (slowest: revert + redeploy)

1. Revert the offending merge commit on `master`.
2. Push: CI on `master` rebuilds and `deploy-prod` rolls the `master-<sha>`
   images through the `production` environment approval.
3. Confirm with the same verification as step 5.

## 5. Post-rollback verification (required)

- [ ] `kubectl rollout status` reports success for every rolled deployment.
- [ ] Pods are `Ready` and restart counts stop increasing.
- [ ] Health endpoints answer: gateway, auth and system `/actuator/health` → `UP`.
- [ ] Error rate and p95 latency are back to the pre-release baseline (Grafana).
- [ ] A smoke request through the gateway succeeds end to end.

## 6. Record the rollback

Add to the incident ticket:

- the bad tag and the tag/digest rolled back to (from `release-manifest.txt`);
- the exact commands run and who ran them;
- verification output (rollout status, health, dashboard links);
- the follow-up issue and the patch version that will carry the fix.
