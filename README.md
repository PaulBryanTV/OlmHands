# Olm Gloves

A RuneLite plugin that puts black/grey camo fingerless gym gloves on the Great Olm's claws in the Chambers of Xeric. Visual only: nothing is sent to the server, and only the person running the plugin sees the gloves.

## How it works

The claws you see in the fight are scenery objects. The claw NPCs are invisible hitboxes. Each claw object is two models merged together: the claw, then the rock or crystal around it.

The plugin doesn't attach a separate glove model, because a separate model can't bend with Olm's fingers. Instead it **recolours the claw model's own faces** using a fixed glove layout:

1. The layout (`ClawZones.java`) was generated offline from the game cache using each claw's skeleton: forearm, wrist, palm, knuckles and finger joints. It assigns every face of the claw a zone: wrist strap, strap tab, back of hand, camo panel, white accent, palm, trim, or bare (fingertips, forearm, and the spell-effect rings on the left claw).
2. When a claw object is in the scene, the plugin paints those faces in the glove colours. The lighting the game baked into the model is kept, so the glove is still shaded.
3. Animation only moves vertices and never renumbers faces, so the glove stays on through clenching, casting, rising and dying.

The original colours are restored when you turn the plugin off or change a setting. If a game update changes the claw models, the face counts stop matching. The plugin then logs a warning and leaves the claws alone instead of painting them wrong.

## Previewing without playing

`tools/` contains the scripts that read the claw models and animations from an OSRS cache and build `olm-gloves-preview.html`, a 3D viewer that plays the real animations with the gloves on. You can get a cache from https://archive.openrs2.org/caches.

## Running it (development client)

1. Install IntelliJ IDEA (Community is fine) and JDK 11 or newer.
2. Open this folder in IntelliJ as a Gradle project.
3. Run `OlmGlovesPluginTest` (in `src/test/java`). This starts RuneLite with the plugin loaded, in developer mode.
4. Log in, go to the plugin's settings, and enable **Olm Gloves**.

To use it in the normal RuneLite client, submit it to the Plugin Hub (https://github.com/runelite/plugin-hub).

## Settings

- **Colours**: base, palm, camo panels, light panels and accents. The defaults match black/grey camo gym gloves.
- **Camo pattern**: turn off for a plain glove.
- **Debug zones**: paints each zone a loud colour, to check how the glove sits.

## Notes

- This only edits colours, which the standard and GPU renderers read every frame. HD plugins that keep their own model cache (e.g. 117 HD) might not pick up the change.

BSD-2-Clause licensed (see LICENSE).
