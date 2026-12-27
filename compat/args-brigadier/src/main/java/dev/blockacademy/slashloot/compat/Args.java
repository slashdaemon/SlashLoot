package dev.blockacademy.slashloot.compat;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;

/**
 * Command argument seam. MC 1.20.5 - 26.3: Brigadier's own {@code StringArgumentType} is accepted
 * as a command argument.
 */
public final class Args {
    private Args() {}

    /** A single word, or a double-quoted string that may hold spaces. */
    public static ArgumentType<String> quotedString() {
        return StringArgumentType.string();
    }

    public static String getString(CommandContext<?> ctx, String name) {
        return StringArgumentType.getString(ctx, name);
    }
}
