# BlockRush

Block party event for Paper and Purpur, 1.21+ (Java 21). Stand on the right block before the floor drops. Last one standing wins.

![Floor in each stage](.github/floor.png)

## Setup

1. `/blockwand`, left click one corner of the floor, right click the other
2. `/blockwand out` to select an area that knocks players out (optional, lava works too)
3. `/blockevent addall`, or let players use `/blockevent join`
4. `/blockevent start`

## Commands

| Command | |
| --- | --- |
| `/blockevent join`, `leave` | Join or leave |
| `/blockevent start`, `stop`, `addall` | Run the event |
| `/blockevent stage <name\|auto>` | Difficulty, also mid game |
| `/blockevent time <seconds\|auto>` | Time per round, also mid game |
| `/blockevent setspectate`, `status`, `reload` | Host tools |

`blockrush.host` runs the event, `blockrush.play` joins it.

## Stages

| Key | |
| --- | --- |
| `from-round` | Round it starts at |
| `seconds` | Time to reach the block |
| `drop-seconds` | How long the floor stays gone |
| `blocks` | Different blocks on the floor |
| `group` | Most of the same block side by side |
| `lookalikes` | Allow wool and concrete of one colour together |

`ALL_WOOL` and `ALL_CONCRETE` add all 16 colours. `%player%` in `win-commands` is the winner.

## Build

`mvn package`
