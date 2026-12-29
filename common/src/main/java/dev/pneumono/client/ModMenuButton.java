package dev.pneumono.client;

import dev.pneumono.client.gui.MenuScreen;
import net.fabricmc.loader.api.LanguageAdapter;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.gui.screens.Screen;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * The settings button beside our name in Mod Menu's list. That mod asks for an object of its own kind, which is made here for
 * whatever it asks with, because the client does not depend on it.
 */
public final class ModMenuButton implements LanguageAdapter {
	@Override
	public <T> T create(ModContainer mod, String value, Class<T> type) {
		return make(type, (self, method, args) -> method.getName().equals("getModConfigScreenFactory") ? make(method.getReturnType(), ModMenuButton::open) : other(self, method, args));
	}

	private static <T> T make(Class<T> type, InvocationHandler handler) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, handler));
	}

	/** Mod Menu gives its list, to go back to. */
	private static Object open(Object self, Method method, Object[] args) throws Throwable {
		return method.getName().equals("create") ? new MenuScreen((Screen) args[0]) : other(self, method, args);
	}

	/** What Mod Menu does by itself for a mod that says nothing, and what every object can do. */
	private static Object other(Object self, Method method, Object[] args) throws Throwable {
		if (method.isDefault()) return InvocationHandler.invokeDefault(self, method, args);
		return switch (method.getName()) {
			case "equals" -> self == args[0];
			case "hashCode" -> System.identityHashCode(self);
			default -> PneumonoClient.NAME;
		};
	}
}
