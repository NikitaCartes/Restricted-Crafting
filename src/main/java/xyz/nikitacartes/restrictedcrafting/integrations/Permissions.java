package xyz.nikitacartes.restrictedcrafting.integrations;

import net.luckperms.api.LuckPerms;
import net.luckperms.api.model.PermissionHolder;
import net.luckperms.api.util.Tristate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
//? if >=1.21.11 {
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionLevel;
//?}
//? if >=26.4 {
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.Commands;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionProviderCheck;
//?}

import xyz.nikitacartes.restrictedcrafting.RestrictedCrafting;

import java.util.function.Predicate;

/** LuckPerms checks directly, same path on both loaders; no fabric-permissions-api. */
public final class Permissions {
    private Permissions() {}

    private static boolean warnedNoUser;

    /** @param def used when LuckPerms is absent or the node is UNDEFINED (fail-open: only explicit false restricts). */
    public static boolean check(ServerPlayer player, String node, boolean def) {
        LuckPerms luckPerms = RestrictedCrafting.luckPerms;
        if (luckPerms == null) {
            return def;
        }
        try {
            Tristate state = luckPerms.getPlayerAdapter(ServerPlayer.class)
                    .getPermissionData(player)
                    .checkPermission(node);
            return state == Tristate.UNDEFINED ? def : state.asBoolean();
        } catch (IllegalStateException e) {
            // The player adapter needs LP's UserCapability, attached after the login tick on 1.21.1-neoforge (LP 5.4.140):
            // read the user from the user manager. Without a loaded user (fake players) the default group decides,
            // so its explicit false still restricts.
            PermissionHolder holder = luckPerms.getUserManager().getUser(player.getUUID());
            if (holder == null) {
                if (!warnedNoUser) {
                    warnedNoUser = true;
                    RestrictedCrafting.LOGGER.warn("[RestrictedCrafting] LuckPerms has no user data for {}, using the 'default' group: {}", player.getScoreboardName(), e.getMessage());
                }
                holder = RestrictedCrafting.defaultGroup;
                if (holder == null) {
                    return def;
                }
            }
            Tristate state = holder.getCachedData().getPermissionData().checkPermission(node);
            return state == Tristate.UNDEFINED ? def : state.asBoolean();
        }
    }

    /** Vanilla op-level gate. */
    //? if >=26.4 {
    public static PermissionProviderCheck<CommandSourceStack> requireLevel(int level) {
        // restore a Predicate-based lucko check here if fabric-permissions-api ever exposes a PermissionCheck factory.
        return Commands.hasPermission(permissionCheckFromInt(level));
    }

    static PermissionCheck permissionCheckFromInt(int level) {
        return switch (level) {
            case 1 -> CommandPermissionLevels.LEVEL_MODERATORS;
            case 2 -> CommandPermissionLevels.LEVEL_GAMEMASTERS;
            case 3 -> CommandPermissionLevels.LEVEL_ADMINS;
            case 4 -> CommandPermissionLevels.LEVEL_OWNERS;
            default -> throw new IllegalArgumentException("Invalid permission level: " + level);
        };
    }
    //?} else {
    /*public static Predicate<CommandSourceStack> requireLevel(int level) {
        //? if >=1.21.11 {
        return source -> source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.byId(level)));
        //?} else {
        /^return source -> source.hasPermission(level);
        ^///?}
    }
    *///?}
}
