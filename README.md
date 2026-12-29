# 老吴模组 (Laowu Cat Mod) · v1.1.0

面向 **Minecraft Java 26.4.1 · Fabric** 的猫咪行为重塑、基米斗态势 AI 与联动派遣模组。

## 核心特性

### 1. 原版猫行为重塑、隐藏「老吴值」与态势加权 AI
- **直接增强原版猫（`minecraft:cat`）**：保留全部原版花色贴图、驯服与繁殖机制，100% 兼容原版与第三方材质包。
- **隐藏性格数值「老吴值」（0–100，越高越 XM）**：
  - 每只猫根据 UUID 与花色拥有隐藏老吴值（橘猫/虎斑/三花等天生更易高 XM），不挂冰冷数字，通过行为和猫窝/看板性格评价（`软糯粘人` → `略有脾气` → `哈气高手` → `极度 XM` → `传奇老吴`）自然呈现。
  - 喂食安抚甜饮/熟鱼/农夫乐事暖饮会微降火气；喂食河豚、农夫乐事狗粮（`farmersdelight:dog_food`）或烂番茄、或打赢战斗/基米斗会让老吴值飙升！
- **多因素加权态势评估（`LaowuCombatEvaluator`）**：
  - 面对敌对生物或其他猫猫时，综合评估**高低差（`selfY - targetY`，高处显著占优）**、**自身与目标血量比例**、**隐藏老吴值**与**驯化/主场加成**，动态在「主动猛攻 / 哈气威慑对峙 / 夹尾战术撤退」之间切换。
- **基米斗（猫猫对决）与安全胜负线**：
  - 高老吴值/狭路相逢的猫猫之间会展开「基米斗」：随机使出 **4 种快速跳跃入场动画**（**螃蟹步横跳 `ENTRY_CRAB_HOP`**、**高抛弹簧飞扑 `ENTRY_SPRING_VAULT`**、**贴地闪电突袭 `ENTRY_LOW_DASH`**、**双脚直立亮爪 `ENTRY_REAR_STRUT`**）。
  - 对峙途中新增经典**「嚼口香糖（`CHEW_GUM`）」**下颌开合咀嚼动作、真·飞机耳、弓背炸毛哈气与猫猫连拍。
  - **非致命安全胜负线**：基米斗内强制保留安全最低血线（绝不打死家猫/野猫）；败方夹尾撤退并主动跑回绑定的猫窝趴窝回血。

### 2. 新道具：古神的低语（`laowu:elder_whisper`）
- **合成方式**（工作台）：
  ```
   A     A = 紫水晶碎片, L = 青金石
  LFP    F = 任意鱼 (#minecraft:fishes), P = 纸
   A
  ```
- **交互效果**：
  - 右键播放多变体经典回响音效 **「老吴~」**：
  - 附近**仅 1 只猫** → 触发歪头、不对称折耳与疑惑叫声的 **`CONFUSED`（陷入疑惑）** 状态。
  - 附近**≥ 2 只猫** → 自动两两配对，立刻引爆**基米斗**并随机触发跳跃入场动画（落单的第 3 只旁观猫进入疑惑状态）。

### 3. 升级猫窝（`laowu:cat_nest`）：连体大猫窝、低矮贴合摆件与主动趴窝回血
- **合成方式**（工作台）：
  ```
  S F S    S = 线, F = 任意鱼 (#minecraft:fishes)
  P W P    P = 任意木板 (#minecraft:planks)
  P P P    W = 任意羊毛 (#minecraft:wool)
  ```
- **无缝连体大猫窝**：将 2 座及以上猫窝紧挨摆放时（2×1、2×2 或任意形状），自动打通相邻木框并拼接为一张无缝奶油色软垫大通铺；每格猫窝仍保持独立的猫猫绑定、派遣状态与 9 格输出容器。
- **贴合软垫的 `READY` 战利品摆件**：重做满载归来 3D 模型——摊开的旅途小记、素色麻布袋、小鱼干与绿宝石柔和落在木框内的软垫上，彻底告别违和方块感。
- **猫 ↔ 猫窝双向绑定与主动趴窝回血**：
  - 首次派遣（或与猫窝交互）自动建立持久化双向绑定。
  - 绑定的猫猫在**派遣凯旋后、基米斗结束后、夜晚降临或血量不满时**，会主动走回自己的猫窝，缩成「揣手手猫猫面包（`NEST_REST`）」呼噜并每 40 刻恢复 `1.0 HP`（伴随爱心粒子与呼噜声）。
