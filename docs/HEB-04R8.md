# HEB-04R8 — integrate approved reference, visual acceptance pending

Base: 224e189f698393ecc9966794769f93ea27c81224; tree ec95ac980bf4218f90b4c985260ace8447f29433. R7 had 104 passing regressions and two screenshot timeouts (106 total).

The new home route uses the exact unretouched artwork crop (941×845), with the path and station labels preserved. Fixed stage names and locked badges are graphic artwork; accessible names and the active click region are real Compose semantics. Dynamic band, level scale, progress counts, category navigation and bottom navigation are live, never hardcoded from the reference. The progress route uses its intact reference crop. Light theme and large-text fallback remain.

Nine approved screen designs are archived alongside the home reference. Clean crops of city, sky, stone path, apple and navigation icons are used as local assets. The common dark backdrop alone gets a translucent charcoal gradient; route art, cards, and controls are not dimmed. R7 live welcome, placement, card, answer, microphone, dictionary, detail, progress and settings components are retained and styled using these resources. Existing six internal bands, actual three-choice recognition questions, ten-category palette, local data and speech engine preserved. Mockup-only settings, unsupported audio controls, and fake waveform are not implemented. The montage has limited per-screen resolution; the other screens are a code adaptation, not proven pixel-identical. No claim of visual acceptance until actual renders are inspected.

No APK assembly or merge. Run tests-only CI on the exact commit.

Visual capture repair: previous failure was at PixelCopy-backed captureToImage, not waiting for screen text. Capture the actual decor view on the UI thread with a native Bitmap canvas. Record both real assessment modes independent of planner order. Software canvas rendering can differ from hardware shadows on the A55; this is not final visual acceptance.
