# Display refinement acceptance

Desktop frontend regression tests cover invalid custom-date drafts, saved automatic typography, theme preview selection, and repeated right-slide carousel wraparound. Run `npm test` and `npm run build` from `desktop/` to repeat the tests, TypeScript checks and production build.

Both Web and desktop frontend passed 816 real Chrome layout cases each across 12 clock themes and 5 calendar themes, eight viewport sizes, three UI languages, and system/Lora fonts. Repeat the desktop matrix at `desktop/tests/browser-acceptance.html`. These bounds checks cover the listed cases, not arbitrary imported fonts or unlimited text. Native window and notification behavior is validated separately by platform smoke checks.

The desktop window and package icons are in `desktop/src-tauri/icons/`, including the Windows ICO and macOS ICNS files.
