#!/usr/bin/env bash
# Creates or updates the repository Actions policy that allows the
# pull_request_target event for .github/workflows/ai-review.yml.
#
# Since December 2026, GitHub blocks pull_request_target by default in public
# repositories unless an Actions event policy explicitly allows it. The policy
# is scoped to the AI review workflow only. That workflow checks out the base
# commit and never executes code from the pull request.
#
# Requires the GitHub CLI (gh) authenticated with repository admin permissions.
#
# Usage: ./scripts/setup-actions-policy.sh [owner/repo]

set -euo pipefail

repo="${1:-$(gh repo view --json nameWithOwner -q .nameWithOwner)}"
policy_name="Allow AI code review pull_request_target"

payload="$(cat <<'EOF'
{
  "name": "Allow AI code review pull_request_target",
  "enforcement": "active",
  "conditions": {
    "workflow_path": {
      "include": [".github/workflows/ai-review.yml"],
      "exclude": []
    }
  },
  "rules": [
    {
      "type": "restrict_action_events",
      "parameters": {
        "allowed_events": ["pull_request_target"]
      }
    }
  ]
}
EOF
)"

existing_id="$(gh api "repos/${repo}/actions/policies" --paginate \
  --jq ".policies[] | select(.name == \"${policy_name}\") | .id" | head -n 1)"

if [[ -n "${existing_id}" ]]; then
  echo "Updating existing Actions policy ${existing_id} for ${repo} ..."
  printf '%s\n' "${payload}" | gh api --method PUT "repos/${repo}/actions/policies/${existing_id}" --input -
else
  echo "Creating Actions policy for ${repo} ..."
  printf '%s\n' "${payload}" | gh api --method POST "repos/${repo}/actions/policies" --input -
fi
