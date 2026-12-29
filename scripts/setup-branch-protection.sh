#!/usr/bin/env bash
# Enables branch protection for the main branch via the GitHub REST API.
#
# Requires the GitHub CLI (gh) authenticated with an account that has admin
# permissions on the repository. Branch protection and rulesets for private
# repositories require GitHub Pro (or a public repository).
#
# Usage: ./scripts/setup-branch-protection.sh [owner/repo]

set -euo pipefail

repo="${1:-$(gh repo view --json nameWithOwner -q .nameWithOwner)}"
branch="main"

echo "Configuring branch protection for ${repo}:${branch} ..."

gh api --method PUT "repos/${repo}/branches/${branch}/protection" --input - <<'EOF'
{
  "required_status_checks": {
    "strict": true,
    "contexts": ["JUnit tests", "Checkstyle", "SpotBugs", "build"]
  },
  "enforce_admins": true,
  "required_pull_request_reviews": {
    "dismiss_stale_reviews": true,
    "require_code_owner_reviews": false,
    "required_approving_review_count": 0
  },
  "restrictions": null,
  "required_linear_history": false,
  "allow_force_pushes": false,
  "allow_deletions": false,
  "block_creations": false,
  "required_conversation_resolution": false,
  "lock_branch": false,
  "allow_fork_syncing": false
}
EOF

echo "Branch protection enabled for ${repo}:${branch}."
