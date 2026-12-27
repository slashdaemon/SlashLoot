package dev.blockacademy.slashloot.compat;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;

import java.util.function.Predicate;

/**
 * Permission predicate for MC 1.21.11 and up, which replaced integer levels with named tiers.
 * Built from {@code Permissions.COMMANDS_GAMEMASTER} rather than {@code Commands.LEVEL_GAMEMASTERS},
 * which 26.4 removed; the vanilla commands build theirs the same way.
 */
public final class Perms {
    private static final PermissionCheck GAMEMASTERS = new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER);

    private Perms() {}

    public static Predicate<CommandSourceStack> gamemasters() {
        return Commands.hasPermission(GAMEMASTERS);
    }
}