- **可靠性与自动化保障**：
  - 支持 **6 大探索地形**（沃野林径 / 雪巅霜岭 / 潮汐水岸 / 幽渊矿窟 / 炽焰下界 / 虚空末地），背起 3D 像素花布小包袱离场；离场途中读档无缝续走，取消/超时/拆窝自动卸包完整退还干粮（绝不丢粮或刷碗）。
  - 出发时精确持久化当次 `FoodEffect`；凯旋优先将《老吴旅途小记》（`laowu:expedition_diary`）写入 9 格输出槽，满仓自动进入持久化 `PendingLoot` 溢出队列并在 `serverTick` 安全边界补槽（完全免疫原版堵塞漏斗回滚吞物）。
  - 顶面漏斗可投喂干粮；底部/侧面漏斗与 **ConvertTable 连接棒** 可抽取战利品，绝不误抽干粮与信物。

### 4. 新方块：老吴统一派遣看板（`laowu:dispatch_board`）
- **合成方式**（工作台）：
  ```
  P P P    P = 任意木板 (#minecraft:planks)
  Q F R    Q = 纸, F = 任意鱼 (#minecraft:fishes), R = 红石粉
  P P P
  ```
- **统一监控与远程调度**：
  - 放置时自动扫描周围 16 格猫窝（面板内「扫描周边」可扩展至 32 格），也支持**手持看板潜行右键任意猫窝**预绑定或合并至已有看板，单块看板最多绑定 12 座猫窝。
  - **世界内直读渲染**：类似告示牌与挂画，路过即可在看板羊皮纸面上直接看到每只绑定的基米名称、彩色状态条与实时状态（待命 / 外出倒计时 / 满载待领 / 趴窝回血 / 基米斗中）。
  - **点击展开详情面板**：右键打开「老吴统一派遣看板」GUI，查看每只猫的性格、实时血条、干粮/战利品/待领数与最新旅途小记摘录，并支持**远程切换地形、一键派遣、召回与解绑**。

### 5. 双模组可选软联动与 100% 数据包驱动
- **数据包驱动（支持 `/reload` 热重载与第三方数据包覆写）**：
  - `data/laowu/laowu_expeditions/terrains/{lowland,highland,waterside,cavern,nether,the_end}.json`
  - `data/laowu/laowu_expeditions/roadside_curios.json`
  - `data/laowu/laowu_expeditions/convert_table_frost.json`（严格对齐 `GYPp1us/ConvertTable@c0bd756c` 全量 **57 条群系触媒与四系石板映射**）。
- **农夫乐事（Farmer's Delight Refabricated `26.4.x`）**：精调 40+ 道农夫乐事料理与标签兜底，提供差异化提速、额外收获、稀有率与地形特攻（狗粮触发 XM 暴走狂奔！）。
- **ConvertTable & Frost 生态规格**：4 大主世界地形精确映射 `low / high / water / cave` 57 群系触媒池；不消耗的「信物」槽支持定向搜寻与共鸣；安装 `convert_table` 且优质干粮（稀有加成 ≥ `+12%`）时统一解锁四系石板与高地风土凝晶（`terroir_crystal`）。

### 6. 原版进度教程树（按 `L` 键查看）
内置 **9 项原版进度**（自带图文引导，开档即成上手教程）：
- `老吴秘籍 · 耄耋初遇`（根进度）→ `筑巢待归` → `猫咖大通铺` / `耄耋行纪` / `猫咖总控台` / `窝里充能`
- `古神的低语` → `基米斗开幕！` / `你管这叫猫粮？！`

### 7. 开源真实猫音效与资源包覆盖
- 全部 **23 条 44.1 kHz 单声道 OGG Vorbis** 音效源自经过核验的 Wikimedia Commons **CC0 1.0 / Public Domain** 真实猫咪录音与原创拟音，详细版权溯源见 [CREDITS_SOUNDS.md](CREDITS_SOUNDS.md)。
- 全部音效路径（如 `assets/laowu/sounds/item/elder_whisper_{1,2,3}.ogg`、`assets/laowu/sounds/entity/laowu/cat_hiss_{1,2,3}.ogg`）遵循原版标准，可随时通过资源包替换为自定义「老吴」语音。
- 内置调试指令：`/laowu get`、`/laowu set <0-100>`、`/laowu hiss`、`/laowu chew`、`/laowu duel`、`/laowu finish_nest`。

## 构建与验证

```powershell
# 运行 JUnit 5 单元测试（13 项）并打包可安装 JAR
.\gradlew.bat test build --no-daemon

# 运行 Minecraft 26.4.1 端到端实机渲染 ClientGameTest（9 场景截图 + 全量回归）
.\gradlew.bat runClientGameTest --no-daemon

# 复用本机 Minecraft 26.4.1 资源并同载 ConvertTable + Farmer's Delight 实机验证
.\gradlew.bat runClientGameTest "-PtestAssets=$env:APPDATA\.minecraft\assets" -PtestAssetIndex=36 "-PextraTestMods=<模组JAR目录>" --no-daemon
```
