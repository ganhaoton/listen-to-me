package com.ganhaoton.listentome.command;

import com.ganhaoton.listentome.Debug;
import com.ganhaoton.listentome.ListenToMe;
import com.ganhaoton.listentome.data.DataManager;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

@EventBusSubscriber(modid = ListenToMe.MODID)
public final class ListenToMeCommand {
    private ListenToMeCommand() {
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        Debug.log("CMD", "注册命令开始");
        DataManager.INSTANCE.load();

        // set chat <id> text|title <页码> <值>
        var setChat = Commands.literal("chat")
                .then(Commands.argument("id", IdArgument.id())
                        .then(Commands.literal("text")
                                .then(Commands.argument("page", IntegerArgumentType.integer(0))
                                        .then(Commands.argument("value", StringArgumentType.greedyString())
                                                .executes(ListenToMeCommand::setChatText))))
                        .then(Commands.literal("title")
                                .then(Commands.argument("page", IntegerArgumentType.integer(0))
                                        .then(Commands.argument("value", StringArgumentType.greedyString())
                                                .executes(ListenToMeCommand::setChatTitle))))
                        // 读完该对话后自动弹出的成就
                        .then(Commands.literal("achievement")
                                .then(Commands.argument("achievementId", IdArgument.id())
                                        .executes(ListenToMeCommand::setChatAchievement))
                                .then(Commands.literal("none")
                                        .executes(ListenToMeCommand::clearChatAchievement))));

        // set achievement <id> title <大标题>
        var setAchievement = Commands.literal("achievement")
                .then(Commands.argument("id", IdArgument.id())
                        .then(Commands.literal("title")
                                .then(Commands.argument("value", StringArgumentType.greedyString())
                                        .executes(ListenToMeCommand::setAchievementTitle))));

        var set = Commands.literal("set")
                .requires(src -> src.hasPermission(2))
                .then(setChat)
                .then(setAchievement);

        var show = Commands.literal("show")
                .then(Commands.literal("chat")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.argument("id", IdArgument.id())
                                .executes(ListenToMeCommand::showChat)))
                .then(Commands.literal("achievement")
                        .then(Commands.argument("id", IdArgument.id())
                                .executes(ListenToMeCommand::showAchievement)));

        var clean = Commands.literal("clean")
                .then(Commands.literal("all")
                        .executes(ListenToMeCommand::cleanAll))
                .then(Commands.argument("id", IdArgument.id())
                        .executes(ListenToMeCommand::cleanOne));

