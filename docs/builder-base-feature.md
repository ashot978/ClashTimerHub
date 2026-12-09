# Builder Base extension (work in progress)

## Agreed behavior
- One configurable widget, with independent Home Village (Builders, Helpers, Research, Pets) and Builder Base (Builders, Research, Clock Tower, Gem Mine) visibility. Each widget has its own account selection (one, selected, or all).
- Combined view uses the existing design twice, Home Village first, Builder Base second; no additional village headings in the widget. With sufficient launcher space, the two village blocks should have roughly twice the existing total height, keeping the width and style. Hiding a category frees space. A hidden category cannot win the shortest-timer highlight or affect the visible ready count.
- Account details expose all available information. Widget visibility and notification preferences are independent. Eight distinct notification categories, including village-specific builders and research.
- The in-game JSON export can contain buildings2, traps2, heroes2, units2, boosts.clocktower_boost and boosts.clocktower_cooldown. Validate actual exports from different accounts and levels before interpreting absent keys as available. Use export timestamp, reject stale input, distinguish cooldown from boost; only a newly observed activation may contribute additional production once.
- Gem Mine level, default capacity/rate and estimated fill time are level-specific. Collection is a separate manual action per account. A normal JSON import never resets the collection timer. Keep the chosen early-warning margin on level changes. Account for confirmed boost intervals only, clipped to collection and production downtime; no assumption of daily activation. A Gem Mine upgrade stops production. Unknown/uncollected mine is not an authoritative live fill measurement.
- Clock Tower readiness alerts and Gem Mine collection reminders can be independently switched off. Repeated JSON imports never duplicate boosts or alerts. Existing account settings, data, and Home Village widget defaults must survive the update.

## Implemented by the initial commit
Home Village All Timers category visibility, visibility-aware highlight and ready priority, and separate notification switches for current Home Village upgrade categories. Independent future notification keys are reserved for all eight categories. The Builder Base data pipeline, widgets and alerts and Home Village helper reminders are not yet implemented. No production release from this branch.

## Verification to complete
Actual Builder Base exports before/during/after a boost, duplicate/stale imports, multiple accounts, collection while boosting, level changes and paused production, notification on/off and widget filtering independent, Android Fold and smaller launcher layouts, signed test build.
