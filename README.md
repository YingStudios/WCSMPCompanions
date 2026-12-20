# WCSMP Cosmetics

WCSMP Cosmetics is the client-side integration mod for Minecraft 1.21.1 on
NeoForge. It connects the pinned `skinsandcapes` renderer to the public WCSMP
cosmetics API.

The renderer performs the skin and cape texture work. This mod only creates and
maintains its source configuration:

- UUID lookup: `/api/v1/cosmetics/players/{uuid_dashed}`
- Name fallback: `/api/v1/cosmetics/players/by-name/{nickname}`
- JSON fields: `skin.url` and `cape.url`
- Skin model: `skin.model` (`default` or `slim`)

No Discord token, YingID access token, launcher session, or Minecraft account
credential is sent to the public cosmetics endpoint. The public response is
limited to the currently published appearance for a player.

## Installation

Install both client jars in the instance's `minecraft/mods` directory:

1. `wcsmpcosmetics-0.1.1.jar` from this project
2. The pinned WCSMP `skinsandcapes-mc1.21.1-1.0.0.jar`

On first client setup, the bridge creates `config/wcsmpcosmetics.json` and
generates `config/skinsandcapes.json`. Existing enable/disable and animation
flags are preserved. To use another API host, edit `apiBaseUrl` in
`wcsmpcosmetics.json`; it must be an `http://` or `https://` URL.

The default API base is the WCSMP Wabbanode service:

```text
http://168.119.83.90:25598
```

This mod is client-side only and is not a server authentication mechanism.

## Build

Requires JDK 21 and uses the NeoForge 21.1.227 userdev toolchain:

```powershell
.\gradlew.bat build
```

The output jar is under `build/libs/`.
