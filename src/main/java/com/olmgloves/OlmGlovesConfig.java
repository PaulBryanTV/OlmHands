package com.olmgloves;

import java.awt.Color;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;

@ConfigGroup(OlmGlovesConfig.GROUP)
public interface OlmGlovesConfig extends Config
{
	String GROUP = "olmgloves";

	@ConfigSection(
		name = "Colours",
		description = "Glove colours (defaults match black/grey camo gym gloves)",
		position = 0
	)
	String coloursSection = "colours";

	@ConfigSection(
		name = "Debug",
		description = "Tools for checking the glove layout",
		position = 1
	)
	String debugSection = "debug";

	@ConfigItem(
		keyName = "baseColor",
		name = "Base",
		description = "Main glove colour (back of hand and strap)",
		section = coloursSection,
		position = 0
	)
	default Color baseColor()
	{
		return new Color(0x1B1B1D);
	}

	@ConfigItem(
		keyName = "palmColor",
		name = "Palm",
		description = "Palm padding colour",
		section = coloursSection,
		position = 1
	)
	default Color palmColor()
	{
		return new Color(0x2A2A2D);
	}

	@ConfigItem(
		keyName = "panelColor",
		name = "Camo panels",
		description = "Grey camo panels, finger trim and palm stitching",
		section = coloursSection,
		position = 2
	)
	default Color panelColor()
	{
		return new Color(0x6A6C70);
	}

	@ConfigItem(
		keyName = "highlightColor",
		name = "Light panels",
		description = "Lighter grey camo panels",
		section = coloursSection,
		position = 3
	)
	default Color highlightColor()
	{
		return new Color(0x9C9DA1);
	}

	@ConfigItem(
		keyName = "accentColor",
		name = "Accents",
		description = "White logo, slashes and strap tab",
		section = coloursSection,
		position = 4
	)
	default Color accentColor()
	{
		return new Color(0xEDEDED);
	}

	@ConfigItem(
		keyName = "camoPattern",
		name = "Camo pattern",
		description = "Draw the grey/white panels. Off = plain glove in the base colour",
		section = coloursSection,
		position = 5
	)
	default boolean camoPattern()
	{
		return true;
	}

	@ConfigItem(
		keyName = "debugZones",
		name = "Debug zones",
		description = "Paint each glove zone a loud colour, to check how the glove sits on the claw",
		section = debugSection,
		position = 0
	)
	default boolean debugZones()
	{
		return false;
	}
}
