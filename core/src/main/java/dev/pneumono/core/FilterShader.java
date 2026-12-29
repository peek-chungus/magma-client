package dev.pneumono.core;

import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Minecraft's RGSS texture filter keeps blocks far away from flickering. For each pixel its shader works out a filtered color from many
 * places of the texture, then a plain one, and mixes the two. But near blocks only show the plain one, and blocks far away only the filtered
 * one. This adds two early ways out to the text of the shader, so that the color that doesn't count is not worked out. Every pixel stays the same.
 */
public final class FilterShader {
	private static final String PLAIN_COLOR = "vec4 sampleNearest(", FILTER = "vec4 sampleRGSS(";
	private static final Pattern SHARE = Pattern.compile("\\bfloat blendFactor = [^;]+;"),
			PLAIN = Pattern.compile("\\bvec4 nearestColor = (sampleNearest\\([^;]+\\));\\s*return mix\\(nearestColor, rgssColor, blendFactor\\);"),
			OTHER_WAY = Pattern.compile("\\b(blendFactor|return|discard)\\b"),
			/** These compare a pixel with the ones next to it. They must not come after a way out, because some of those may have taken it. */
			READ_WITH_NEIGHBORS = Pattern.compile("\\btexture(Offset|Proj|ProjOffset)?\\s*\\("), NEIGHBORS = Pattern.compile("\\b(dFd[xy]|fwidth|textureQueryLod)"),
			NAME = Pattern.compile("\\b[A-Za-z_]\\w*"), CHANGES_ITS_INPUT = Pattern.compile("\\b(in)?out\\s[\\w\\s]+[,)\\[]");

	private FilterShader() {}

	/** The shader with the ways out, or the same one if it has no such filter or a different one, like in some resource packs. Lines keep their numbers. */
	public static String lighter(String shader) {
		int plainColor = shader.indexOf(PLAIN_COLOR), filter = shader.indexOf(FILTER);
		if (plainColor < 0 || filter < plainColor || READ_WITH_NEIGHBORS.matcher(shader.substring(plainColor, filter)).find()) return shader;
		Matcher share = SHARE.matcher(shader), plain = PLAIN.matcher(shader);
		if (!share.find(filter) || !plain.find(share.end())) return shader;
		String filtered = shader.substring(share.end(), plain.start());
		if (!filtered.contains("vec4 rgssColor = ") || OTHER_WAY.matcher(filtered).find()) return shader;
		if (READ_WITH_NEIGHBORS.matcher(filtered).find() || NEIGHBORS.matcher(filtered).find()) return shader;
		if (CHANGES_ITS_INPUT.matcher(shader).find() || !readyBefore(plain.group(1), shader.substring(0, share.end()), filtered)) return shader;
		// Mixing may still change the last digit of the filtered color, and that can decide whether there is a hole in leaves. So no way out there.
		return shader.substring(0, share.end()) + " if (blendFactor <= 0.0) return " + plain.group(1) + ";" + filtered
				+ "if (blendFactor >= 1.0 && rgssColor.a > 0.9) return rgssColor; " + shader.substring(plain.start());
	}

	/** The first way out works out the plain color sooner. So everything in it has to be there by then, and the code in between must not change it. */
	private static boolean readyBefore(String plain, String before, String between) {
		return NAME.matcher(plain).results().map(MatchResult::group).allMatch(name -> Pattern.compile("\\b" + name + "\\b").matcher(before).find()
				&& !Pattern.compile("(\\w\\s+|\\+\\+\\s*|--\\s*)" + name + "\\b|\\b" + name + "\\b(\\s*(\\.\\s*\\w+|\\[[^]]*]))*\\s*(\\+\\+|--|([-+*/%&|^]|<<|>>)?=(?!=))").matcher(between).find());
	}
}
