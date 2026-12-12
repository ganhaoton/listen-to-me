package com.ganhaoton.listentome.command;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.ganhaoton.listentome.Debug;
import com.ganhaoton.listentome.ListenToMe;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.synchronization.ArgumentTypeInfo;
import net.minecraft.commands.synchronization.ArgumentTypeInfos;
import net.minecraft.commands.synchronization.SingletonArgumentInfo;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * 可含冒号的 ID 参数（如 listentome:debug）。Brigadier 的 string() 会在冒号处截断，
 * 所以自定义读取到空格为止。关键：自定义 ArgumentType 必须注册 ArgumentTypeInfo，
 * 否则服务端同步命令树给客户端时 ArgumentTypeInfos.byClass 抛异常，进世界失败（表现为"无效的玩家数据"）。
 */
public final class IdArgument implements ArgumentType<String> {
    private static final List<String> EXAMPLES = List.of("listentome:debug", "mydialog", "ns:path");

    private static final DeferredRegister<ArgumentTypeInfo<?, ?>> ARGUMENT_TYPES =
            DeferredRegister.create(Registries.COMMAND_ARGUMENT_TYPE, ListenToMe.MODID);

    @SuppressWarnings("rawtypes")
    private static final DeferredHolder<ArgumentTypeInfo<?, ?>, SingletonArgumentInfo<IdArgument>> INFO =
            ARGUMENT_TYPES.register("id", () -> ArgumentTypeInfos.registerByClass(
                    IdArgument.class, SingletonArgumentInfo.contextFree(IdArgument::new)));

    /** 在主类的 mod event bus 上调用，双端都会注册。 */
    public static void register(IEventBus modEventBus) {
        ARGUMENT_TYPES.register(modEventBus);
        Debug.log("CMD", "已注册 IdArgument 的 ArgumentTypeInfo");
    }

    public static IdArgument id() {
        return new IdArgument();
    }

    public static String getId(CommandContext<?> context, String name) {
        return context.getArgument(name, String.class);
    }

    @Override
    public String parse(StringReader reader) throws CommandSyntaxException {
        if (reader.canRead() && (reader.peek() == '"' || reader.peek() == '\'')) {
            return reader.readQuotedString();
        }
        int start = reader.getCursor();
        while (reader.canRead() && reader.peek() != ' ') {
            reader.skip();
        }
        String value = reader.getString().substring(start, reader.getCursor());
        if (value.isEmpty()) {
            throw CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownArgument().createWithContext(reader);
        }
        return value;
    }

    @Override
    public <S> CompletableFuture<Suggestions> listSuggestions(CommandContext<S> context, SuggestionsBuilder builder) {
        // 只提示真实存在的 ID，不再显示 mydialog / ns:path 这类占位符（点了会报"对话不存在"）
        var ids = new java.util.ArrayList<String>();
        ids.addAll(com.ganhaoton.listentome.data.DataManager.INSTANCE.chatIds());
        ids.addAll(com.ganhaoton.listentome.data.DataManager.INSTANCE.achievementIds());
        return SharedSuggestionProvider.suggest(ids, builder);
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }
}
