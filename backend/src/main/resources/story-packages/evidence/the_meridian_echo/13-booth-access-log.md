# Booth C Access Log

Raw controller events from reader `DR-BC3`:

| Controller display | Credential | Event |
|---|---|---|
| 10:48:40 p.m. | `S-2217 / OKAFOR, N.` | Entry granted |
| 10:48:44 p.m. | — | Door closed; occupied mode |
| 11:15:39 p.m. | `MECH-OVERRIDE / PRICE, K.` | Mechanical opening |

There is no exit event between them. Booth C logs the internal release bar, so a normal departure should appear.

The controller had not synchronized successfully since 2:00 a.m. A warning reads `NTP HOLDOVER`, but this export does not calculate the offset. Credential `S-2217` is assigned to Nia Okafor. A reader event establishes use of a credential value; it does not by itself establish who physically presented it.
