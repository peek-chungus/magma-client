package dev.pneumono.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class FilterShaderTest {
	private static final String SHADER = """
			#version 330
			vec4 sampleNearest(sampler2D source, vec2 uv, vec2 right, vec2 down) {
			    return textureGrad(source, round(uv), right, down);
			}
			vec4 sampleRGSS(sampler2D source, vec2 uv) {
			    vec2 right = dFdx(uv), down = dFdy(uv);
			    float blendFactor = smoothstep(1.0, 2.0, length(right));
			    vec4 rgssColor = vec4(0.0);
			    for (int i = 0; i < 4; ++i) rgssColor += 0.25 * textureLod(source, uv + 0.1 * i, 0.0);

			    vec4 nearestColor = sampleNearest(source, uv, right, down);

			    return mix(nearestColor, rgssColor, blendFactor);
			}
			void main() {
			    color = sampleRGSS(blocks, place) * texture(light, place);
			}
			""";

	@Test void addsTwoWaysOut() {
		assertEquals(SHADER.replace("length(right));", "length(right)); if (blendFactor <= 0.0) return sampleNearest(source, uv, right, down);")
				.replace("    vec4 nearestColor", "    if (blendFactor >= 1.0 && rgssColor.a > 0.9) return rgssColor; vec4 nearestColor"), FilterShader.lighter(SHADER));
	}

	@Test void windowsLineEndings() {
		assertEquals(FilterShader.lighter(SHADER).replace("\n", "\r\n"), FilterShader.lighter(SHADER.replace("\n", "\r\n")));
	}

	@Test void onlyOnce() {
		String lighter = FilterShader.lighter(SHADER);
		assertSame(lighter, FilterShader.lighter(lighter));
	}

	@Test void leavesOthersAlone() {
		same("");
		same("void main() {}");
		same(SHADER.substring(0, SHADER.indexOf("vec4 nearestColor")));
		same(SHADER.substring(SHADER.indexOf("vec4 sampleRGSS(")));
	}

	/** Resource packs may bring a filter that works in another way. */
	@Test void leavesOtherFiltersAlone() {
		replaced("sampleRGSS", "sampleOther");
		replaced("vec4 rgssColor = vec4(0.0);", "blendFactor *= 0.5; vec4 rgssColor = vec4(0.0);");
		replaced("vec4 rgssColor = vec4(0.0);", "vec4 rgssColor = vec4(0.0); if (uv.x < 0.0) discard;");
		replaced("vec4 rgssColor = vec4(0.0);", "vec4 rgssColor = vec4(0.0); if (uv.x < 0.0) return rgssColor;");
		replaced("vec4 rgssColor", "vec4 color");
		replaced("return mix(nearestColor, rgssColor, blendFactor);", "return mix(nearestColor, rgssColor, 0.5 * blendFactor);");
		replaced("return mix(", "rgssColor *= 0.5; return mix(");
		replaced("sampleNearest(source, uv, right, down);", "textureGrad(source, uv, right, down);");
	}

	/** The way out for near blocks comes before that code, so nothing that the plain color is made from may be new or different after it. */
	@Test void leavesFiltersThatChangeThePlainColorAlone() {
		for (String code : new String[] {"vec2 p = round(uv);", "vec2 a, p; p = uv;", "vec2 p; round(uv, p);"}) {
			same(SHADER.replace("vec4 rgssColor = vec4(0.0);", code + " vec4 rgssColor = vec4(0.0);").replace("sampleNearest(source, uv, right, down);", "sampleNearest(source, p, right, down);"));
		}
		for (String code : new String[] {"uv = round(uv);", "uv += 0.1;", "uv.x *= 2.0;", "uv [0]= 0.5;", "right <<= 1;", "uv.y++;", "--down;", "vec2 uv = right;"}) {
			replaced("vec4 rgssColor = vec4(0.0);", code + " vec4 rgssColor = vec4(0.0);");
		}
		same("void move(inout vec2 place) { place += 0.5; }\n" + SHADER);
	}

	@Test void onlyReadingIsFine() {
		for (String code : new String[] {"bool far = uv == right || uv.x >= 0.5 || uv[0] <= down.y;", "vec2 other = uv, uv2 = right * down;"}) {
			String shader = SHADER.replace("vec4 rgssColor = vec4(0.0);", code + " vec4 rgssColor = vec4(0.0);"), lighter = FilterShader.lighter(shader);
			assertNotEquals(shader, lighter, code);
		}
	}

	/** The card works out four pixels at a time. After a way out for some of them, the others must not compare themselves with their neighbors. */
	@Test void leavesFiltersThatNeedTheirNeighborsAlone() {
		replaced("textureLod(source, uv + 0.1 * i, 0.0)", "texture(source, uv + 0.1 * i)");
		replaced("vec4 rgssColor = vec4(0.0);", "vec4 rgssColor = vec4(fwidth(uv.x));");
		replaced("textureGrad(source, round(uv), right, down)", "texture(source, round(uv))");
	}

	private static void replaced(String part, String other) {
		assertEquals(true, SHADER.contains(part), part);
		same(SHADER.replace(part, other));
	}

	private static void same(String shader) {
		assertSame(shader, FilterShader.lighter(shader));
	}
}
