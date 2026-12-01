package com.olmgloves;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

public class OlmGlovesPluginTest
{
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(OlmGlovesPlugin.class);
		RuneLite.main(args);
	}
}
