package dev.blockacademy.slashloot.compat;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.arguments.StringArgument;

/**
 * Command argument seam. MC 26.4+: {@code Commands.argument} accepts only Minecraft's serializable
 * argument types and refuses a bare Brigadier {@code StringArgumentType} at command registration
 * ("Invalid argument type: string()"), which stops the server loading. Strings go through
 * {@code net.minecraft.commands.arguments.StringArgument} instead.
 */
public final class Args {
    private Args() {}

    /** A single word, or a double-quoted string that may hold spaces. */
    public static ArgumentType<String> quotedString() {
        return StringArgument.string();
    }

    public static String getString(CommandContext<?> ctx, String name) {
        return StringArgument.getString(ctx, name);
    }
}
