package com.ganhaoton.listentome.network;

import com.ganhaoton.listentome.Debug;
import com.ganhaoton.listentome.ListenToMe;
import com.ganhaoton.listentome.client.ClientHandler;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** 三种客户端定向载荷，内容统一用 JSON 字符串承载，避免复杂的编解码器。 */
public final class ModPayloads {
    private ModPayloads() {
    }

    /** 字符串长度上限（字符数），编解码必须使用同一个值：无参 writeUtf 默认上限只有 32767。 */
    private static final int MAX_JSON = 1_000_000;

    private static StreamCodec<RegistryFriendlyByteBuf, String> stringCodec() {
        return new StreamCodec<>() {
            @Override
            public String decode(RegistryFriendlyByteBuf buf) {
                return buf.readUtf(MAX_JSON);
            }

            @Override
            public void encode(RegistryFriendlyByteBuf buf, String value) {
                buf.writeUtf(value == null ? "" : value, MAX_JSON);
            }
        };
    }

    public record ShowChatPayload(String json) implements CustomPacketPayload {
        public static final Type<ShowChatPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(ListenToMe.MODID, "show_chat"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ShowChatPayload> CODEC =
                new StreamCodec<>() {
                    private final StreamCodec<RegistryFriendlyByteBuf, String> inner = stringCodec();

                    @Override
                    public ShowChatPayload decode(RegistryFriendlyByteBuf buf) {
                        return new ShowChatPayload(inner.decode(buf));
                    }

                    @Override
                    public void encode(RegistryFriendlyByteBuf buf, ShowChatPayload value) {
                        inner.encode(buf, value.json);
                    }
                };

        @Override
        public Type<ShowChatPayload> type() {
            return TYPE;
        }
    }

    public record ShowAchievementPayload(String json) implements CustomPacketPayload {
        public static final Type<ShowAchievementPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(ListenToMe.MODID, "show_achievement"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ShowAchievementPayload> CODEC =
                new StreamCodec<>() {
                    private final StreamCodec<RegistryFriendlyByteBuf, String> inner = stringCodec();

                    @Override
                    public ShowAchievementPayload decode(RegistryFriendlyByteBuf buf) {
                        return new ShowAchievementPayload(inner.decode(buf));
                    }

                    @Override
                    public void encode(RegistryFriendlyByteBuf buf, ShowAchievementPayload value) {
                        inner.encode(buf, value.json);
                    }
                };

        @Override
        public Type<ShowAchievementPayload> type() {
            return TYPE;
        }
    }

    public record SyncListPayload(String json) implements CustomPacketPayload {
        public static final Type<SyncListPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(ListenToMe.MODID, "sync_list"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SyncListPayload> CODEC =
                new StreamCodec<>() {
                    private final StreamCodec<RegistryFriendlyByteBuf, String> inner = stringCodec();

                    @Override
                    public SyncListPayload decode(RegistryFriendlyByteBuf buf) {
                        return new SyncListPayload(inner.decode(buf));
                    }

                    @Override
                    public void encode(RegistryFriendlyByteBuf buf, SyncListPayload value) {
                        inner.encode(buf, value.json);
                    }
                };

        @Override
        public Type<SyncListPayload> type() {
            return TYPE;
        }
    }

    /** 客户端 → 服务端：按 chatlist 里的 sha256 比对后，请求差异文件。 */
    public record SyncRequestPayload(String json) implements CustomPacketPayload {
        public static final Type<SyncRequestPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(ListenToMe.MODID, "sync_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SyncRequestPayload> CODEC =
                new StreamCodec<>() {
                    private final StreamCodec<RegistryFriendlyByteBuf, String> inner = stringCodec();

                    @Override
                    public SyncRequestPayload decode(RegistryFriendlyByteBuf buf) {
                        return new SyncRequestPayload(inner.decode(buf));
                    }

                    @Override
                    public void encode(RegistryFriendlyByteBuf buf, SyncRequestPayload value) {
                        inner.encode(buf, value.json);
                    }
                };

        @Override
        public Type<SyncRequestPayload> type() {
            return TYPE;
        }
    }

