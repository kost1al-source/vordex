package com.politmod.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.politmod.PolitMod;
import com.politmod.data.ActionResult;
import com.politmod.data.Nation;
import com.politmod.data.NationPalette;
import com.politmod.data.NationSavedData;
import com.politmod.network.ModNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;

/**
 * Registers the /polit command and its subcommands.
 */
@Mod.EventBusSubscriber(modid = PolitMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class PolitCommands {
    private PolitCommands() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("polit")
                .executes(PolitCommands::openMenu)
                .then(Commands.literal("create")
                        .then(Commands.argument("name", StringArgumentType.string())
                                .executes(ctx -> createNation(ctx, StringArgumentType.getString(ctx, "name"), ""))
                                .then(Commands.argument("tag", StringArgumentType.word())
                                        .executes(ctx -> createNation(
                                                ctx,
                                                StringArgumentType.getString(ctx, "name"),
                                                StringArgumentType.getString(ctx, "tag")
                                        )))))
                .then(Commands.literal("invite")
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(PolitCommands::invitePlayer)))
                .then(Commands.literal("accept")
                        .then(Commands.argument("nation", StringArgumentType.greedyString())
                                .executes(PolitCommands::acceptInvite)))
                .then(Commands.literal("decline")
                        .then(Commands.argument("nation", StringArgumentType.greedyString())
                                .executes(PolitCommands::declineInvite)))
                .then(Commands.literal("claim")
                        .executes(PolitCommands::claimCurrentChunk))
                .then(Commands.literal("unclaim")
                        .executes(PolitCommands::unclaimCurrentChunk))
                .then(Commands.literal("setcapital")
                        .executes(PolitCommands::setCapitalChunk))
                .then(Commands.literal("leave")
                        .executes(PolitCommands::leaveNation))
                .then(Commands.literal("kick")
                        .then(Commands.argument("playerName", StringArgumentType.word())
                                .executes(PolitCommands::kickMember)))
                .then(Commands.literal("disband")
                        .executes(PolitCommands::disbandNation))
                .then(Commands.literal("info")
                        .executes(ctx -> showInfo(ctx, null))
                        .then(Commands.argument("nation", StringArgumentType.greedyString())
                                .executes(ctx -> showInfo(ctx, StringArgumentType.getString(ctx, "nation")))))
                .then(Commands.literal("balance").executes(PolitCommands::showBalance))
                .then(Commands.literal("bal").executes(PolitCommands::showBalance))
                .then(Commands.literal("pay")
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("amount", LongArgumentType.longArg(1L))
                                        .executes(PolitCommands::payPlayer))))
                .then(Commands.literal("deposit")
                        .then(Commands.argument("amount", LongArgumentType.longArg(1L))
                                .executes(PolitCommands::deposit)))
                .then(Commands.literal("withdraw")
                        .then(Commands.argument("amount", LongArgumentType.longArg(1L))
                                .executes(PolitCommands::withdraw)))
                .then(Commands.literal("eco")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.literal("give")
                                .then(Commands.argument("amount", LongArgumentType.longArg(1L))
                                        .executes(ctx -> adminEcoSelf(ctx, EcoOp.GIVE)))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(Commands.argument("amount", LongArgumentType.longArg(1L))
                                                .executes(ctx -> adminEco(ctx, EcoOp.GIVE)))))
                        .then(Commands.literal("take")
                                .then(Commands.argument("amount", LongArgumentType.longArg(1L))
                                        .executes(ctx -> adminEcoSelf(ctx, EcoOp.TAKE)))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(Commands.argument("amount", LongArgumentType.longArg(1L))
                                                .executes(ctx -> adminEco(ctx, EcoOp.TAKE)))))
                        .then(Commands.literal("set")
                                .then(Commands.argument("amount", LongArgumentType.longArg(0L))
                                        .executes(ctx -> adminEcoSelf(ctx, EcoOp.SET)))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(Commands.argument("amount", LongArgumentType.longArg(0L))
                                                .executes(ctx -> adminEco(ctx, EcoOp.SET))))))
                .then(Commands.literal("give")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.argument("amount", LongArgumentType.longArg(1L))
                                .executes(ctx -> adminEcoSelf(ctx, EcoOp.GIVE)))
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("amount", LongArgumentType.longArg(1L))
                                        .executes(ctx -> adminEco(ctx, EcoOp.GIVE)))))
                .then(Commands.literal("tickday")
                        .requires(src -> src.hasPermission(2))
                        .executes(PolitCommands::adminTickDay))
                .then(Commands.literal("admin")
                        .requires(src -> src.hasPermission(2))
                        .executes(PolitCommands::openAdminMenu))
                .then(Commands.literal("war")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.literal("start")
                                .then(Commands.argument("attacker", StringArgumentType.word())
                                        .then(Commands.argument("defender", StringArgumentType.word())
                                                .executes(ctx -> adminStartWar(ctx, true)))))
                        .then(Commands.literal("schedule")
                                .then(Commands.argument("attacker", StringArgumentType.word())
                                        .then(Commands.argument("defender", StringArgumentType.word())
                                                .executes(ctx -> adminStartWar(ctx, false))))))
        );

        dispatcher.register(Commands.literal("admin")
                .requires(src -> src.hasPermission(2))
                .executes(PolitCommands::openAdminMenu));

        var pcCmd = dispatcher.register(Commands.literal("politcoins")
                .executes(PolitCommands::showBalance)
                .then(Commands.literal("pay")
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("amount", LongArgumentType.longArg(1L))
                                        .executes(PolitCommands::payPlayer))))
                .then(Commands.literal("give")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.argument("amount", LongArgumentType.longArg(1L))
                                .executes(ctx -> adminEcoSelf(ctx, EcoOp.GIVE))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> adminEco(ctx, EcoOp.GIVE))))
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("amount", LongArgumentType.longArg(1L))
                                        .executes(ctx -> adminEco(ctx, EcoOp.GIVE)))))
                .then(Commands.literal("take")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.argument("amount", LongArgumentType.longArg(1L))
                                .executes(ctx -> adminEcoSelf(ctx, EcoOp.TAKE))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> adminEco(ctx, EcoOp.TAKE))))
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("amount", LongArgumentType.longArg(1L))
                                        .executes(ctx -> adminEco(ctx, EcoOp.TAKE)))))
                .then(Commands.literal("set")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.argument("amount", LongArgumentType.longArg(0L))
                                .executes(ctx -> adminEcoSelf(ctx, EcoOp.SET))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> adminEco(ctx, EcoOp.SET))))
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("amount", LongArgumentType.longArg(0L))
                                        .executes(ctx -> adminEco(ctx, EcoOp.SET)))))
        );
        dispatcher.register(Commands.literal("pc").redirect(pcCmd).executes(PolitCommands::showBalance));
    }

    private enum EcoOp { GIVE, TAKE, SET }

    private static int openMenu(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ModNetwork.sendOpenMenu(player);
        return 1;
    }

    private static int openAdminMenu(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ModNetwork.sendOpenAdminMenu(player);
        return 1;
    }

    private static int setCapitalChunk(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ActionResult res = NationSavedData.get(player.getServer())
                .setCapital(player, player.serverLevel().dimension().location(), player.chunkPosition());
        ModNetwork.sendSync(player, res);
        return reply(ctx.getSource(), res);
    }

    private static int adminStartWar(CommandContext<CommandSourceStack> ctx, boolean now) {
        String aStr = StringArgumentType.getString(ctx, "attacker");
        String dStr = StringArgumentType.getString(ctx, "defender");
        NationSavedData data = NationSavedData.get(ctx.getSource().getServer());
        Nation a = data.findNationByNameOrTag(aStr);
        Nation b = data.findNationByNameOrTag(dStr);
        if (a == null || b == null) {
            return reply(ctx.getSource(), ActionResult.fail("politmod.msg.nation_not_found", a == null ? aStr : dStr));
        }
        return reply(ctx.getSource(), data.createOrScheduleWar(ctx.getSource().getServer(), a, b, now));
    }

    private static int adminTickDay(CommandContext<CommandSourceStack> ctx) {
        var server = ctx.getSource().getServer();
        NationSavedData data = NationSavedData.get(server);
        int nations = data.runDailyResourceProduction(server);
        data.tickSmelters(server);
        data.tickEconomyIncome(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ModNetwork.sendHud(player);
        }
        ctx.getSource().sendSuccess(() -> Component.translatable("politmod.msg.admin_tickday", nations)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int createNation(CommandContext<CommandSourceStack> ctx, String name, String tag) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        NationSavedData data = NationSavedData.get(player.getServer());
        ActionResult result = data.createNation(player, name, tag, NationPalette.COLORS[0]);
        ModNetwork.sendHud(player);
        return reply(ctx.getSource(), result);
    }

    private static int invitePlayer(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer actor = ctx.getSource().getPlayerOrException();
        ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
        ActionResult result = NationSavedData.get(actor.getServer()).invitePlayer(actor, target);
        return reply(ctx.getSource(), result);
    }

    private static int acceptInvite(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        String query = StringArgumentType.getString(ctx, "nation");
        NationSavedData data = NationSavedData.get(player.getServer());
        Nation target = data.getNationByNameOrTag(query);
        if (target == null) {
            return reply(ctx.getSource(), ActionResult.fail("politmod.msg.nation_not_found"));
        }
        ActionResult result = data.acceptInvite(player, target.getId());
        ModNetwork.sendHud(player);
        return reply(ctx.getSource(), result);
    }

    private static int declineInvite(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        String query = StringArgumentType.getString(ctx, "nation");
        NationSavedData data = NationSavedData.get(player.getServer());
        Nation target = data.getNationByNameOrTag(query);
        if (target == null) {
            return reply(ctx.getSource(), ActionResult.fail("politmod.msg.nation_not_found"));
        }
        return reply(ctx.getSource(), data.declineInvite(player, target.getId()));
    }

    private static int claimCurrentChunk(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ActionResult result = NationSavedData.get(player.getServer())
                .claimChunk(player, player.serverLevel().dimension().location(), player.chunkPosition());
        ModNetwork.sendHud(player);
        return reply(ctx.getSource(), result);
    }

    private static int unclaimCurrentChunk(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ActionResult result = NationSavedData.get(player.getServer())
                .unclaimChunk(player, player.serverLevel().dimension().location(), player.chunkPosition());
        ModNetwork.sendHud(player);
        return reply(ctx.getSource(), result);
    }

    private static int leaveNation(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ActionResult result = NationSavedData.get(player.getServer()).leaveNation(player);
        ModNetwork.sendHud(player);
        return reply(ctx.getSource(), result);
    }

    private static int kickMember(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer actor = ctx.getSource().getPlayerOrException();
        String targetName = StringArgumentType.getString(ctx, "playerName");
        NationSavedData data = NationSavedData.get(actor.getServer());
        Nation nation = data.getNationByMember(actor.getUUID());
        if (nation == null) {
            return reply(ctx.getSource(), ActionResult.fail("politmod.msg.not_in_nation"));
        }

        UUID targetId = null;
        for (Map.Entry<UUID, ?> entry : nation.getMembers().entrySet()) {
            if (nation.getMemberName(entry.getKey()).equalsIgnoreCase(targetName)) {
                targetId = entry.getKey();
                break;
            }
        }
        if (targetId == null) {
            return reply(ctx.getSource(), ActionResult.fail("politmod.msg.member_not_found"));
        }
        ActionResult result = data.kickMember(actor, targetId);
        ServerPlayer kickedOnline = actor.getServer().getPlayerList().getPlayer(targetId);
        if (kickedOnline != null) {
            ModNetwork.sendHud(kickedOnline);
        }
        return reply(ctx.getSource(), result);
    }

    private static int disbandNation(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ActionResult result = NationSavedData.get(player.getServer()).disbandNation(player);
        ModNetwork.sendHud(player);
        return reply(ctx.getSource(), result);
    }

    private static int showInfo(CommandContext<CommandSourceStack> ctx, String query) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        NationSavedData data = NationSavedData.get(player.getServer());
        Nation nation = (query == null) ? data.getNationByMember(player.getUUID()) : data.getNationByNameOrTag(query);
        if (nation == null) {
            return reply(ctx.getSource(), ActionResult.fail("politmod.msg.nation_not_found"));
        }
        ctx.getSource().sendSuccess(() -> Component.translatable(
                "politmod.msg.info_summary",
                nation.getTag(),
                nation.getName(),
                nation.getMemberName(nation.getLeaderId()),
                nation.getMembers().size(),
                nation.getClaims().size(),
                nation.getMaxClaims(),
                nation.getTreasury()
        ), false);
        return 1;
    }

    private static int showBalance(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        long coins = NationSavedData.get(player.getServer()).getCoins(player.getUUID());
        ctx.getSource().sendSuccess(() -> Component.translatable("politmod.msg.balance", coins)
                .withStyle(ChatFormatting.GOLD), false);
        return 1;
    }

    private static int payPlayer(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer sender = ctx.getSource().getPlayerOrException();
        ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
        long amount = LongArgumentType.getLong(ctx, "amount");
        ActionResult result = NationSavedData.get(sender.getServer()).payPlayer(sender, target, amount);
        ModNetwork.sendHud(sender);
        if (result.success()) {
            ModNetwork.sendHud(target);
        }
        return reply(ctx.getSource(), result);
    }

    private static int deposit(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        long amount = LongArgumentType.getLong(ctx, "amount");
        ActionResult result = NationSavedData.get(player.getServer()).depositToNation(player, amount);
        ModNetwork.sendHud(player);
        return reply(ctx.getSource(), result);
    }

    private static int withdraw(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        long amount = LongArgumentType.getLong(ctx, "amount");
        ActionResult result = NationSavedData.get(player.getServer()).withdrawFromNation(player, amount);
        ModNetwork.sendHud(player);
        return reply(ctx.getSource(), result);
    }

    private static int adminEcoSelf(CommandContext<CommandSourceStack> ctx, EcoOp op) throws CommandSyntaxException {
        ServerPlayer target = ctx.getSource().getPlayerOrException();
        return applyAdminEco(ctx.getSource(), target, LongArgumentType.getLong(ctx, "amount"), op);
    }

    private static int adminEco(CommandContext<CommandSourceStack> ctx, EcoOp op) throws CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
        return applyAdminEco(ctx.getSource(), target, LongArgumentType.getLong(ctx, "amount"), op);
    }

    private static int applyAdminEco(CommandSourceStack source, ServerPlayer target, long amount, EcoOp op) {
        NationSavedData data = NationSavedData.get(target.getServer());
        switch (op) {
            case GIVE -> data.addCoins(target.getUUID(), amount);
            case TAKE -> data.addCoins(target.getUUID(), -amount);
            case SET -> data.setCoins(target.getUUID(), amount);
        }
        long newBal = data.getCoins(target.getUUID());
        ModNetwork.sendHud(target);
        source.sendSuccess(() -> Component.translatable(
                "politmod.msg.eco_updated",
                target.getGameProfile().getName(),
                newBal
        ).withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int reply(CommandSourceStack source, ActionResult result) {
        if (result.success()) {
            source.sendSuccess(() -> result.message().copy().withStyle(ChatFormatting.GREEN), false);
            return 1;
        } else {
            source.sendFailure(result.message());
            return 0;
        }
    }
}
