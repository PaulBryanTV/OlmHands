# Olm Gloves

A RuneLite plugin that puts black/grey camo fingerless gym gloves on the Great Olm's claws in the Chambers of Xeric. Visual only: nothing is sent to the server, and only the person running the plugin sees the gloves.

## How it works

The plugin doesn't attach a separate glove model, because a separate model can't bend with Olm's fingers. Instead it **recolours the claw model's own faces**:

1. When a claw spawns, the plugin loads the claw's rest-pose model from the game cache. It measures the claw (wrist → fingertips, across the knuckles, palm → back) and assigns each face a glove zone: strap, back, camo panel, white accent, palm, trim, or bare fingertip.
2. It paints those faces with the glove colours. The lighting the game baked into the model is kept, so the glove is still shaded.
3. Animation only moves vertices and never renumbers faces, so the glove stays on through clenching, slams, crystal/flame/lightning tells and the death animation.

The original colours are restored when you turn the plugin off or change a setting.

## Running it (development client)

1. Install IntelliJ IDEA (Community is fine) and JDK 11 or newer.
2. Open this folder in IntelliJ as a Gradle project.
3. Run `OlmGlovesPluginTest` (in `src/test/java`). This starts RuneLite with the plugin loaded, in developer mode.
4. Log in, go to the plugin's settings, and enable **Olm Gloves**.

To use it in the normal RuneLite client, submit it to the Plugin Hub (https://github.com/runelite/plugin-hub).

## First-time tuning

The plugin guesses which end of the claw is the fingertips and which side is the back of the hand. If something looks off, turn on **Debug zones**. Each zone then gets a loud colour:

| Colour  | Zone                          |
|---------|-------------------------------|
| cyan    | wrist strap                   |
| red     | strap tab                     |
| blue    | back of hand                  |
| green   | grey camo panels              |
| yellow  | light camo panels             |
| white   | logo / slashes                |
| magenta | palm                          |
| orange  | trim (finger holes, stitching)|
| unchanged | bare fingertips             |

Then adjust these settings:

- **Fingertip end**: set to FLIPPED if the strap ends up on the fingers.
- **Swap back/palm**: tick this if the camo is underneath.
- **Bare fingertips** / **Wrist strap**: change how far the glove reaches.

All the colours can be changed in the **Colours** section.

## Notes

- During the few frames when the claws rise or sink between phases, the game shows them as scenery objects instead of NPCs, so they appear briefly without gloves.
- This only edits colours, which the standard and GPU renderers read every frame. HD plugins that keep their own model cache (e.g. 117 HD) might not pick up the change.

BSD-2-Clause licensed (see LICENSE).
