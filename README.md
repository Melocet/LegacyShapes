# LegacyShapes

Fixes for Minecraft 1.7 and 1.8 players on a modern Paper server that lets them in with ViaVersion,
ViaBackwards and ViaRewind. It works whether Via runs on the Paper server itself or on a Velocity proxy
in front of it.

[ViaRewind-Legacy-Support](https://github.com/ViaVersion/ViaRewind-Legacy-Support) does much the same,
but only when ViaRewind is on the same server. Most networks run Via on the proxy, and that is the setup
LegacyShapes was made for.

## Fixes

| Setting | Clients | What it does |
| --- | --- | --- |
| `ladder`, `lily-pad`, `carpet` | all | 1.8 collision shapes, so old clients aren't pulled back on them |
| `candle` | all | Candles (cocoa pods on old clients) get no collision |
| `wall` | all | Wall posts as wide as an old client's straight wall, so walking along one isn't pulled back |
| `extinguish-fire` | before 1.16 | Hitting the block under a fire puts the fire out instead of breaking the block |
| `sounds` | 1.8 and older | Block place, item pickup and experience pickup sounds |
| `brewing` | 1.8 and older | Blaze powder fuel by right-clicking the brewing stand, left-click takes it back |
| `enchanting` | 1.7 | Lapis goes into the enchanting table while it is open |
| `slime-bounce` | 1.7 | Bouncing on slime blocks |
| `elytra` | 1.8 and older | Elytra gliding |

The shape fixes apply to everyone: newer clients hit their own, bigger shape first, so nothing changes
for them. The other fixes only touch players whose client is old enough.

Everything is on by default in `plugins/LegacyShapes/config.yml`; changes need a restart.

## Installing

One jar for both Paper and Velocity. Needs Java 21 and Paper 1.21 or newer (tested on 26.4).

- **Via on the Paper server:** put LegacyShapes in that server's `plugins` folder.
- **Via on a Velocity proxy:** put LegacyShapes in the `plugins` folder of the proxy **and** of every
  Paper server behind it. The server only sees the version Via translates to, so the proxy tells it
  each player's real client version (on the `legacyshapes:client` channel; players can't send on it
  themselves). Without the proxy part only the shape fixes work.

`/legacyshapes` (permission `legacyshapes.admin`, ops by default) lists the online players with their
client version and where it came from.

## Building

`bash build.sh` writes `LegacyShapes-<version>.jar`. It compiles against a Paper server folder that has
been started once (Paper unpacks its libraries there) and a Velocity jar; set `PAPER`, `VELOCITY` and
`JDK` (the JDK's `bin` folder) to yours.

## Metrics

On Paper, LegacyShapes sends anonymous usage numbers (server count, versions) to [bStats](https://bstats.org). Turn it off for every plugin with `enabled: false` in `plugins/bStats/config.yml`.

## License

GPL-3.0 (see `LICENSE`). Parts are adapted from
[ViaRewind-Legacy-Support](https://github.com/ViaVersion/ViaRewind-Legacy-Support).
