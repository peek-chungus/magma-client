// The client's five themes, the same colors as in core/src/main/java/dev/pneumono/core/Theme.java.
const NAMES = ["accent", "onAccent", "text", "dim", "panel", "hover", "skyTop", "skyMiddle", "horizon", "moon", "ridge", "rockLit", "rockShade", "lavaHot",
	"lavaCool", "dustLit", "dustShade", "ground"];

const colors = (...values) => Object.fromEntries(values.map((value, i) => [NAMES[i], value]));

export const THEMES = {
	obsidian: colors(0xFF9457, 0x1D0D14, 0xFFF1E6, 0xB9A3B4, 0x1C1424, 0x33233F, 0x120D1F, 0x2C1A3E, 0x9C3F4C, 0xFFD9A8, 0x3A1F41, 0x2E1F38, 0x1D1327, 0xFFC46B, 0xE8472F, 0x7E4A5E, 0x55324E, 0x120B19),
	basalt: colors(0x5CCBFA, 0x06141D, 0xEAF7FF, 0x8FA9B8, 0x10202B, 0x1D3645, 0x06111B, 0x0F2B3D, 0x2F7387, 0xD6F1F5, 0x17394A, 0x1D3441, 0x10212C, 0xC9F6FF, 0x2E8BE6, 0x517A89, 0x31525F, 0x07131B),
	sulfur: colors(0xF0D83C, 0x1B1A05, 0xFBF8DC, 0xAFB07E, 0x1E2010, 0x35391C, 0x12160A, 0x2A3315, 0x98922F, 0xFFF7B8, 0x38401B, 0x333720, 0x1F2313, 0xFFF27A, 0xE0A21B, 0x8D8C45, 0x5C602E, 0x0E1108),
	rhyolite: colors(0xFFA3BD, 0x2A0E1D, 0xFFF0F4, 0xCBA6BD, 0x2B1830, 0x46284B, 0x24173A, 0x513061, 0xE08C99, 0xFFE9D6, 0x6B3E68, 0x4F2F54, 0x35203D, 0xFFE0B0, 0xF0567F, 0xB9748F, 0x87516F, 0x1C1022),
	pumice: colors(0xB23A1E, 0xFFF6EF, 0x24282B, 0x575F64, 0xF1EEE8, 0xDFDAD0, 0xC9D6DB, 0xDDE3E1, 0xF3E4CF, 0xFFFDF5, 0xB4BFC1, 0x8E9797, 0x747D7F, 0xFFB45A, 0xD6492A, 0xF7F3EA, 0xC9C6BE, 0x3C4447),
};

/** Makes the colors of a theme known to the style sheet, as --accent and so on. */
export function useTheme(name) {
	const theme = THEMES[name] ?? THEMES.obsidian, root = document.documentElement;
	for (const [key, value] of Object.entries(theme)) root.style.setProperty(`--${key}`, `#${value.toString(16).padStart(6, "0")}`);
	root.style.colorScheme = theme === THEMES.pumice ? "light" : "dark";
	return theme;
}
