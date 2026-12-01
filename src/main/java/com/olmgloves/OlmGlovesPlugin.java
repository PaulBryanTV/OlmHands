package com.olmgloves;

import com.google.inject.Provides;
import java.awt.Color;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameObject;
import net.runelite.api.JagexColor;
import net.runelite.api.Model;
import net.runelite.api.Renderable;
import net.runelite.api.Scene;
import net.runelite.api.Tile;
import net.runelite.api.WorldView;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.GameObjectDespawned;
import net.runelite.api.events.GameObjectSpawned;
import net.runelite.api.gameval.ObjectID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;

/**
 * Puts fingerless gym gloves on the Great Olm's claws.
 *
 * The claws you see are scenery objects (the claw NPCs are invisible
 * hitboxes). This recolours the claw model's own faces rather than adding a
 * separate glove model, so every animation - clenching, casting, rising,
 * dying - plays normally with the glove bending along with the fingers.
 *
 * Purely client-side: nothing is sent to the server and only you see it.
 */
@Slf4j
@PluginDescriptor(
	name = "Olm Gloves",
	description = "Puts fingerless gym gloves on the Great Olm's claws (visual only)",
	tags = {"cox", "raids", "olm", "cosmetic", "recolor", "gloves"}
)
public class OlmGlovesPlugin extends Plugin
{
	private static final Map<Integer, ClawZones> CLAW_OBJECTS = Map.of(
		ObjectID.OLM_HAND_LEFT_SPAWNING, ClawZones.LEFT,
		ObjectID.OLM_HAND_LEFT, ClawZones.LEFT,
		ObjectID.OLM_HAND_RIGHT_SPAWNING, ClawZones.RIGHT,
		ObjectID.OLM_HAND_RIGHT, ClawZones.RIGHT
	);

	// Loud colours for the "Debug zones" option, indexed by GloveZone
	private static final int[] DEBUG_RGB = {
		0,        // BARE (unused)
		0x2060FF, // BASE: blue
		0x20C040, // PANEL: green
		0xFFE020, // HIGHLIGHT: yellow
		0xFFFFFF, // ACCENT: white
		0xE020E0, // PALM: magenta
		0xFF8000, // TRIM: orange
		0x00E0E0, // CUFF: cyan
		0xFF2020, // CUFF_TAB: red
	};

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private OlmGlovesConfig config;

	/** Claw objects currently in the scene. */
	private final Map<GameObject, ClawZones> claws = new HashMap<>();

	/**
	 * Colour arrays we've already painted, keyed by identity, with a copy of
	 * the original values so we can undo it. Animation frames share colour
	 * arrays with the cached base model, so painting once sticks until the
	 * client evicts that model from its cache - after which we just repaint.
	 */
	private final Map<int[], Original> painted = new WeakHashMap<>();

	private short[] zoneHsl;
	private boolean warnedMismatch;

	private static final class Original
	{
		// The face colour 1 array is the map key; holding it here would stop
		// the WeakHashMap ever letting go of it, so it's passed back on restore.
		final int[] c2, c3;
		final int[] c1Copy, c2Copy, c3Copy;

		Original(int[] c1, int[] c2, int[] c3)
		{
			this.c2 = c2;
			this.c3 = c3;
			c1Copy = c1.clone();
			c2Copy = c2.clone();
			c3Copy = c3.clone();
		}

		void restore(int[] c1)
		{
			System.arraycopy(c1Copy, 0, c1, 0, c1.length);
			System.arraycopy(c2Copy, 0, c2, 0, c2.length);
			System.arraycopy(c3Copy, 0, c3, 0, c3.length);
		}
	}

