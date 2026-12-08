package com.politmod.data;

import net.minecraft.network.chat.Component;

/**
 * Outcome of a server-side nation or territory operation.
 */
public record ActionResult(boolean success, Component message) {
    public static ActionResult ok(String translationKey, Object... args) {
        return new ActionResult(true, Component.translatable(translationKey, args));
    }

    public static ActionResult fail(String translationKey, Object... args) {
        return new ActionResult(false, Component.translatable(translationKey, args));
    }
}