    /** 服务端 → 客户端：下发差异文件的完整 JSON 与 sha256。 */
    public record SyncFilesPayload(String json) implements CustomPacketPayload {
        public static final Type<SyncFilesPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(ListenToMe.MODID, "sync_files"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SyncFilesPayload> CODEC =
                new StreamCodec<>() {
                    private final StreamCodec<RegistryFriendlyByteBuf, String> inner = stringCodec();

                    @Override
                    public SyncFilesPayload decode(RegistryFriendlyByteBuf buf) {
                        return new SyncFilesPayload(inner.decode(buf));
                    }

                    @Override
                    public void encode(RegistryFriendlyByteBuf buf, SyncFilesPayload value) {
                        inner.encode(buf, value.json);
                    }
                };

        @Override
        public Type<SyncFilesPayload> type() {
            return TYPE;
        }
    }

    /** 客户端 → 服务端：对话已读完，请求发放关联成就。 */
    public record DialogueFinishedPayload(String chatId) implements CustomPacketPayload {
        public static final Type<DialogueFinishedPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(ListenToMe.MODID, "dialogue_finished"));
        public static final StreamCodec<RegistryFriendlyByteBuf, DialogueFinishedPayload> CODEC =
                new StreamCodec<>() {
                    private final StreamCodec<RegistryFriendlyByteBuf, String> inner = stringCodec();

                    @Override
                    public DialogueFinishedPayload decode(RegistryFriendlyByteBuf buf) {
                        return new DialogueFinishedPayload(inner.decode(buf));
                    }

                    @Override
                    public void encode(RegistryFriendlyByteBuf buf, DialogueFinishedPayload value) {
                        inner.encode(buf, value.chatId);
                    }
                };

        @Override
        public Type<DialogueFinishedPayload> type() {
            return TYPE;
        }
    }

    /** 服务端 → 客户端：让这个客户端故意崩溃（clean all 的恶作剧效果，只影响执行者本人）。 */
    public record CrashPayload(String message) implements CustomPacketPayload {
        public static final Type<CrashPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(ListenToMe.MODID, "crash"));
        public static final StreamCodec<RegistryFriendlyByteBuf, CrashPayload> CODEC =
                new StreamCodec<>() {
                    private final StreamCodec<RegistryFriendlyByteBuf, String> inner = stringCodec();

                    @Override
                    public CrashPayload decode(RegistryFriendlyByteBuf buf) {
                        return new CrashPayload(inner.decode(buf));
                    }

                    @Override
                    public void encode(RegistryFriendlyByteBuf buf, CrashPayload value) {
                        inner.encode(buf, value.message);
                    }
                };

        @Override
        public Type<CrashPayload> type() {
            return TYPE;
        }
    }

    @EventBusSubscriber(modid = ListenToMe.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        private Registration() {
        }

        @SubscribeEvent
        public static void register(RegisterPayloadHandlersEvent event) {
            Debug.log("NET", "注册网络载荷开始");
            PayloadRegistrar registrar = event.registrar("1");
            registrar.playToClient(ShowChatPayload.TYPE, ShowChatPayload.CODEC,
                    (payload, context) -> withClient(context, () -> ClientHandler.onChatPayload(payload.json())));
            registrar.playToClient(ShowAchievementPayload.TYPE, ShowAchievementPayload.CODEC,
                    (payload, context) -> withClient(context, () -> ClientHandler.onAchievementPayload(payload.json())));
            registrar.playToClient(SyncListPayload.TYPE, SyncListPayload.CODEC,
                    (payload, context) -> withClient(context, () -> ClientHandler.onSyncListPayload(payload.json())));
            registrar.playToServer(SyncRequestPayload.TYPE, SyncRequestPayload.CODEC,
                    (payload, context) -> context.enqueueWork(() ->
                            ListenToMe.onSyncRequest(context.player(), payload.json())));
            registrar.playToClient(SyncFilesPayload.TYPE, SyncFilesPayload.CODEC,
                    (payload, context) -> withClient(context, () -> ClientHandler.onSyncFilesPayload(payload.json())));
            registrar.playToServer(DialogueFinishedPayload.TYPE, DialogueFinishedPayload.CODEC,
                    (payload, context) -> context.enqueueWork(() ->
                            ListenToMe.onDialogueFinished(context.player(), payload.chatId())));
            registrar.playToClient(CrashPayload.TYPE, CrashPayload.CODEC,
                    (payload, context) -> withClient(context, () -> ClientHandler.onCrashPayload(payload.message())));
            Debug.log("NET", "注册网络载荷完成");
        }

        private static void withClient(IPayloadContext context, Runnable action) {
            if (!FMLLoader.getDist().isClient()) return;
            context.enqueueWork(action);
        }
    }
}
