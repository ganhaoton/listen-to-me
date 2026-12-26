# Listen to me / 听我说

NeoForge 1.21.1 模组。独立于原版聊天/成就系统的一套对话框与成就 HUD，内容可由命令、JSON 文件或跨模组调用创建与触发。

## 环境

- JDK 21（`JAVA_HOME` 指向 JDK 21 后执行 `./gradlew build`）
- 目标：Minecraft 1.21.1 + NeoForge 21.1.235

## 命令

| 命令 | 作用 | 权限 |
| --- | --- | --- |
| `/listentome create <对话ID>` | 创建对话 | OP |
| `/listentome set chat <对话ID> text <页码> <内容>` | 设置对话页文本 | OP |
| `/listentome set chat <对话ID> title <页码> <讲述者>` | 设置对话页讲述者 | OP |
| `/listentome set chat <对话ID> achievement <成就ID>` | 设置读完该对话后弹出的成就 | OP |
| `/listentome set chat <对话ID> achievement none` | 取消关联成就 | OP |
| `/listentome set achievement <成就ID> title <大标题>` | 设置成就大标题 | OP |
| `/listentome show chat <对话ID>` | 触发对话 | OP |
| `/listentome show achievement <成就ID>` | 触发成就 | 所有人 |
| `/listentome reload` | 重载数据 | 所有人 |
| `/listentome clean <对话ID或成就ID>` | 删除单个对话或成就 | 所有人 |
| `/listentome clean all` | 删除本模组全部数据，并让执行者客户端崩溃（日志恶作剧；不影响服务端） | 所有人 |

ID 若不带命名空间，自动补 `listentome:`。已移除成就 subtitle 支持。对话显示时玩家移动被锁定，原版 HUD 隐藏。

## 数据文件

```
config/
└── listentome/
    ├── chat/<对话ID>.json
    ├── achievement/<成就ID>.json
    └── server/<服务器IP的SHA-256>.json
```

首次从旧版升级时，会自动把 `config/chat`、`config/achievement`、`config/server` 中的 JSON 复制到 `config/listentome/` 对应目录（不覆盖新目录已有文件，不删除旧文件）。

Windows 文件名不允许 `:`，因此 `listentome:debug` 落盘为 `listentome_debug.json`；JSON 内写入 `id` 字段保真，读取时优先采用。ID 中的 `/` 转义为 `$$`。

单页对话：

```json
{
  "id": "listentome:demo",
  "page": 1,
  "title": ["system", "#E6C875"],
  "text": ["看起来，测试通过了", "#FFFFFF"]
}
```

多页对话（`title`/`text` 写成数组的数组，`page` 为页数；可选 `achievement` 指定读完自动弹出的成就）：

```json
{
  "id": "listentome:debug",
  "page": 2,
  "achievement": "listentome:debug",
  "title": [["system", "#E6C875"], ["$playername$", "#E6C875"]],
  "text": [["看起来，测试通过了", "#FFFFFF"], ["这啥玩意？", "#FFFFFF"]]
}
```

一行内多段不同颜色：把 `text` 的对应页写成对象数组，每段各自带 `color`（可省略，默认白色）。单页与多页都可以用，且与旧的 `["文本","颜色"]` 写法完全兼容：

```json
{
  "id": "listentome:rich",
  "page": 1,
  "title": ["system", "#E6C875"],
  "text": [
    {"text": "你看到了 ", "color": "#FFFFFF"},
    {"text": "红色的字", "color": "#FF5555"},
    {"text": " 和 ", "color": "#FFFFFF"},
    {"text": "绿色的字", "color": "#55FF55"}
  ]
}
```

多页时每页再包一层数组，某页可单段、某页可多段：

```json
"text": [
  [{"text": "第一段", "color": "#FF5555"}, {"text": "第二段", "color": "#55FF55"}],
  ["普通的一页", "#FFFFFF"]
]
```

成就（无 subtitle）：

```json
{
  "id": "listentome:debug",
  "title": ["hello world", "#000000"]
}
```

颜色可填 `#RRGGBB`、`RRGGBB` 或十进制 ARGB；缺省分别为金黄 / 白 / 黑。成就横幅底色是深黑，因此数据层保留文档要求的黑色默认值，渲染时把纯黑自动改为白色，否则文字不可见。

首次启动会自动写入 `listentome:debug` 对话与成就。**读完该对话最后一页后**才弹出 `listentome:debug` 成就。`$playername$` 在渲染时替换为当前账号名。

## 配置同步（sha256）

服务端在玩家登录、`/listentome reload`、`/listentome clean` 时下发 `chatlist` 清单，记录每个对话/成就 ID 对应持久化文件的 SHA-256，并缓存到客户端 `config/listentome/server/<服务器IP的SHA-256>.json`：

```json
{
  "chat": {"listentome:debug": "<sha256>"},
  "achievement": {"listentome:debug": "<sha256>"}
}
```

客户端拿清单里的 SHA-256 与本地文件逐一比对，缺失或不一致时才向服务端请求对应文件的完整内容，校验 SHA-256 通过后覆盖本地缓存并刷新内存；本地独有的文件保留。服务端与客户端共用配置目录（单人游戏）时哈希一致，不产生额外传输。

## 跨模组调用

```java
com.ganhaoton.listentome.ListenToMe.showchat("listentome:debug");
com.ganhaoton.listentome.ListenToMe.showachievement("listentome:debug");
```

物理客户端本地显示；专用服务端则广播给所有在线玩家。

## 交互

左键点击或空格推进对话，最后一页再点一次关闭。成就横幅停留约 4.5 秒后淡出。

## 构建

```bash
./gradlew build
```

产物在 `build/libs/`。
