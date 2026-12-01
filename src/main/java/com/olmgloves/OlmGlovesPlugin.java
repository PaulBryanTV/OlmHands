package com.olmgloves;

import com.google.inject.Provides;
import java.awt.Color;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.JagexColor;
import net.runelite.api.Model;
import net.runelite.api.ModelData;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.WorldView;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.NpcSpawned;
import net.runelite.api.gameval.NpcID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;

/**
 * Puts fingerless gym gloves on the Great Olm's claws.
 *
 * Rather than attaching a separate glove model (which couldn't bend with the
 * fingers), this recolours the claw model's own faces. Each face keeps its
 * zone through every animation frame, so clenching, slamming and the special
 * attack animations all play normally - just with gloves on.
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
	private static final Set<Integer> CLAW_IDS = Set.of(
		NpcID.OLM_HAND_LEFT_SPAWNING,
		NpcID.OLM_HAND_RIGHT_SPAWNING,
		NpcID.OLM_HAND_LEFT,
		NpcID.OLM_HAND_RIGHT,
		NpcID.OLM_HAND_LEFT_DYING,
		NpcID.OLM_HAND_RIGHT_DYING
	);

	// Loud colours for the "Debug zones" option, indexed by GloveLayout zone
	private static final int[] DEBUG_RGB = {
		0,        // KEEP (unused)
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

	private final Set<NPC> claws = new HashSet<>();

	/** Glove layout per claw NPC id, measured from the rest-pose model. */
	private final Map<Integer, Layout> layouts = new HashMap<>();

	/**
	 * Colour arrays we've already painted, keyed by identity, with a copy of
	 * the original values so we can undo it. Animated frames share colour
	 * arrays with the cached base model, so painting once sticks until the
	 * client evicts that model from its cache - after which we just repaint.
	 */
	private final Map<int[], Original> painted = new WeakHashMap<>();

	private short[] zoneHsl;

	private static final class Layout
	{
		final byte[] zones;
		/** Unlit base lightness per face, or null if unknown. */
		final byte[] baseLightness;

		Layout(byte[] zones, byte[] baseLightness)
		{
			this.zones = zones;
			this.baseLightness = baseLightness;
		}
	}

	private static final class Original
	{
		// c1 is the map key; holding it here would stop the WeakHashMap ever
		// letting go of it, so it's passed back in on restore instead.
		final int[] c2, c3;
		final int[] c1Copy, c2Copy, c3Copy;
		final short[] tex, texCopy;

		Original(int[] c1, int[] c2, int[] c3, short[] tex)
		{
			this.c2 = c2;
			this.c3 = c3;
			this.tex = tex;
			c1Copy = c1.clone();
			c2Copy = c2.clone();
			c3Copy = c3.clone();
			texCopy = tex == null ? null : tex.clone();
		}

		void restore(int[] c1)
		{
			System.arraycopy(c1Copy, 0, c1, 0, c1.length);
			System.arraycopy(c2Copy, 0, c2, 0, c2.length);
			System.arraycopy(c3Copy, 0, c3, 0, c3.length);
			if (tex != null)
			{
				System.arraycopy(texCopy, 0, tex, 0, tex.length);
			}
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
			WorldView wv = client.getTopLevelWorldView();
			if (wv != null)
			{
				for (NPC npc : wv.npcs())
				{
					if (isClaw(npc))
					{
						claws.add(npc);
					}
				}
			}
		});
	}

	@Override
	protected void shutDown()
	{
		clientThread.invoke(() ->
		{
			restoreAll();
			claws.clear();
			layouts.clear();
		});
	}

	@Subscribe
	public void onNpcSpawned(NpcSpawned event)
	{
		if (isClaw(event.getNpc()))
		{
			claws.add(event.getNpc());
		}
	}

	@Subscribe
	public void onNpcDespawned(NpcDespawned event)
	{
		claws.remove(event.getNpc());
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
			layouts.clear();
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
		for (NPC npc : claws)
		{
			paint(npc);
		}
	}

	private boolean isClaw(NPC npc)
	{
		return npc != null && CLAW_IDS.contains(npc.getId());
	}

	private void paint(NPC npc)
	{
		Model model = npc.getModel();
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

		NPCComposition comp = npc.getComposition();
		if (comp == null)
		{
			return;
		}
		Layout layout = layouts.get(comp.getId());
		if (layout == null || layout.zones.length != model.getFaceCount())
		{
			layout = buildLayout(comp, model);
			layouts.put(comp.getId(), layout);
		}

		short[] tex = model.getFaceTextures();
		painted.put(c1, new Original(c1, c2, c3, tex));
		applyColours(layout, c1, c2, c3, tex, model.getFaceCount());
	}

	private Layout buildLayout(NPCComposition comp, Model live)
	{
		GloveLayout.Settings s = settings();
		int faceCount = live.getFaceCount();

		// Preferred: the rest-pose model from the cache, so the layout doesn't
		// depend on whichever animation frame we happened to catch.
		ModelData md = loadRestPose(comp);
		if (md != null && md.getFaceCount() == faceCount)
		{
			byte[] zones = GloveLayout.build(md.getVerticesX(), md.getVerticesY(), md.getVerticesZ(),
				md.getFaceIndices1(), md.getFaceIndices2(), md.getFaceIndices3(), faceCount, s);
			byte[] baseL = baseLightness(md, comp, faceCount);
			log.debug("Olm gloves: layout for npc {} from cache ({} faces)", comp.getId(), faceCount);
			return new Layout(zones, baseL);
		}

		// Fallback: measure the live (animated) model.
		log.debug("Olm gloves: layout for npc {} from live model ({} faces)", comp.getId(), faceCount);
		byte[] zones = GloveLayout.build(live.getVerticesX(), live.getVerticesY(), live.getVerticesZ(),
			live.getFaceIndices1(), live.getFaceIndices2(), live.getFaceIndices3(), faceCount, s);
		return new Layout(zones, null);
	}

	private ModelData loadRestPose(NPCComposition comp)
	{
		int[] ids = comp.getModels();
		if (ids == null || ids.length == 0)
		{
			return null;
		}
		ModelData[] parts = new ModelData[ids.length];
		for (int i = 0; i < ids.length; i++)
		{
			parts[i] = client.loadModelData(ids[i]);
			if (parts[i] == null)
			{
				return null;
			}
		}
		return parts.length == 1 ? parts[0] : client.mergeModels(parts);
	}

	/** Unlit lightness of each face after the NPC's own recolours. */
	private static byte[] baseLightness(ModelData md, NPCComposition comp, int faceCount)
	{
		short[] colours = md.getFaceColors();
		if (colours == null || colours.length < faceCount)
		{
			return null;
		}
		short[] find = comp.getColorToReplace();
		short[] repl = comp.getColorToReplaceWith();
		byte[] out = new byte[faceCount];
		for (int f = 0; f < faceCount; f++)
		{
			short c = colours[f];
			if (find != null && repl != null)
			{
				for (int i = 0; i < find.length && i < repl.length; i++)
				{
					if (c == find[i])
					{
						c = repl[i];
						break;
					}
				}
			}
			out[f] = (byte) JagexColor.unpackLuminance(c);
		}
		return out;
	}

	private void applyColours(Layout layout, int[] c1, int[] c2, int[] c3, short[] tex, int faceCount)
	{
		byte[] zones = layout.zones;
		int n = Math.min(faceCount, zones.length);

		// Average lit lightness - used to keep shading when the unlit colour isn't known
		int sum = 0, cnt = 0;
		for (int f = 0; f < n; f++)
		{
			if (c3[f] != -2)
			{
				sum += c1[f] & 0x7F;
				cnt++;
			}
		}
		int meanL = cnt > 0 ? Math.max(1, sum / cnt) : 64;

		for (int f = 0; f < n; f++)
		{
			int zone = zones[f];
			if (zone == GloveLayout.KEEP || c3[f] == -2) // -2 = hidden face
			{
				continue;
			}

			short target = zoneHsl[zone];
			int hs = target & 0xFF80;  // hue + saturation bits
			int tl = target & 0x7F;    // target lightness

			int baseL;
			if (tex != null && tex[f] != -1)
			{
				// Textured face: colours hold plain light intensity. Drop the
				// texture so our flat colour shows.
				tex[f] = -1;
				baseL = 96;
			}
			else if (layout.baseLightness != null)
			{
				baseL = Math.max(1, layout.baseLightness[f]);
			}
			else
			{
				baseL = meanL;
			}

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

	private GloveLayout.Settings settings()
	{
		GloveLayout.Settings s = new GloveLayout.Settings();
		s.exposure = config.fingertipExposure() / 100f;
		s.cuff = config.cuffLength() / 100f;
		s.direction = config.direction();
		s.flipBackAndPalm = config.flipBackAndPalm();
		s.pattern = config.camoPattern();
		return s;
	}

	private short[] buildPalette()
	{
		short[] p = new short[GloveLayout.ZONE_COUNT];
		if (config.debugZones())
		{
			for (int z = 1; z < p.length; z++)
			{
				p[z] = JagexColor.rgbToHSL(DEBUG_RGB[z], 1.0);
			}
			return p;
		}
		p[GloveLayout.BASE] = hsl(config.baseColor());
		p[GloveLayout.CUFF] = hsl(config.baseColor());
		p[GloveLayout.PALM] = hsl(config.palmColor());
		p[GloveLayout.PANEL] = hsl(config.panelColor());
		p[GloveLayout.TRIM] = hsl(config.panelColor());
		p[GloveLayout.HIGHLIGHT] = hsl(config.highlightColor());
		p[GloveLayout.ACCENT] = hsl(config.accentColor());
		p[GloveLayout.CUFF_TAB] = hsl(config.accentColor());
		return p;
	}

	private static short hsl(Color c)
	{
		return JagexColor.rgbToHSL(c.getRGB() & 0xFFFFFF, 1.0);
	}
}
