# HEB-04R6 — raster artwork correction (partial)

Base: b3a83f855860dd89af7ec56e1c9c3a0d73e0d4c8; tree b7375260b8219644499b8405d5caeda385bf665a.

The dark home now uses the owner's supplied Jerusalem scene with the original illustrated stations, stone pathway, vegetation and lights. Raster crops are local WebP resources; old interface text and status badges were removed from the scene and live Compose text, status and the existing click handler are overlaid. A second crop from the welcome scene replaces the generic dark city background. The difficulty scale is continuous and still reports all six internal bands. The home spacing is tighter and the dark progress bar is linear, with real counts. Light and large-font/small-width fallback remain available. No navigation, learning, speech or data logic is changed.

Limitations: source raster is a small montage, not layered original artwork; retouched plaque regions and dark screen backdrop require device visual acceptance. This does not finish the separate welcome/name flow or redraw all ten screens/card illustrations. No APK build authorized. Run the existing integrated tests-only workflow against this exact commit. Visual approval remains open.
