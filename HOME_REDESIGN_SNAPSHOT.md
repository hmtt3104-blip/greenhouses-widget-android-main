# Home Redesign Snapshot

- Branch: `redesign/blue-cyan-ui`
- Baseline: `c60a5e12d518c44d8feacb891308988e4d075be6`
- Scope: only the Home screen presentation and its quick-action UI.
- Home UI: dark blue-cyan palette, compact 16dp cards, local semantic accents, no decorative illustrations.
- Quick actions: reusable native Compose physical button with 20ms press-in, spring release, elevation/scale/translation feedback, and light click haptic.
- Preserved: data, section order, command targets/actions, bottom navigation, and all non-Home screens.
- Verification: `assembleDebug` successful; changes remain uncommitted and were not installed or pushed.
