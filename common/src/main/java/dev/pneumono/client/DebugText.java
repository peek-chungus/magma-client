package dev.pneumono.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.Level;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

/**
 * The F3 screen asks about twenty entries for their lines in every frame, and each one puts them together from scratch. This asks once
 * per tick, writes down what the entry adds to the screen, and adds the same again until the next tick. Render thread only.
 */
public final class DebugText implements InvocationHandler {
	private record Line(Method add, Object[] words) {}

	/** What an entry adds to the screen in this tick. */
	private static final class Lines {
		private final List<Line> all = new ArrayList<>();
		private final Level level;
		/** Set if the entry wants to know something from the screen, because that has to happen each time. */
		private boolean asks;

		private Lines(Level level) {
			this.level = level;
		}
	}

	/** Some words on the screen: how wide they are, and their letters from left to right. */
	private static final class Words {
		private int width = -1;
		private FormattedCharSequence letters;
	}

	/** Everything that a screen can do. Mods give it more than the game does, and Sodium's lines need that. */
	private static final ClassValue<Class<?>[]> SCREENS = new ClassValue<>() {
		@Override
		protected Class<?>[] computeValue(Class<?> screen) {
			Set<Class<?>> all = new LinkedHashSet<>();
			for (Class<?> c = screen; c != null; c = c.getSuperclass()) {
				for (Class<?> does : c.getInterfaces()) if (Modifier.isPublic(does.getModifiers())) all.add(does);
			}
			return all.toArray(Class<?>[]::new);
		}
	};
	/** How often an entry was asked so far, and how often words were measured or put in order. Only the test reads them. */
	public static int asked, measured;

	/** What stands between the screen and all of its entries. Sodium has two entries, and one stays silent if the other got the same screen. */
	private static DebugText last;
	private static final Map<String, Words> WORDS = new HashMap<>();
	private static int tick;

	private final DebugScreenDisplayer screen, paper;
	private final UnaryOperator<Object> finish;
	/** Of the entry that is asked right now. */
	private Lines lines;

	private DebugText(DebugScreenDisplayer screen, UnaryOperator<Object> finish) {
		this.screen = screen;
		this.finish = finish;
		Class<?> kind = screen.getClass();
		paper = (DebugScreenDisplayer) Proxy.newProxyInstance(kind.getClassLoader(), SCREENS.get(kind), this);
	}

	/**
	 * Adds the lines of an entry to the screen.
	 *
	 * @param finish makes words that are only put together once they are on the screen into words that can be used again
	 * @param ask    has the entry add its lines to the screen that it gets
	 */
	public static void write(DebugScreenEntry entry, DebugScreenDisplayer screen, Level level, UnaryOperator<Object> finish, Consumer<DebugScreenDisplayer> ask) {
		if (!Modules.FAST_DRAWING.on()) {
			ask.accept(screen);
			return;
		}
		Lines known = TickCache.get(TickCache.Kind.DEBUG, entry);
		if (known != null && known.level == level && !known.asks) {
			for (Line line : known.all) add(screen, line.add, line.words);
			return;
		}
		asked++;
		if (last == null || last.screen != screen) last = new DebugText(screen, finish);
		Lines lines = last.lines = new Lines(level);
		ask.accept(last.paper);
		last.lines = null;
		TickCache.put(TickCache.Kind.DEBUG, entry, lines);
	}

	/** How wide the words are. The game measures every line of the screen in every frame, one version even twice. */
	public static int width(Font font, String words, Operation<Integer> measure) {
		if (!Modules.FAST_DRAWING.on()) return measure.call(font, words);
		Words known = words(words);
		if (known.width < 0) {
			known.width = measure.call(font, words);
			measured++;
		}
		return known.width;
	}

	/** The letters in the order in which they are drawn, or null if the game has to do that itself. */
	public static FormattedCharSequence letters(String words) {
		if (words == null || !Modules.FAST_DRAWING.on()) return null;
		Words known = words(words);
		if (known.letters == null) {
			known.letters = Language.getInstance().getVisualOrder(FormattedText.of(words));
			measured++;
		}
		return known.letters;
	}

	private static Words words(String words) {
		if (tick != TickCache.tick) {
			tick = TickCache.tick;
			WORDS.clear();
		}
		return WORDS.computeIfAbsent(words, w -> new Words());
	}

	/** An entry adds something to the screen. It gets there at once, and stays written down. */
	@Override
	public Object invoke(Object proxy, Method method, Object[] words) {
		if (method.getDeclaringClass() == Object.class) return method.getName().equals("equals") ? proxy == words[0] : add(screen, method, words);
		if (lines == null) return add(screen, method, words);
		if (method.getReturnType() != void.class) lines.asks = true;
		Object[] kept = new Object[method.getParameterCount()];
		// The entry may use its list for something else later.
		for (int i = 0; i < kept.length; i++) kept[i] = words[i] instanceof Collection<?> all ? new ArrayList<>(all) : finish.apply(words[i]);
		lines.all.add(new Line(method, kept));
		return add(screen, method, kept);
	}

	private static Object add(DebugScreenDisplayer screen, Method method, Object[] words) {
		try {
			return method.invoke(screen, words);
		} catch (InvocationTargetException e) {
			if (e.getCause() instanceof Error error) throw error;
			throw e.getCause() instanceof RuntimeException cause ? cause : new IllegalStateException(e.getCause());
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}
}
