# Oxygen Monitor Telemetry

Booth C sensor `O2-BC3` stores a local reading every ten seconds and transmits alarms separately.

| Civil time | Oxygen |
|---|---:|
| 10:44:50 p.m. | 20.7% |
| 10:46:20 p.m. | 18.9% |
| 10:47:30 p.m. | 15.2% |
| 10:48:50 p.m. | 11.4% |
| 10:50:10 p.m. | 8.8% |
| 10:52:20 p.m. | 8.5% |
| 10:56:10 p.m. | purge begins; reading rises |
| 10:58:40 p.m. | 20.4% |

The low-oxygen alarm transmitted at 10:49:58 and was acknowledged by automation account `ENV-RULE`. The audible relay was muted after four seconds. No authorized maintenance ticket called for alarm suppression or a purge that night.

The sensor cannot distinguish whether oxygen was displaced by nitrogen, argon, or another nonreactive gas.
