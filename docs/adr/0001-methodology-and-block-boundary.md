# ADR 0001: Methodology and block boundary

- Status: Accepted
- Date: 2026-12-30

## Context

The v1 service produces deterministic daily recommendations from the built-in provisional
default baseline, a hard weekly rhythm, schedule exceptions and readiness-driven dose
adjustments. Configurable training methodologies and multi-week training blocks are a
future capability. The boundary decisions for that future capability are recorded here so
v1 does not block a declarative, versioned approach later and so later changes do not
accidentally turn v1 into an ad-hoc methodology engine.

## Decision

- Methodologies will be versioned declarative definitions with validated schemas, session
  templates, phase parameters, and adjustment rules. The future execution engine is
  generic; individual methods are data.
- External videos and guides are curated once into versioned methodology definitions with
  provenance. The runtime never fetches YouTube or external sites and never uses an LLM to
  generate plans.
- A Block is a sport-specific, time-boxed instance of a pinned methodology version. It
  fills the weekly rhythm's sport slots and never replaces the rhythm.
- Multiple blocks may be active for different sports, at most one per sport. Starting a
  block pins its methodology version; changing the definition requires a new version and
  an explicit switch.
- Interactive requests such as "suggest a kettlebell alternative because the weather is
  bad" are future functionality. v1 only supports explicit sport substitution schedule
  exceptions.

## Consequences

- v1 does not implement configurable training methodologies, blocks, phases, athlete
  check-ins, alternative-session dialogues, notifications, or a web UI.
- The v1 default baseline remains an implicit provisional standard method, clearly marked
  as provisional, rather than a configurable methodology engine.
- Future methodology definitions must be data-driven, validated, versioned and serialisable
  as configuration/JSON; the weekly rhythm stays the hard scheduling constraint.
- Loading external guides at runtime or generating plans with an LLM would require a new
  ADR superseding this decision.
