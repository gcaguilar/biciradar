# Discovery Links

The homepage exposes machine-readable discovery resources through HTML links and the API catalog.

## Relations
- `api-catalog` -> `/.well-known/api-catalog`
- `describedby` -> `/llms.txt`
- `service-meta` -> `/.well-known/agent-skills/index.json`
- `service-meta` -> `/.well-known/agent-card.json`
- `alternate` Markdown -> `/index.md`

## Notes
- HTML remains the default browser response.
- The API catalog at `/.well-known/api-catalog` lists the discovery targets for agents.
