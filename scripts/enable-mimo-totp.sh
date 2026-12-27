#!/usr/bin/env bash
# Run once in Google Cloud Shell using a project administrator account.
set -euo pipefail
project=mimo-240d6
url="https://identitytoolkit.googleapis.com/admin/v2/projects/$project/config"
api() {
  curl -fsS -H "Authorization: Bearer $(gcloud auth print-access-token)" \
    -H "X-Goog-User-Project: $project" -H 'Content-Type: application/json' "$@"
}
# Keep existing providers and never lower a mandatory policy.
payload=$(api "$url" | jq -ce '
  if .mfa.state == "MANDATORY" then error("MFA is mandatory, refusing to change policy") else
    {mfa: ((.mfa // {}) | .state = "ENABLED" |
      .providerConfigs = (((.providerConfigs // []) | map(select(.totpProviderConfig == null))) +
        [{state:"ENABLED",totpProviderConfig:{adjacentIntervals:1}}]))}
  end')
api -X PATCH "$url?updateMask=mfa" --data "$payload" >/dev/null
api "$url" | jq -e '.mfa.state == "ENABLED" and any(.mfa.providerConfigs[]?;
  .state == "ENABLED" and .totpProviderConfig.adjacentIntervals == 1)' >/dev/null
echo "Mimo: TOTP opcional confirmado no Firebase."
