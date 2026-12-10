# Gem Mine – selected-account collection shortcut

The collection anchor cannot be obtained from the available game exports. The user explicitly requested a Gem Mine shortcut next to Sync and direct taps on the Gem Mine widget cell. This supersedes the earlier sync-only collection design: the user collects gems in Clash, chooses the account in Clash Timer Hub, and confirms the collection. No level, gem count, or boost duration is entered manually.

The local account JSON stores the collection timestamp and level/upgrade observations. Ordinary timestamped exports update those observations and the separate Clock Tower history, never the collection anchor. Production is estimated from rates for levels 1–10 and capped at the mine's capacity. Observed boost intervals are united, counted at 10x, clipped to collection and known production downtime. A level change preserves existing production. Unobserved activity between exports cannot be reconstructed reliably; real-game comparison is still required.

Gem Mine readiness alarms follow the existing independent category switch, advance-warning interval and completion setting. The alarm identity is collection-specific and duplicate notices within a collection cycle are suppressed.

No changes to Premium, advertising, billing, or production publishing.
