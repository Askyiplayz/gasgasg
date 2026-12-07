package dev.skycompany.advrewards;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Player self-service commands and permission-level-2 administrator grants. */
public final class RewardCommands {
    private RewardCommands() {}
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var root = Commands.literal("advrewards").executes(ctx -> help(ctx.getSource()));
        root.then(Commands.literal("help").executes(ctx -> help(ctx.getSource())));
        root.then(Commands.literal("recover").executes(ctx -> RewardService.recover(ctx.getSource().getPlayerOrException())));
        root.then(Commands.literal("status").executes(ctx -> {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            var owned = RewardLedger.get(player.server).owned(player.getUUID());
            long waiting = owned.stream().filter(r -> r.state == RewardLedger.State.WAITING).count();
            long issued = owned.stream().filter(r -> r.state == RewardLedger.State.ISSUED).count();
            long opened = owned.stream().filter(r -> r.state == RewardLedger.State.OPENED).count();
            long claimed = owned.stream().filter(r -> r.state == RewardLedger.State.CLAIMED).count();
            ctx.getSource().sendSuccess(() -> Component.literal("Rewards: " + waiting + " waiting for space, "
                + issued + " unopened, " + opened + " unclaimed, " + claimed + " collected. Use /advrewards recover."), false);
            return 1;
        }));
        root.then(Commands.literal("cleanup").executes(ctx -> {
            int count = RewardService.cleanup(ctx.getSource().getPlayerOrException());
            ctx.getSource().sendSuccess(() -> Component.literal("Removed " + count + " already-opened chest token(s). Unclaimed loot is unchanged."), false);
            return count;
        }));
        root.then(Commands.literal("classify").then(Commands.argument("advancement", ResourceLocationArgument.id())
            .suggests((ctx, builder) -> net.minecraft.commands.SharedSuggestionProvider.suggestResource(
                ctx.getSource().getServer().getAdvancements().getAllAdvancements().stream().map(a -> a.getId()), builder))
            .executes(ctx -> {
                var id = ResourceLocationArgument.getId(ctx, "advancement");
                var advancement = ctx.getSource().getServer().getAdvancements().getAdvancement(id);
                if (advancement == null) {
                    ctx.getSource().sendFailure(Component.literal("Unknown advancement: " + id)); return 0;
                }
                Tier tier = DifficultyClassifier.classify(advancement);
                boolean excluded = DifficultyClassifier.excluded(id);
                ctx.getSource().sendSuccess(() -> Component.literal(id + " -> " + tier.id()
                    + (excluded ? " (excluded from awards)" : "")
                    + (!RewardConfig.ENABLED.get() || !RewardConfig.TIERS.get(tier).enabled().get() ? " (awards disabled)" : "")), false);
                return 1;
            })));
        var upgrade = Commands.literal("upgrade");
        for (Tier tier : Tier.values()) {
            if (tier == Tier.LEGENDARY) continue;
            upgrade.then(Commands.literal(tier.id()).executes(ctx -> RewardService.upgrade(ctx.getSource().getPlayerOrException(), tier)));
        }
        root.then(upgrade);
        root.then(Commands.literal("history").executes(ctx -> history(ctx.getSource(), 10))
            .then(Commands.argument("count", IntegerArgumentType.integer(1, 50))
                .executes(ctx -> history(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "count")))));
        root.then(Commands.literal("leaderboard").executes(ctx -> leaderboard(ctx.getSource())));
        root.then(Commands.literal("collection").executes(ctx -> collection(ctx.getSource())));
        var give = Commands.literal("give").requires(source -> source.hasPermission(2));
        var targets = Commands.argument("players", EntityArgument.players());
        for (Tier tier : Tier.values()) {
            targets.then(Commands.literal(tier.id())
                .executes(ctx -> grant(ctx.getSource(), EntityArgument.getPlayers(ctx, "players"), tier, 1))
                .then(Commands.argument("count", IntegerArgumentType.integer(1, 64))
                    .executes(ctx -> grant(ctx.getSource(), EntityArgument.getPlayers(ctx, "players"), tier,
                        IntegerArgumentType.getInteger(ctx, "count")))));
        }
        root.then(give.then(targets));
        dispatcher.register(root);
    }
    private static int grant(CommandSourceStack source, java.util.Collection<ServerPlayer> players, Tier tier, int count) {
        for (ServerPlayer player : players) RewardService.grant(player, tier, count);
        source.sendSuccess(() -> Component.literal("Granted " + count + " " + tier.id()
            + " chest(s) each to " + players.size() + " player(s)."), true);
        return players.size();
    }
    private static int history(CommandSourceStack source, int count) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        var owned = new java.util.ArrayList<>(RewardLedger.get(player.server).owned(player.getUUID()));
        java.util.Collections.reverse(owned); // newest first
        if (owned.isEmpty()) { source.sendSuccess(() -> Component.literal("No reward history yet."), false); return 0; }
        var format = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(java.time.ZoneId.systemDefault());
        int shown = Math.min(count, owned.size());
        source.sendSuccess(() -> Component.literal("Last " + shown + " of " + owned.size() + " reward chest(s):"), false);
        for (int i = 0; i < shown; i++) {
            var r = owned.get(i);
            String when = r.time <= 0 ? "unknown time" : format.format(java.time.Instant.ofEpochMilli(r.time));
            String state = switch (r.state) { case WAITING -> "waiting for space"; case ISSUED -> "unopened"; case OPENED -> "unclaimed loot"; case CLAIMED -> "collected"; };
            String origin = r.source.isEmpty() ? r.advancement : r.advancement + " (" + r.source + ")";
            source.sendSuccess(() -> Component.literal(when + "  ").withStyle(net.minecraft.ChatFormatting.GRAY)
                .append(r.tier.title()).append(Component.literal("  " + origin + "  [" + state + "]")), false);
        }
        return shown;
    }
    private static int leaderboard(CommandSourceStack source) {
        var board = RewardLedger.get(source.getServer()).leaderboard(10);
        if (board.isEmpty()) { source.sendSuccess(() -> Component.literal("Nobody has an Epic or Legendary chest yet."), false); return 0; }
        var ledger = RewardLedger.get(source.getServer());
        source.sendSuccess(() -> Component.literal("Top chest collectors (Legendary first, then Epic):").withStyle(net.minecraft.ChatFormatting.GOLD), false);
        int rank = 1;
        for (var score : board) {
            int place = rank++;
            source.sendSuccess(() -> Component.literal(place + ". " + ledger.name(score.owner()) + " - ")
                .append(Component.literal(score.legendary() + " Legendary").withStyle(Tier.LEGENDARY.color))
                .append(Component.literal(", "))
                .append(Component.literal(score.epic() + " Epic").withStyle(Tier.EPIC.color)), false);
        }
        return board.size();
    }
    private static int collection(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        var ledger = RewardLedger.get(player.server);
        var got = ledger.collected(player.getUUID());
        var line = Component.literal("Collection: ");
        for (Tier tier : Tier.values()) {
            boolean has = got.contains(tier.id());
            line.append(Component.literal((has ? "[x] " : "[ ] ")).withStyle(has ? tier.color : net.minecraft.ChatFormatting.DARK_GRAY))
                .append(tier.title()).append(Component.literal("  "));
        }
        var done = ledger.collectionDone(player.getUUID());
        source.sendSuccess(() -> line.copy().append(Component.literal(done ? "- completed!" : "- open one chest of each tier to complete it")), false);
        return got.size();
    }
    private static int help(CommandSourceStack source) {
        source.sendSuccess(() -> Component.literal("Advancement Rewards commands:\n"
            + "/advrewards recover - deliver waiting chests / reopen unclaimed loot\n"
            + "/advrewards status - show your reward counts\n"
            + "/advrewards cleanup - remove your already-opened chest tokens\n"
            + "/advrewards classify <advancement> - show its configured tier\n"
            + "/advrewards upgrade <tier> - combine unopened chests into the next tier\n"
            + "/advrewards history [count] - your recent reward chests\n"
            + "/advrewards collection - your chest collection progress\n"
            + "/advrewards leaderboard - top Epic/Legendary chest holders"
            + (source.hasPermission(2) ? "\n/advrewards give <players> <tier> [count] - admin grant (1-64 per player)" : "")), false);
        return 1;
    }
}
