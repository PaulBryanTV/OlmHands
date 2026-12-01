package com.olmgloves;

import java.awt.Color;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup(OlmGlovesConfig.GROUP)
public interface OlmGlovesConfig extends Config
{
	String GROUP = "olmgloves";

	@ConfigItem(
		keyName = "gloveColor",
		name = "Glove colour",
		description = "Colour of the fingerless gloves",
		position = 0
	)
	default Color gloveColor()
	{
		return new Color(0x141416);
	}
}
