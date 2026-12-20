# WCSMP Companions

Client-side companion renderer for We Create SMP (NeoForge 1.21.1). The mod uses GeckoLib to render the active, server-authored companion next to each visible player.

## How it works

1. Every 30 seconds the client calls the public YingID route `GET /api/v1/cosmetics/players/{keycloak-user-uuid}`.
2. If the response contains an active published `companion`, the client downloads its `.geo.json`, `.animation.json`, and `.png` assets from the URLs in that response.
3. Assets are cached in the instance's `config/wcsmpcompanions` directory and exposed through a runtime resource pack.
4. A GeckoLib entity follows the owning player using the companion's server-provided offset and scale.

The mod never sends a Discord, YingID, or bearer token. It only reads the public player cosmetics endpoint. A missing endpoint, missing companion, or failed asset download is treated as an optional cosmetic failure and does not prevent joining a world.

## Backend contract

The companion catalogue is published by the YingID/Wabbanode API at:

`http://168.119.83.90:25598/api/v1/cosmetics/players/{uuid}`

The `companion` object must contain `uuid`, `model.url`, `texture.url`, and optionally `animation.url`, `offset`, and `scale`. The public companion catalogue is available at `/api/v1/client/companions.json`. The server remains the authority for which companion is active; this client does not equip or modify cosmetics.

## Development

```powershell
.\gradlew.bat build
```

The output jar is in `build/libs`. NeoForge 21.1.227, Minecraft 1.21.1, and GeckoLib 4.7.3 are used by the project.

## License

MIT
