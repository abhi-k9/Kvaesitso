# Upstream review through v1.42.1

Reviewed all 36 commits on upstream main after the December 3 review, from
`025352697` through `6f14a0d04`. The fork started at `c3dbb769e`
(`v1.41.0-fork.46`). [Upstream comparison](https://github.com/MM2-0/Kvaesitso/compare/025352697...6f14a0d04)

| Upstream changes | Decision for the fork |
| --- | --- |
| Weather and location (`c80e07691`, `e9cbd6e4c`, `e1c80ad18`) | Ported bounded waits, independent provider registration and serialized refreshes. Retained fused and passive last-known fixes. The worker checks the request again in the DataStore transaction before marking forecasts fresh. |
| Release resource shrinking (`fce982dcd`, `4cb0ffde7`) | Kept the dynamically named MET Norway and OpenWeatherMap resources in optimized builds. |
| Assistant scrolling (`aa8c73b49`) | Moved list position into the Compose instance and exposed its scroll edges to the scaffold. This also works with the fork’s existing dismissal gesture. |
| Slovak and Vietnamese | Integrated strings, plurals, units and plugin permission labels with matching default resources. Translation credits go to maia-kitty and Nguyễn Huỳnh Anh Khoa. The Czech additions only label the deferred hold-to-close interaction. |
| Activity aliases and key repair (`d0929c062`, `aa6fd60bf`, `0d1d66cd2`, `6647198fd`) | Deferred the identity change. The fork stores the concrete component in the app key and migrates single-activity replacements, including custom attributes. Adopting a shared alias identity requires testing collisions with existing folder membership, pins and launch history, including restored backups. |
| Package events, favorites and icons (`e33148e65`, `4652e5d71`, `46bf43671`, `8264c7041`, `badf6d026`) | Deferred the shared event bus and repository rewrites. The fork already evicts icons on package changes and re-resolves private-profile favorites on lock transitions. Revisit general package-driven favorite reloads with tests for updates while the drawer is open and for the fork’s recent and frequent groups. |
| Forced themed icons (`4041cb02c`, `c5aa382d6`, `ca70674bb`) | Deferred the new rendering path and its follow-ups. It analyzes foreground and background layers and allocates temporary bitmaps during rendering. Compare icon contrast and allocations on a populated drawer before adopting it. |
| Upstream release metadata (`04643d1e4`, `6f14a0d04`) | The fork builds and versions its own releases. These selected ports retain its existing version prefix. |

The [previous review](upstream-review-2026-12-03.md) records the earlier SDK, app-lock and gesture decisions.
