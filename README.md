# ExpMerge

A Paper/Spigot plugin that merges nearby experience orbs into a single orb without changing the total XP.
Version 2.0 is a full rewrite of the original 1.1 plugin, with the same configuration keys plus a lot more control.

## Features

- **Three grouping modes** — `RADIUS` (default, nearby orbs), `CHUNK` (same chunk) and `WORLD` (whole world).
- **Total XP is always preserved** — the group's XP is written to the largest orb, every other orb is removed.
- **Pull animation** — orbs fly towards the target orb before being absorbed (`enable-animation`, `animation-speed`).
  Animations are force-finished on shutdown, so no XP is lost when the server stops.
- **Watchdog friendly** — each scan has a group budget and a time budget (`max-groups-per-cycle`, `max-millis-per-cycle`),
  so a tick is never blocked by thousands of orbs. Worlds without players can be skipped.
- **World filtering** — `enabled-worlds` whitelist and `disabled-worlds` blacklist.
- **Orb filtering** — ignore orbs below/above an XP range and orbs with a custom name (tagged by other plugins).
- **Big value support** — totals above `max-single-orb-exp` (default 32767, the vanilla per-orb limit) are split into
  additional orbs at the same position instead of being clamped.
- **Feedback** — configurable particles and sound (`merge-effect: NONE / PARTICLE / SOUND / BOTH`) plus an action bar
  message for nearby players.
- **Statistics** — session counters and lifetime totals persisted in `stats.yml`.
- **Commands and permissions** — `/xpm reload|stats|merge|toggle|status|help`, permission `expmerge.admin`.
- **Localisation** — Chinese and English messages, `language: zh / en / auto`.

## Commands

| Command | Description |
| --- | --- |
| `/xpm reload` | Reload `config.yml` and the language file, rebuild the tasks |
| `/xpm stats` | Session and lifetime merge statistics |
| `/xpm merge [world]` | Run one merge immediately (all worlds or one world) |
| `/xpm toggle` | Pause / resume automatic merging at runtime |
| `/xpm status` | Current mode, radius, interval, last scan time, running animations |
| `/xpm help` | Command list |

Aliases: `/expmerge`, `/xpmerge`.

## Configuration

The configuration is fully commented in `config.yml`. Main keys:

| Key | Default | Description |
| --- | --- | --- |
| `merge-mode` | `RADIUS` | `RADIUS`, `CHUNK` or `WORLD` |
| `merge-radius` | `5.0` | Grouping distance in blocks |
| `min-orbs` | `2` | Minimum orbs per merged group |
| `min-orb-exp` / `max-orb-exp` | `1` / `0` | XP range of orbs that may be merged (`0` = no upper limit) |
| `max-group-size` | `128` | Maximum orbs in one group |
| `max-groups-per-cycle` | `200` | Maximum merges per scan |
| `max-millis-per-cycle` | `8` | Maximum time per scan in milliseconds |
| `check-interval` | `20` | Scan interval in ticks |
| `skip-empty-worlds` | `true` | Skip worlds without players |
| `enabled-worlds` / `disabled-worlds` | `[]` | World whitelist / blacklist |
| `enable-animation` / `animation-speed` | `true` / `0.2` | Pull animation and its speed |
| `max-animation-tick` | `60` | Give up the animation after this many ticks |
| `max-single-orb-exp` | `32767` | Split bigger totals into several orbs (`0` = never split) |
| `merge-effect` | `PARTICLE` | `NONE`, `PARTICLE`, `SOUND`, `BOTH` |
| `ignore-custom-name` | `true` | Skip orbs renamed by other plugins |
| `notify-player` / `notify-message` | `true` / `&b+{exp} XP` | Action bar feedback |
| `language` | `zh` | `zh`, `en` or `auto` |

Existing 1.1 configurations keep working: `merge-radius`, `enable-animation`, `animation-speed`, `check-interval`
and `reload-message` are read with the same names.

## Installation

1. Drop `ExpMerge.jar` into `plugins/`.
2. Start the server once to generate `plugins/ExpMerge/config.yml`.
3. Edit the configuration and run `/xpm reload`.

Paper 1.21.x is required (`api-version: 1.21`). Folia is not supported.

## Build

```bash
mvn package
```

The jar is written to `target/ExpMerge.jar`. Java 21 and Paper API 1.21.8 are used.

## License

MIT
