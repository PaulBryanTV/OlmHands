package com.olmgloves;

/** Zone ids used in {@link ClawZones}. */
final class GloveZone
{
	static final byte BARE = 0;      // untouched: bare fingertips, forearm, spell effects
	static final byte BASE = 1;      // black back of hand
	static final byte PANEL = 2;     // grey camo
	static final byte HIGHLIGHT = 3; // light grey camo
	static final byte ACCENT = 4;    // white logo / slashes
	static final byte PALM = 5;      // dark palm padding
	static final byte TRIM = 6;      // grey edging (finger holes, strap edge, stitching)
	static final byte CUFF = 7;      // black wrist strap
	static final byte CUFF_TAB = 8;  // white strap tab
	static final int COUNT = 9;

	private GloveZone()
	{
	}
}
