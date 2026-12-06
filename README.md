# LegacyShapes

Old-client fixes for a Paper 26.x server behind a Velocity proxy with ViaVersion, ViaBackwards and
ViaRewind, so 1.7 and 1.8 players can play properly.

The proxy's SplitNet sends each player's real client version to the server (SplitNetBridge stores it as
the `splitnet-protocol` metadata). The per-player fixes below read it; the shape fixes apply to everyone.

## Fixes

| Setting | Clients | What it does |
| --- | --- | --- |
| `ladder`, `lily-pad`, `carpet` | all | 1.8 collision shapes, so old clients aren't pulled back on them |
| `candle` | all | Candles (cocoa pods on old clients) get no collision |
| `extinguish-fire` | before 1.16 | Hitting the block under a fire puts the fire out instead of breaking the block |
| `sounds` | 1.8 and older | Block place, item pickup and experience pickup sounds |
| `brewing` | 1.8 and older | Blaze powder fuel by right-clicking the brewing stand, left-click takes it back |
| `enchanting` | 1.7 | Lapis goes into the enchanting table while it is open |
| `slime-bounce` | 1.7 | Bouncing on slime blocks |
| `elytra` | 1.8 and older | Elytra gliding |

Everything is on by default in `plugins/LegacyShapes/config.yml`; changes need a restart.

## Building

`bash build.sh` compiles against the libraries of a local Paper copy (`C:\we\s2test`) with the JDK in
`C:\we\jdk-25.0.4.1+1`, and writes `LegacyShapes-<version>.jar`.

## License

GPL-3.0 (see `LICENSE`). Parts are adapted from
[ViaRewind-Legacy-Support](https://github.com/ViaVersion/ViaRewind-Legacy-Support).
