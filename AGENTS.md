## Agent skills

### Issue tracker

Issues and specs are tracked in GitHub Issues for `schaefer-peter/runalyze-mcp-sync`. See `docs/agents/issue-tracker.md`.

### Triage labels

The five canonical triage roles use their default label names. See `docs/agents/triage-labels.md`.

### Domain docs

Single-context domain documentation at the repo root (`GLOSSARY.md`, `docs/adr/`). See `docs/agents/domain.md`.

## GitHub Project board

The repository's GitHub Project board is project #1 (`runalyze-mcp-sync`) owned by `schaefer-peter`. Its Kanban columns are the single-select `Status` field options: `Todo`, `ready-for-human`, `ready-for-agent`, `In Progress`, `Done`.

When an agent starts work on a `ready-for-agent` issue, it must claim the issue and move the project item to `In Progress` before making changes:

1. Assign the issue to yourself:

   ```bash
   gh issue edit <issue-number> --repo schaefer-peter/runalyze-mcp-sync --add-assignee @me
   ```

2. Resolve the project item ID:

   ```bash
   ITEM_ID=$(gh project item-list 1 --owner schaefer-peter --limit 100 --format json \
     --jq '.items[] | select(.content.number == <issue-number>) | .id')
   ```

3. Set `Status` to `In Progress`:

   ```bash
   gh project item-edit \
     --project-id PVT_kwHOBKA5XM4BxkXX \
     --id "$ITEM_ID" \
     --field-id PVTSSF_lAHOBKA5XM4BxkXXzhvb4pY \
     --single-select-option-id 47fc9ee4
   ```

   Option IDs can be checked with `gh project field-list 1 --owner schaefer-peter --format json`.

If an agent stops without delivering a PR, it must remove itself as assignee and move the item back to `ready-for-agent` (option `9442ee3d`). Do not leave tickets in `In Progress` when no work is active. Linking a PR to the issue moves it to `In Progress` automatically; closing the issue moves it to `Done`.
