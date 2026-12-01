# Architecture Decision Records

This directory contains Architecture Decision Records (ADRs) for Lighthouse
AAC. Each ADR captures a single decision that constrains future work, the
reasoning behind it, the alternatives that were rejected, and the reviewers
who signed off.

Reading order for new contributors:
1. [0001, Asset licensing](0001-asset-licensing.md)
2. [0002, No automatic telemetry](0002-no-automatic-telemetry.md)
3. [0003, Cold-start glow + onboarding](0003-cold-start-glow-and-onboarding.md)
4. [0004, TTS strategy](0004-tts-strategy.md)
5. [0005, Isar schema versioning](0005-isar-schema-versioning.md)
6. [0006, Thompson sampler + glow architecture](0006-thompson-sampler-and-glow-architecture.md)
7. [0007, Android toolchain + Isar community fork](0007-android-toolchain-and-isar-community.md)
8. [0008, Localization + launch languages (en, ar, es)](0008-localization-and-launch-languages.md)
9. [0009, Sub-boards, home restructure, cross-board scoping](0009-sub-boards-and-cross-board-scoping.md)
10. [0010, Sentence bar](0010-sentence-bar.md)
11. [0011, Semantic glow boost](0011-semantic-glow-boost.md)
12. [0012, Custom buttons](0012-custom-buttons.md)
13. [0013, Home favourites](0013-home-favourites.md)
14. [0014, Parent layout arrangement + drag-to-favourite](0014-parent-layout-arrangement-and-drag-to-favourite.md)
15. [0015, Offline vocabulary-pack sharing](0015-offline-vocabulary-pack-sharing.md)
16. [0016, Location-permission scope and timing](0016-location-permission-scope-and-timing.md)
17. [0017, OTA content updates](0017-ota-content-updates.md)
18. [0018, In-app feedback form](0018-in-app-feedback-form.md)
19. [0019, Board editor direct manipulation](0019-board-editor-direct-manipulation.md)
20. [0020, Guided tour + first-use tips](0020-guided-tour-and-first-use-tips.md)
21. [0021, OTA eligibility by release version](0021-ota-eligibility-by-release-version.md)
22. [0022, Parent categories, colours, replacing tiles](0022-parent-categories-colours-and-replacing-tiles.md)
23. [0023, Copy setup to another device, delete shared boards](0023-copy-setup-to-another-device-and-delete-shared-boards.md)
24. [0024, Play age signals on launch (Android)](0024-play-age-signals-on-launch.md)

## Adding a new ADR

1. Number it `000N-kebab-case-title.md`, sequential, no gaps.
2. Status starts at `Proposed`, moves to `Accepted` once locked.
3. Include the `Reviewers` footer with reviewer names, roles, and dates.
4. Load-bearing decisions (architecture, hard-to-reverse, child-safety,
   brand/legal) get an independent second review before status moves
   to Accepted.
5. Update this README's reading order.

## Retiring an ADR

Don't delete superseded ADRs. Change status to `Superseded by NNNN`, link to
the new one, and keep the file. History matters.