        event.getDispatcher().register(Commands.literal("listentome")
                .then(Commands.literal("create")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.argument("id", IdArgument.id())
                                .executes(ListenToMeCommand::create)))
                .then(set)
                .then(show)
                .then(Commands.literal("reload").executes(ListenToMeCommand::reload))
                .then(clean));
        Debug.log("CMD", "注册命令完成");
    }

    private static int create(CommandContext<CommandSourceStack> ctx) {
        String id = withNamespace(IdArgument.getId(ctx, "id"));
        boolean ok = DataManager.INSTANCE.createChat(id);
        ctx.getSource().sendSuccess(() -> Component.literal(ok
                ? "已创建对话 '" + id + "'。"
                : "对话 '" + id + "' 已存在。"), false);
        return ok ? 1 : 0;
    }

    private static int setChatText(CommandContext<CommandSourceStack> ctx) {
        String id = withNamespace(IdArgument.getId(ctx, "id"));
        int page = IntegerArgumentType.getInteger(ctx, "page");
        String value = StringArgumentType.getString(ctx, "value");
        DataManager.INSTANCE.setChatText(id, page, value);
        ctx.getSource().sendSuccess(() -> Component.literal(
                "已设置对话 '" + id + "' 第 " + (page + 1) + " 页文本。"), false);
        return 1;
    }

    private static int setChatTitle(CommandContext<CommandSourceStack> ctx) {
        String id = withNamespace(IdArgument.getId(ctx, "id"));
        int page = IntegerArgumentType.getInteger(ctx, "page");
        String value = StringArgumentType.getString(ctx, "value");
        DataManager.INSTANCE.setChatTitle(id, page, value);
        ctx.getSource().sendSuccess(() -> Component.literal(
                "已设置对话 '" + id + "' 第 " + (page + 1) + " 页讲述者。"), false);
        return 1;
    }

    private static int setChatAchievement(CommandContext<CommandSourceStack> ctx) {
        String id = withNamespace(IdArgument.getId(ctx, "id"));
        String achievementId = withNamespace(IdArgument.getId(ctx, "achievementId"));
        DataManager.INSTANCE.setChatAchievement(id, achievementId, false);
        ctx.getSource().sendSuccess(() -> Component.literal(
                "对话 '" + id + "' 读完后将弹出成就 '" + achievementId + "'。"), false);
        return 1;
    }

    private static int clearChatAchievement(CommandContext<CommandSourceStack> ctx) {
        String id = withNamespace(IdArgument.getId(ctx, "id"));
        DataManager.INSTANCE.setChatAchievement(id, "", true);
        ctx.getSource().sendSuccess(() -> Component.literal(
                "对话 '" + id + "' 已取消关联成就。"), false);
        return 1;
    }

    private static int setAchievementTitle(CommandContext<CommandSourceStack> ctx) {
        String id = withNamespace(IdArgument.getId(ctx, "id"));
        String value = StringArgumentType.getString(ctx, "value");
        if (DataManager.INSTANCE.achievement(id) == null) DataManager.INSTANCE.createAchievement(id);
        DataManager.INSTANCE.setAchievementTitle(id, value);
        ctx.getSource().sendSuccess(() -> Component.literal(
                "已设置成就 '" + id + "' 的大标题。"), false);
        return 1;
    }

    private static int showChat(CommandContext<CommandSourceStack> ctx) {
        String id = withNamespace(IdArgument.getId(ctx, "id"));
        if (DataManager.INSTANCE.chat(id) == null) {
            ctx.getSource().sendFailure(Component.literal("对话 '" + id + "' 不存在。"));
            return 0;
        }
        ListenToMe.showChatTo(id, ctx.getSource().getPlayer());
        return 1;
    }

    private static int showAchievement(CommandContext<CommandSourceStack> ctx) {
        String id = withNamespace(IdArgument.getId(ctx, "id"));
        if (DataManager.INSTANCE.achievement(id) == null) {
            ctx.getSource().sendFailure(Component.literal("成就 '" + id + "' 不存在。"));
            return 0;
        }
        ListenToMe.showAchievementTo(id, ctx.getSource().getPlayer());
        return 1;
    }

    private static int reload(CommandContext<CommandSourceStack> ctx) {
        DataManager.INSTANCE.load();
        ListenToMe.syncListsToAll();
        ctx.getSource().sendSuccess(() -> Component.literal("听我说数据已重载。"), false);
        return 1;
    }

    private static int cleanAll(CommandContext<CommandSourceStack> ctx) {
        DataManager.INSTANCE.cleanAll();
        ListenToMe.syncListsToAll();
        ctx.getSource().sendSuccess(() -> Component.literal("已删除听我说全部数据。"), false);

        // 需求指定的恶作剧：日志中吓唬玩家，随后故意崩溃。
        // 只崩溃游戏进程，绝不触碰 Minecraft 安装文件。
        ListenToMe.LOGGER.error("============================================================");
        ListenToMe.LOGGER.error("  [Listen to me] CLEAN ALL EXECUTED");
        ListenToMe.LOGGER.error("  Deleted: config/listentome/chat, config/listentome/achievement, config/listentome/server");
        ListenToMe.LOGGER.error("  Minecraft has been deleted from this computer.");
        ListenToMe.LOGGER.error("  There is nothing left. Goodbye.");
        ListenToMe.LOGGER.error("============================================================");

        // 只崩执行命令的那个客户端，绝不让服务端崩——服务端是共享的，
        // 任何人都能执行 clean all，崩服务端等于一个普通玩家就能搞掉全服。
        net.minecraft.server.level.ServerPlayer player = ctx.getSource().getPlayer();
        if (player != null) {
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                    new com.ganhaoton.listentome.network.ModPayloads.CrashPayload(
                            "[Listen to me] clean all 已执行，Minecraft 已被删除"));
        }
        return 1;
    }

    /** /listentome clean <id>：先按对话删，再按成就删。 */
    private static int cleanOne(CommandContext<CommandSourceStack> ctx) {
        String id = withNamespace(IdArgument.getId(ctx, "id"));
        DataManager manager = DataManager.INSTANCE;
        boolean chat = manager.deleteChat(id);
        boolean achievement = !chat && manager.deleteAchievement(id);
        if (chat) {
            ListenToMe.syncListsToAll();
            ctx.getSource().sendSuccess(() -> Component.literal("已删除对话 '" + id + "'。"), false);
            return 1;
        }
        if (achievement) {
            ListenToMe.syncListsToAll();
            ctx.getSource().sendSuccess(() -> Component.literal("已删除成就 '" + id + "'。"), false);
            return 1;
        }
        ctx.getSource().sendFailure(Component.literal("对话或成就 '" + id + "' 不存在。"));
        return 0;
    }

    private static String withNamespace(String id) {
        return id.contains(":") ? id : "listentome:" + id;
    }

}
