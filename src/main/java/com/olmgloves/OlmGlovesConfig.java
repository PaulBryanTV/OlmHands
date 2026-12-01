package com.olmgloves;

import java.awt.Color;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;

@ConfigGroup(OlmGlovesConfig.GROUP)
public interface OlmGlovesConfig extends Config
{
	String GROUP = "olmgloves";

	enum Direction
	{
		AUTO,
		NORMAL,
		FLIPPED
	}

	@ConfigSection(
		name = "Colours",
		description = "Glove colours (defaults match black/grey camo gym gloves)",
		position = 0
	)
	String coloursSection = "colours";

	@ConfigSection(
		name = "Fit",
		description = "How the glove sits on the claw",
		position = 1
	)
	String fitSection = "fit";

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

	@Range(min = 0, max = 60)
	@Units(Units.PERCENT)
	@ConfigItem(
		keyName = "fingertipExposure",
		name = "Bare fingertips",
		description = "How much of the claw's length is left uncovered at the fingertip end (fingerless gloves)",
		section = fitSection,
		position = 0
	)
	default int fingertipExposure()
	{
		return 28;
	}

	@Range(min = 0, max = 40)
	@Units(Units.PERCENT)
	@ConfigItem(
		keyName = "cuffLength",
		name = "Wrist strap",
		description = "Length of the wrist strap at the arm end",
		section = fitSection,
		position = 1
	)
	default int cuffLength()
	{
		return 14;
	}

	@ConfigItem(
		keyName = "direction",
		name = "Fingertip end",
		description = "Which end of the claw is the fingertips. Try FLIPPED if the strap ends up on the fingers",
		section = fitSection,
		position = 2
	)
	default Direction direction()
	{
		return Direction.AUTO;
	}

	@ConfigItem(
		keyName = "flipBackAndPalm",
		name = "Swap back/palm",
		description = "Tick if the camo pattern ends up on the underside of the claw",
		section = fitSection,
		position = 3
	)
	default boolean flipBackAndPalm()
	{
		return false;
	}

	@ConfigItem(
		keyName = "debugZones",
		name = "Debug zones",
		description = "Paint each glove zone a loud colour, to help tune the fit settings",
		section = fitSection,
		position = 4
	)
	default boolean debugZones()
	{
		return false;
	}
}
