# Markdown Negotiation

When an agent sends `Accept: text/markdown` to the homepage path (`/`), the origin serves the
Spanish homepage Markdown representation generated at build time as `/index.md`.

## Response behavior
- `Content-Type: text/markdown; charset=utf-8`
- The same Markdown is available directly at `/index.md`.

## Scope
- Browsers still receive HTML by default.
- Negotiation is currently enabled for the homepage; other pages can be requested as HTML.
