# 老吴模组 (Laowu Cat Mod)

面向 **Minecraft Java 26.4.1 · Fabric** 的猫咪行为重塑与联动派遣模组。

## 核心特性

### 1. 原版猫行为重塑与隐藏「老吴值」
- **直接增强原版猫（`minecraft:cat`）**：保留所有原版花色贴图、驯服与繁殖机制，兼容原版与第三方材质包。
- **隐藏性格数值「老吴值」（0–100，越高越 XM）**：
  - 每只猫根据 UUID 与花色拥有隐藏老吴值（橘猫/虎斑/三花等天生更易高 XM），头顶不显示冰冷数字，而是通过真实行为与猫窝中的性格评价（`软糯粘人` → `略有脾气` → `哈气高手` → `极度 XM` → `传奇老吴`）自然呈现。
  - 喂食安抚甜饮/熟鱼/农夫乐事暖饮会微降火气；喂食河豚、农夫乐事狗粮（`farmersdelight:dog_food`）或烂番茄、或持续挑逗/打赢战斗会让老吴值飙升！
- **贴合实际的动作与多变体 OGG 音效**：
  - **真·飞机耳与弓背炸毛哈气**：拆分原版猫模型静态耳朵为独立可旋转子骨骼，高老吴值警戒与哈气时双耳向两侧后压展平为真实「飞机耳」，脊背高拱、重心低伏、头部震颤喷出哈气雾粒、蓬尾剧烈甩动，并播放 3 段物理声学合成猫哈气 / 2 段低吼 OGG 音效，同时对前方敌对生物造成击退与畏缩减速！
  - **猫猫实战 AI**：支持护主、反击及高老吴值（≥45）主动领地防卫（避开主动引爆苦力怕，改用哈气驱离）；具备**压低摇尾蓄力猛扑（Pounce）**、**左右交替高速猫猫连拍（1–3 连击）**与灵巧后撤步，配专属猛扑嘶吼与破风拍击音效。

### 2. 老吴派遣系统与派遣猫窝（`laowu:cat_nest`）
- **合成方式**（工作台）：
  ```
  S F S    S = 线, F = 任意鱼 (#minecraft:fishes)
  P W P    P = 任意木板 (#minecraft:planks)
  P P P    W = 任意羊毛 (#minecraft:wool)
  ```
- **交互与可靠性保障**：
  - 将已驯服的猫带至猫窝 10 格内，**右键猫窝**或**潜行右键猫猫**打开「老吴派遣猫窝」界面。
  - 在「干粮」槽放入任意原版或农夫乐事食物，选择 **6 大探索地形**（沃野林径 / 雪巅霜岭 / 潮汐水岸 / 幽渊矿窟 / 炽焰下界 / 虚空末地），点击**「出发」**。
  - 猫猫会当场背上 **3D 像素风蓝白花布小包袱（挂着小木棍与小鱼干吊坠）** 欢快小跑离去，猫窝插起小出征旗；离场途中保存/重载会持久化猫与猫窝状态并无缝衔接完成离场，若中途召回、超时或拆窝则自动卸包并完整退还该份干粮（仅在真正离场时返还碗/瓶容器，绝不丢粮或刷碗）。
  - 出发时完整持久化当次解析的 `FoodEffect`（原版普通食物如面包与农夫乐事料理在重载后均严格保持与预览一致的真实增益）。
  - 倒计时结束自动在猫窝旁安全凯旋，优先将 **《老吴旅途小记》（`laowu:expedition_diary`）** 写入 9 格输出槽；若输出槽已满，溢出物品与日记会自动进入猫窝持久化待领缓存队列（`PendingLoot`，日记置顶），腾出空槽自动补入、拆窝时全数安全掉落，绝不落地刷新消失。
- **漏斗与自动化**：顶面漏斗可投喂干粮；底部/侧面漏斗及 **ConvertTable 连接棒** 可直接从 9 格战利品输出槽抽取战利品，绝不误抽干粮与信物。

### 3. 双模组可选软联动与 100% 数据包驱动
- **数据包驱动（支持 `/reload` 热重载与第三方数据包覆写）**：
  - `data/laowu/laowu_expeditions/terrains/{lowland,highland,waterside,cavern,nether,the_end}.json`：六大地形常规、稀有与农夫乐事加成掉落池。
  - `data/laowu/laowu_expeditions/roadside_curios.json`：路途奇珍表。
  - `data/laowu/laowu_expeditions/convert_table_frost.json`：严格对照 `GYPp1us/ConvertTable@c0bd756c`（`spec/biosphere/climate_biomes.json`）生成的全量 **57 条群系触媒与四系石板映射**及平衡参数。
- **农夫乐事（Farmer's Delight Refabricated 26.4.x）**：
  - 精调 40+ 道农夫乐事料理与标签兜底，提供差异化提速、额外收获次数、稀有率与地形特攻（例如香烤鲑鱼/鱼肉炖→水岸顶级丰收，热可可→雪巅抗寒，下界沙拉→下界特攻，发光浆果蛋奶沙司→洞穴寻珍，狗粮→XM 暴走狂奔！）。
- **ConvertTable & Frost 生态规格**：
  - 4 大主世界地形（沃野林径 / 雪巅霜岭 / 潮汐水岸 / 幽渊矿窟）一一对应 `low / high / water / cave` 四大场地与全部 57 条群系触媒池（含低地仙人掌/岩系、高地蕨/木系、水岸安山岩/岩系、洞穴 `minecraft:water_bucket` 等全量对齐）。
  - 在不消耗的「信物」槽放入目标触媒样本或 ConvertTable 道具（雪祀杖、雪线图录、四系石板等）可触发定向搜寻、精确家族映射与灵息共鸣。
  - 安装 `convert_table` 且喂食优质干粮（稀有加成 ≥ `+12%`）时，四系石板（`boughbound_reverie`、`stillwater_palimpsest`、`unbroken_cognizance`、`unwrought_facet`，上限 22%，每次至多 1 枚）与高地风土凝晶（`terroir_crystal`）统一遵循同一优质干粮门槛，防止廉价干粮刷取。

### 4. 资源包覆盖与测试指令
- 所有音效（`assets/laowu/sounds/entity/laowu/*.ogg`）与贴图（`assets/laowu/textures/...`）均遵循原版标准路径，玩家随时可通过资源包替换真人老吴语音或自定义包袱贴图。
- 内置调试指令：`/laowu get`、`/laowu set <0-100>`、`/laowu hiss`、`/laowu finish_nest`。

## 构建与验证

```powershell
# 运行 JUnit 5 单元测试（9 项）与打包 JAR
.\gradlew.bat test build --no-daemon

# 运行 Minecraft 26.4.1 端到端实机渲染 ClientGameTest（自动截屏与全量回归验证）
.\gradlew.bat runClientGameTest --no-daemon

# 复用本机 Minecraft 26.4.1 资源并同载第三方可选联动模组（如 ConvertTable + Farmer's Delight）
.\gradlew.bat runClientGameTest "-PtestAssets=$env:APPDATA\.minecraft\assets" -PtestAssetIndex=36 "-PextraTestMods=<模组JAR目录>" --no-daemon
```