	@Provides
	OlmGlovesConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(OlmGlovesConfig.class);
	}

	@Override
	protected void startUp()
	{
		clientThread.invoke(() ->
		{
			zoneHsl = buildPalette();
			scanScene();
		});
	}

	@Override
	protected void shutDown()
	{
		clientThread.invoke(() ->
		{
			restoreAll();
			claws.clear();
		});
	}

	@Subscribe
	public void onGameObjectSpawned(GameObjectSpawned event)
	{
		track(event.getGameObject());
	}

	@Subscribe
	public void onGameObjectDespawned(GameObjectDespawned event)
	{
		claws.remove(event.getGameObject());
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (!OlmGlovesConfig.GROUP.equals(event.getGroup()))
		{
			return;
		}
		clientThread.invoke(() ->
		{
			restoreAll();
			zoneHsl = buildPalette();
		});
	}

	@Subscribe
	public void onClientTick(ClientTick event)
	{
		if (claws.isEmpty() || zoneHsl == null)
		{
			return;
		}
		for (Map.Entry<GameObject, ClawZones> e : claws.entrySet())
		{
			paint(e.getKey(), e.getValue());
		}
	}

	private void track(GameObject obj)
	{
		if (obj == null)
		{
			return;
		}
		ClawZones zones = CLAW_OBJECTS.get(obj.getId());
		if (zones != null)
		{
			claws.put(obj, zones);
		}
	}

	/** Pick up claws that were already spawned when the plugin was turned on. */
	private void scanScene()
	{
		WorldView wv = client.getTopLevelWorldView();
		if (wv == null)
		{
			return;
		}
		Scene scene = wv.getScene();
		if (scene == null)
		{
			return;
		}
		for (Tile[][] plane : scene.getTiles())
		{
			for (Tile[] row : plane)
			{
				for (Tile tile : row)
				{
					if (tile == null)
					{
						continue;
					}
					GameObject[] objects = tile.getGameObjects();
					if (objects == null)
					{
						continue;
					}
					for (GameObject obj : objects)
					{
						track(obj);
					}
				}
			}
		}
	}

	private void paint(GameObject obj, ClawZones zones)
	{
		Renderable renderable = obj.getRenderable();
		if (renderable == null)
		{
			return;
		}
		Model model = renderable instanceof Model ? (Model) renderable : renderable.getModel();
		if (model == null)
		{
			return;
		}
		int[] c1 = model.getFaceColors1();
		int[] c2 = model.getFaceColors2();
		int[] c3 = model.getFaceColors3();
		if (c1 == null || c2 == null || c3 == null || painted.containsKey(c1))
		{
			return;
		}

		if (model.getFaceCount() != zones.totalFaces || c1.length < zones.clawFaces)
		{
			if (!warnedMismatch)
			{
				log.warn("Olm gloves: {} claw has {} faces, expected {} - the game has probably updated the model, skipping",
					zones.name, model.getFaceCount(), zones.totalFaces);
				warnedMismatch = true;
			}
			return;
		}

		painted.put(c1, new Original(c1, c2, c3));
		applyColours(zones, c1, c2, c3);
	}

	private void applyColours(ClawZones zones, int[] c1, int[] c2, int[] c3)
	{
		for (int f = 0; f < zones.clawFaces; f++)
		{
			int zone = zones.zones[f];
			if (zone == GloveZone.BARE || c3[f] == -2) // -2 = hidden face
			{
				continue;
			}

			short target = zoneHsl[zone];
			int hs = target & 0xFF80; // hue + saturation bits
			int tl = target & 0x7F;   // target lightness
			int baseL = Math.max(1, zones.baseLightness[f]);

			c1[f] = hs | shade(c1[f], baseL, tl);
			if (c3[f] != -1) // -1 = flat shaded, only colour 1 is used
			{
				c2[f] = hs | shade(c2[f], baseL, tl);
				c3[f] = hs | shade(c3[f], baseL, tl);
			}
		}
	}

	/**
	 * The client bakes lighting in as lit = base * intensity. Swap the base
	 * for the glove colour but keep the intensity so the glove is still shaded.
	 */
	private static int shade(int lit, int baseL, int targetL)
	{
		double intensity = (lit & 0x7F) / (double) baseL;
		intensity = Math.max(0.35, Math.min(1.8, intensity));
		int l = (int) Math.round(targetL * intensity);
		return Math.max(2, Math.min(126, l));
	}

	private void restoreAll()
	{
		for (Map.Entry<int[], Original> e : painted.entrySet())
		{
			e.getValue().restore(e.getKey());
		}
		painted.clear();
	}

	private short[] buildPalette()
	{
		short[] p = new short[GloveZone.COUNT];
		if (config.debugZones())
		{
			for (int z = 1; z < p.length; z++)
			{
				p[z] = JagexColor.rgbToHSL(DEBUG_RGB[z], 1.0);
			}
			return p;
		}
		boolean camo = config.camoPattern();
		short base = hsl(config.baseColor());
		p[GloveZone.BASE] = base;
		p[GloveZone.CUFF] = base;
		p[GloveZone.PALM] = hsl(config.palmColor());
		p[GloveZone.PANEL] = camo ? hsl(config.panelColor()) : base;
		p[GloveZone.TRIM] = camo ? hsl(config.panelColor()) : base;
		p[GloveZone.HIGHLIGHT] = camo ? hsl(config.highlightColor()) : base;
		p[GloveZone.ACCENT] = camo ? hsl(config.accentColor()) : base;
		p[GloveZone.CUFF_TAB] = hsl(config.accentColor());
		return p;
	}

	private static short hsl(Color c)
	{
		return JagexColor.rgbToHSL(c.getRGB() & 0xFFFFFF, 1.0);
	}
}
