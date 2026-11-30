# Duck 全维度深度审计与升级方案（2026-11-29）

> 结论先行：**94 个功能，平均深度 2.56 / 5**。问题不是功能少，而是每个功能大多只做了第一层：动作是真的（核心动词与计数真实），但缺记忆、缺进阶、缺后果、缺跨功能联动。
> 核心（Rust）本身是 4/5 的深系统；手机把它的浅层按钮露了出来。
> 本文件是**方案**，不是施工记录；本批未改任何代码。

---

## 施工状态（2026-11-29 晚）

已完成并本地验证（Android 205 项单测 + 11 道门禁全绿；iOS 待 CI 编译）：

- **批次 1 全五项**：喂食真账（`FeedGate`）、唯一每日任务板（核心 `/state.quests`，current/target）、成就接 `/state.life`、舞台 LED + 七色手电、十轮聊天记忆。
- **批次 2 全六项**：Android 三身体区 + 挠痒 + 单一抚摸账本、自娱最弱技能练习、铜铃读状态、`sound_pets` 事件与两枚徽章、health reasons/limited_by/notice、Android 倾斜看。
- **批次 3 全七项**：快进有界可见、睡眠提示 + 掖被子、家长时间已用/剩余/睡眠原因、羁绊四段 + 日期里程碑、日记只算今天并按日期归档、AI 输出护栏、大按钮真实数字。
- **批次 4 部分**：编舞架（命名/多支/载入/删除/分享/导入）、编舞声音步真 tag、vetbook 挣来的性格。
- **批次 5**：邻居稳定 LAN id（8–16 位小写 hex，非法回退随机）、配对码跨重启、图鉴徽章获得日期、规则日志（最近 10 次真实触发）+ 定时器周期/链在保存行可见 + 诚实「试一下」提示 + 引导步序、游戏成绩（回声最佳关/猜拳最佳胜）、明信片路卡（记路线 + 再走一次）、创作架统一导出/导入（舞 + 积木程序一段文本）。
- 核心仅改 LAN 入口（`intent.rs`/`lan.rs`/`ffi.rs`），观测与安全层未动。

方案项全部落地。

## 下一批：地毯审计后的九个新点子（2026-11-30 脑暴取九）

按「深度/成本」排序，全部只用核心已有的真实计数与动词，不造数、不加服务器：

1. **目标完成进终身账本**（S，core）：三块目标完成时写一条 `quest` 事件进同一 40 条 events 环，日记/日子/导出立刻有下游读者。
2. **自娱按最不熟的道具选**（S，双端壳）：用 `PropCues` 的 kick/roll/pick/sit 真实计数加权，替换指纹哈希；与 `practiceSkill` 同一机制的第二层。
3. **月账**（S，core）：`Book` 除 30 天日账外再聚合月桶，`/days` 增加月行；纯求和，不加感知。
4. **路线记住每次行走**（S，双端壳）：`RouteCard` 增记本次 `life.metres` 增量与摔倒数，货架回答「走过 3 次，最好 4.2 米，摔过 1 次」。
5. **摔倒/软着陆康复曲线**（S，core+壳）：按天记 falls/soft_landings，目标板加「稳稳落地」；摔倒从坏事变成可观察的进步线。
6. **AI 带真实画像**（S，双端壳）：system 里固定加入挣来的性格词、最近 7 天日记事实、今日目标板；模型不再只有一帧快照。
7. **特质进核心账本并带日期**（M，core）：每个特质写一次事件 + 首日，与 `Life.unlocks` 同机制；壳只渲染。
8. **邻居友谊簿**（M，core）：以稳定 LAN id 为键，记送礼数、合唱数、首次见面日；只在核心记账，走现有 gift 通道。
9. **平行日子真实对比**（M/L，core+壳）：每个分支自己的 book 从分叉点起并排展示米数/摔倒/翻滚/续航；倒带决策第一次有真实依据。

**实施状态（2026-12-01）**：九项全部落地并推送。

- 前批已提交：2（自娱按最不熟道具）、4（路线记里程/摔倒）、6（AI 真实画像）——`2d71e0cc`。
- 本批提交：1 `fdabb665`；3+5+7+8 核心 `0554f162`、壳 `11a4b70a`；9 核心 `0b628ee7`、壳 `6370ca8b`。
- 本机 `cargo test -p duck-mobile-core --lib`：**315 passed / 0 failed / 8 ignored**（8 个 ignored 均为既有的「requires ONNX Runtime >= 1.23」）。9 道静态门禁全绿；四个核心文件 `rustfmt --edition 2024 --check` 干净。
- **受阻（依据）**：`ffi` 模块及新增的两条分支增量测试由 `--features mujoco` 门控；本机 Windows 无 MSVC C++ 工具链，`build.rs` 的 `cc::Build::cpp(true)` 无法真实编译/链接，故该特性不能本地**运行**。已用桩 C++ 编译器 + GNU `ar` 完成 `cargo check -p duck-mobile-core --features mujoco --tests` **类型检查并通过**（ffi 与两条新测试均编译）。测试本体由 Linux CI（`cargo test -p duck-mobile-core --features mujoco`）运行。iOS/Android 单测同样交 CI（两端解析器均带真实计数夹具）。
- 审计原文说 `soft_landings`「published but writerless」；本批由 `DayRecord`/`DayStarted` 真实写入，并进入周汇总、报告与目标板。

---

## 0. 一句话

把「能点」升级成「有记忆、有进阶、有后果、互相联动」——先修孩子第一分钟就能撞见的假账与断片，再让记录、玩法、创作、身份互相喂养。

---

## 1. 审计方法与口径

- **8 个独立审计员 + 1 名总编**，逐行读 iOS / Android / core 源码；94 个功能按 1–5 深度 rubric 打分；每条结论带 `file:line`。
- 文档只作线索，**代码为准**。例：`COMPARISON_OFFICIAL_VS_MOBILE` 说 timer 规则永不触发，`REPORT.md:688` 已记录修复；审计以当前代码复核。
- **首批 5 项已由主审逐行复核**（第 3 节）。其余条目保留证据供施工前复核，未复核的不当作已证实。
- 深度 rubric：
  1 = 装饰性桩；2 = 能用一次但会忘；3 = 真实多步但孤立；4 = 持久成长 + 后果 + 跨功能；5 = 活的系统（熟练度、演化内容、有意义的选择、真实数据）。

---

## 2. 八域记分卡

| 领域 | 平均深度 | 一句话诊断 |
|---|---:|---|
| 舞台与身体互动 | 2.6 | 每个按键都通向真动作，但舞台不记得任何一次喂食、抚摸、路线或玩耍 |
| 小游戏 & 玩一玩 | 2.25 | 14 个游戏，一局即散：无最佳、无局数、无熟练度，几乎不接任务 |
| 创作工具（编舞/积木/灯/时间） | 3.0 | 真能编舞、写规则、改灯；但只能存一支匿名舞、规则链一拍全放完、灯看不见 |
| AI 与语音 | 2.4 | 会执行动作、会说一句，但下一句就忘了你；人格只是一行附录 |
| 成长与记录 | 2.5 | 计数真实、能持久化，但两本「今天」打架、成就一周刷满、身份不存在 |
| 社交与明信片 | 2.4 | 动词真实，但配对每次重来、礼物/合唱只留一行、明信片是一次性 |
| 壳层与设置 | 2.3 | 目标页多，但设置无可见效果、备份无预览、失败无出口 |
| 核心能力覆盖 | 3.0 | 核心深（care/quests/vetbook/71 路由），手机只暴露了浅层 |

---

## 3. 五个最伤人的真相（已逐行复核）

### 3.1 每日任务有两本账，孩子会同时看到「还剩 1 个」和「今天 3/3」

- 抽屉徽标数的是核心 `/state.quests`：`MoreSheet.swift:243-247`。
- iOS「每日任务」页却是硬编码的本地三条：摸摸 3 次 / 喂 1 次 / 散步 10 米——`ProgressKit.swift:113-125, 520-540`。
- Android 同一页把核心 `QuestCard` 和本地 `GrowthCard` 上下并排：`MoreSheet.kt:227-263`。
- 后果：目标、成就、游戏卡上的「今日目标」各自说各话，记录页失去唯一事实源。

### 3.2 「第一次把戏」只认翻滚，踢球和捡积木永远解锁不了

- `ProgressEvent.trick` 只从 `life.skills.roulade` 的增长写入：`DuckController.swift:2770-2801`；Android 同构 `Shell.kt:645-655`。
- 舞台踢球、左右开弓、猜拳赢一局都不算「把戏」。成就墙又只显示条件句，不显示 `37/100`：`ProgressKit.swift:623-657`。
- 后果：孩子做了真实动作，墙上却没有进度；成就一周内刷满，之后不再提供任何目标。

### 3.3 喂食在 POST 之前就记账：坐着被拒也记一顿假饭，碗的公式还是反的

- iOS `feed()` 先 `dance.record("feed")` + `ProgressStore.record(.feed)`，再发 `/feed`：`DuckController.swift:2518-2536`。
- Android 同样先记 `DuckProgress.record(Feed)` 再 POST：`MainActivity.kt:218-229`；舞台侧还先记编舞步：`Shell.kt:1060-1064`。
- 核心会拒绝坐着的鸭子啄食（`control.rs:440-451`，`life.fed` 不变），但本地任务与录舞已经记账。
- 碗的填充是 `3 + 9 * hunger`（`DuckShelf.swift:67-70`、`DuckShelf.kt:93-99`），而 `hunger=0` 表示吃饱——**越饱碗越空**。

### 3.4 规则点亮的灯，舞台上根本看不见

- 核心发布七种官方颜色与 `/state.leds.color`：`leds.rs:97`、`ffi.rs:4029-4036`；冒烟早已证明「拍手→蓝灯」规则真实执行（`smoke-test.sh:468-502`）。
- Android 把 `color` 解析进 `FaceUi` 却从不绘制（`IntentClient.kt:74-90`；`Shell.kt` 无消费点）；iOS 只在仪表 sheet 里显示一行文字（`InstrumentSheet.swift:696-697`）。
- 后果：孩子编程「拍手→蓝灯」，灯真的亮了，但他在舞台上什么都看不到——创作没有可见回报。

### 3.5 聊天没有记忆：问「然后呢？」会遇见一个陌生人

- iOS 请求体固定 2 条消息（system + 当前问题）：`AIBrain.swift:353-414`；Android 同样是 system + user：`AIBrain.kt:249-300`。
- iOS 每次提问清空上一轮回复（`AISheet.swift:44`）；Android 界面最多留 6 个气泡，但模型从未收到它们（`VoiceChat.kt:191-199`）。
- 人格只是一行追加进提示词的字符串，日记与语音都用不上。

**还有（同批证据，不逐条展开）**：编舞只有一支匿名舞（`DanceStudio.swift:17-65`）；规则「然后再」链在一个 tick 内全部执行，后续动作被拒（`runtime.rs:2677-2702`）；邻居配对每次启动都重新生成 id（`lan.rs:914-918`）；明信片最多 30 张且静默淘汰（`PostcardShelf.swift:21,77-86`）。

---

## 4. 首批升级批 A：真实与连续性

**主题**：一个记录、一顿真饭、一盏看得见的灯、一个记得住的对话。
**为什么是这五项**：它们是孩子第一分钟就会撞见的东西；全部只读核心已发布字段，**零 core 改动**；而且它们互相喂养——记录统一后，成就、游戏卡、图鉴才有共同的地基。

| # | 升级 | 改什么 | 真数据地基 | 成本 | 关键验收 |
|---:|---|---|---|---|---|
| 1 | 唯一每日任务板 | 记录页只认 `/state.quests`；两条 streak 分别命名为「来访连续」与「任务连续」；删掉本地 pet3/feed1/walk10 假目录（迁移旧解锁，日期不补造） | `/state.quests {day, quests[], streak, best_streak, completed_today}` | S | XCUITest 逐行对比 `progress-quest-*` 与实时 `/state.quests`；抽屉徽标 == 页面未完成数；Android 冒烟同断言 |
| 2 | 成就统计每一种真实把戏 | `first_trick` 接 `life.skills` 任意增量（kick_left/roulade/ground_pick/sit…）；奖牌显示 `当前/目标`；一次性迁移已解锁 id，保持解锁不补日期 | `/state.life.skills{}`、`life.pets`、`life.metres` | M | 单测：首读不记账；+1 kick_left 只解锁一次；roulade 也计数；pets=37 显示 37/100；两端 id 集合一致 |
| 3 | 喂食按真实啄食记账 | 发送 `/feed` 后等 `/state.life.fed` 增长才记任务与编舞；被拒/超时/恢复时清 pending；碗改为显示「剩余食物 = 1 - hunger」并给无障碍读数 | `/state.life.fed`、`/state.care.hunger`；`/feed` 真实 ground-pick | S | 冒烟：坐着点碗，`life.fed` 不变且无 feed 舞步；站起再点，`life.fed +1`、任务 1/1、碗读数 == 1-hunger |
| 4 | 舞台 LED + 七色手电 | 舞台加一枚 `stage-led`，颜色跟随 `/state.leds.color`；手电改为七色可选并写回核心；Android 不再读本地 `flashlightState` 显示 | `/state.leds {flashlight, color}`；`POST /flashlight`；`leds::COLORS` | M | 单测映射 7 色 + off；冒烟 `POST /flashlight blue` 后 1.5s 内舞台节点带蓝色标签，面板也显示蓝；关闭后节点消失 |
| 5 | 十轮聊天记忆 | 两端请求带最近 10 轮（`system, user1, assistant1, …, userN`）；手机本地持久化、可清空；重启恢复；模型关闭时不写不存 | 用户自己的 OpenAI 兼容端点 + 现有 compact `/state`；无 core 改动 | M | 单测：Q2 请求体长度 `1+2N`；第 11 轮丢最旧一对；Clear 回到 2 条；重启恢复；模型关闭时零请求零存储 |

### 顺序（共享文件冲突已排好）

1. **#3 喂食**（最小且独立，先立「真实成交」的闸门模式）
2. **#1 + #2 合成一个记录页 PR**（都改 `ProgressKit.swift` / `ProgressStore.kt` / `MoreSheet`，一次改完）
3. **#4 舞台 LED**（与 #1/#3 同改 `ContentView.swift` / `Shell.kt` 的舞台与叠层区域，必须后置）
4. **#5 聊天记忆**（文件独立，可与 2–3 并行）

### 验收总口径

- 每项：单元测试（纯函数/状态机）+ Android 冒烟读真实 `/state` 字段 + iOS XCUITest（iOS 由 CI 编译裁决）。
- 全批：`cargo test` 与 `cargo check` 不动；12 道静态门禁全绿；两端 Copy 键集相同；`check-ui-components` 绿。
- **`core/**` 零 diff**：本批所有数据都来自已发布字段，观测与安全层完全不碰。

### 风险

- **记账竞态**：feed pending 必须在拒绝、超时、恢复三条路径清除；只比较 `/state.life.fed` 前后值，绝不用本地计数器，防双击双记。
- **账本迁移**：成就从本地事件迁到核心计数，旧存档必须保持已解锁、日期不补造；schema 需能读旧档。
- **热文件顺序**：#1–#4 都碰 `DuckController.swift` / `Shell.kt`；严格按上面的顺序落地，不同批同时改同一区域必冲突。
- **LED 命中**：叠层必须 `allowsHitTesting(false)`，不能抢舞台手势；`flashlight == 0` 时隐藏。
- **聊天隐私**：记录只在手机、最多 10 轮、不含音频、模型关闭时不写；Clear 必须清空两端存储。

---

## 5. 排名 6–20 的升级池（施工前复核）

| 排名 | 升级 | 领域 | 收益/成本/风险 |
|---:|---|---|---|
| 6 | 明信片记住那次散步，并能再走一次 | 社交 | +2 / M / low |
| 7 | 挣来的性格：vetbook 卡片说出这只鸭子长成了谁 | 成长 | +2 / M / low |
| 8 | 羁绊分阶段，写清每阶段真正改变什么，带日期里程碑 | 成长 | +1.2 / S / low |
| 9 | Android 竖屏补身体分区和挠痒；每条抚摸路径只记一次 | 舞台 | +0.7 / S / low |
| 10 | 家长时长：已用/剩余/预设/睡眠原因 | 壳层 | +1.5 / M / low |
| 11 | 图鉴徽章有获得日期、下一步提示、诚实的短构建说明 | 成长 | +1.5 / M / low |
| 12 | 自娱在录制时安静，并练习最不熟的那个把戏 | 舞台 | +1.2 / M / low |
| 13 | 邻居页打开即寻找，配对跨重启保留 | 社交 | +1.5 / M / low |
| 14 | 麦克风抚摸不再像故障：本地化事件、`sound_pets` 计数、两枚徽章 | 核心覆盖 | +1 / S / low |
| 15 | 鸭子自己的 why：仪表显示 health reasons / `limited_by` / notice | 核心覆盖 | +1 / S / low |
| 16 | 快进变成有界、可见、诚实的延时摄影 | 创作 | +1 / M / low |
| 17 | 编舞回放等鸭子、逐步报告 | 创作 | +1 / M / medium |
| 18 | 猜拳升级为五局三胜并读你的节奏 | 游戏 | +2 / M / low |
| 19 | Android 倾斜看：用已注册的 rotation vector | 核心覆盖 | +1 / S / low |
| 20 | 大按钮回答鸭子的真实数字 | 壳层 | +1 / M / low |

---

## 6. 后续四批路线图

### 批次 2 · 舞台双端对齐与诚实信号
Android 竖屏身体分区 + 挠痒 + 单一抚摸记账；自娱录制静音与最弱把戏练习；铜铃读出鸭子状态（饿/困/情绪）；麦克风抚摸事件、`sound_pets` 与两枚徽章；仪表显示 health reasons / `limited_by` / notice；Android 倾斜看。
**为什么**：首批让记录变真，但最常用的舞台仍两端不一致、且藏起真实核心信号；这批全是 S/M、低风险、复用现有 `/state` 解析，不碰核心。

### 批次 3 · 照护、时间与陪伴者的一天
快进有界可见；睡前提示可见 + 坐垫「掖被子」走 `/night`；家长时长页（已用/剩余/预设/睡眠原因）；羁绊阶段与日期里程碑；日记「今天」只算今天并按日期保留；AI 输出护栏（对照给定事实校验）；大按钮真实数字。
**为什么**：care 与时间是家长的信任面；聊天有记忆后，日记仍把终身米数和 40 条无时间事件叫「今天」，快进还会在页面关闭后偷偷饿死鸭子。这批让时钟与记录可信。

### 批次 4 · 留得住的创作
编舞回放等鸭子、逐步报告；编舞架：命名、多支保存、分享/导入；创作架：舞与积木程序同一处命名、进备份；积木引导式「当…然后…」构建器 + Test + 完整保存行 + 规则日志；定时器显示周期、下次触发与睡着原因。
**为什么**：首批的舞台 LED 给了创作可见回报；这批让孩子留得住、起得了名、放得了、分享得了。它移除「一支匿名舞」、静默 0.8s 回放与四步链一拍全放完的失望（后者用诚实 UI 处理，不改核心执行器）。

### 批次 5 · 人、游戏记录与身份
邻居稳定 id + 邻居簿 + 记住配对；明信片记住路线并可再走；vetbook 挣来的性格；图鉴徽章获得日期/下一步/诚实分母；游戏记录架（Play more）+ 回声续曲 + 猜拳五局三胜 + 哑剧读 `/collection`。
**为什么**：有了唯一记录与带日期的真实事实，这批才能让「记录 → 身份 → 社交记忆」复利。唯一可能的 core 增量是 `POST /peers/start` 的一个可选稳定 LAN id（8–16 位小写 hex，非法则回退当前随机 id）；没有它，任何「还是昨天那只 Sunny」都是假话。

---

## 7. 明确不做 / 缓做（附理由）

| 想法 | 理由 |
|---|---|
| 装扮/衣柜/物品商店 | 无行为联动、无计数；需要两套渲染器挂点（L）；商店与「无货币、事实为真」冲突。可先做「有记录意义的项圈」，但不进本轮 |
| 小组件（锁屏/桌面） | 关掉 App 后显示昨天的 2/3 就是假话；诚实的本地快照需要两端 L 平台工作。等日常记录统一后再做 |
| 邻居墙 / 访问日志 / 合唱排行榜 | 纯展示面；真实版需要第二台手机或服务器，违反离线优先与单机事实 |
| XP、参与徽章、额外夸奖文案、卡片主题 | 正是老板说的「表面浅浅」：没有真实计数或行为谓词，徽章就是装饰 |
| AI 写积木规则 | 没有模型输出的信任边界；模型可以把任意动词写进孩子的程序。AI 只说话，不编程 |
| 世界锚定道具投影（本轮） | 两套渲染器的投影/到达/摔倒/取消状态是 L，收益中等；等创作架落地、舞台叠层预算空出来再评估 |
| 核心规则链顺序执行器（现在） | 唯一有真实深度需求的 core 改动，但会改所有调用方的执行时序，高风险；先做诚实 UI（一个动作 + 声/光点缀 + 命名） |
| 合并 `life.sound_pets` 与 `life.pets` | 抹掉「麦克风听见」与「手摸到」的真实区别，会污染两本记录；应单独显示并配两枚徽章 |
| 假球物理、剧本式成功、AI 罐头点评 | 违反「事实永远是真的」 |
| 桌面/TV/第二屏 | 产品只有 iOS + Android，手机是外设 |

---

## 8. 施工纪律

- 每批一个主题、一次推送一验证；CI 红先修再前进。
- 每批结束：`REPORT.md` 记账 + QA 记录 + 截图。
- 本批零 `core/**` 改动；观测与安全层不动。
- 当前本机连不上 GitHub（schannel SSL 握手失败），CI 实时状态无法拉取；本地可跑 Android `assembleDebug + testDebugUnitTest` 与 12 道静态门禁，iOS 由 CI 裁决。网络恢复后先确认 `e208308e` 之后四工作流全绿。

---

## 附录：94 功能深度台账（审计原文，截断）


### Live stage & body play — 2.6/5

> This area is honest before it is deep: every stage verb ends in a real core counter (life.skills, life.emotions, life.ground_picks, life.sit_downs, life.metres, life.fed, life.pets) and the duck's autonomy reads real /state fields (idle.takeover, care.idle_s, care_time_scale). But most objects are one-shot triggers: a tap fires one canned verb, an invisible counter moves, and nothing on the stage remembers the meal, the cuddle, the route or the play date. The five toys have no place in the room (screen-fixed props under a camera that follows the duck), the bell cannot read the duck, picking it up books nothing, the one-duck show is a fixed cutscene, and the feedback layer collapses six voices and thirteen moods into one amber ring. The boss's verdict holds for this area, with one exception: the self-play switch does accumulate a real little life. Docs were checked against code and three claims are stale: COMPANION's lift-raises-bond, REPORT's self-play-never-records, and REPORT's both-ends body zones. Rejected as shallow: badge art without behaviour, extra microcopy, cosmetic skins, fake ball physics, and scripted success.

| 功能 | 深度 | 浅在哪（审计原文，截断） |
|---|---:|---|
| Feeding (the ceramic bowl) | 3 | One tap, one food, no meal. The bowl is a disguised hunger meter whose fill drains when you feed it, the treat never appears on the floor, and the meal leaves no trace anywhere on … |
| Petting and body zones (the open hand) | 3 | On the product portrait screen, iOS has three body answers and a tickle; Android has one answer for every touch — coo. On both, a pet moves hidden numbers and plays a sound: the du… |
| Pickup and carrying (the hand) | 2 | The hand picks the duck up beautifully and then books nothing: no pickup count, no held time, no bond, no quest progress. The daily goal 'Pick the duck up' listens to a classifier … |
| Bell / call (the brass bell) | 2 | Ring the bell and you get the same chirp whether the duck is asleep, starving or delighted; it never answers with its mood, and the call leaves no trace anywhere. The bell is a doo… |
| Skill card box | 3 | A box of twenty identical capsules: it never shows which trick your duck knows by heart, which it learned this week, or which today's goal is asking for. Every day it is the same w… |
| The five floor props (ball, hoop, blocks, cushion, mirror) | 3 | Five toys painted on the glass: the ball lives at the left edge of the screen and always gets a left kick, even when the duck is a metre away or facing the other way; the props do … |
| Path drawing and walking | 3 | Draw a line, watch it once, and the line is gone. There is no shelf of routes, no way to walk the same road again, and no readout of how long your line is until Go silently refuses… |
| Fast-forward time | 2 | A hidden switch that claims to squeeze a day into a minute (it makes an hour), never stops on its own, keeps ageing the duck after you leave its page, and the stage shows no sign t… |
| Self-play switch | 4 | Turn it on and the duck has a habit, but the habit never grows: the same five props, a fingerprint coin-flip walk, and the same three-beat show. It does not prefer the toy it has p… |
| The one-duck show | 2 | A hidden three-beat cutscene: roll, look in the mirror, kick — the same every time, once per long idle, and only if someone has switched on play-by-itself. A child who watches it t… |
| Sleep cue (the last little sounds before it dozes) | 2 | At ten minutes alone the duck coos, at eleven-and-a-half it chirps, then it sleeps — unless the app is closed, the phone is muted, or the child is deaf, in which case nothing was s… |
| Live feedback: voice ripple, heart ring and achievement celebration | 2 | The stage says that something happened but never what: one amber ring for a happy chirp, a sad whimper and an alarm; the duck gets excited for a badge nobody names; the heart thump… |

**Top gaps**: Toys are painted on the glass: fixed screen fractions (StageProps.swift:337-341, StageProps.kt:129-136) under a camera that follows the duck (Renderer.swift:482-499), so a kick always goes left (StageProps.swift:403) from any distance and the props never share the duck's room. · The stage forgets every session: a meal, a cuddle, a drawn route and a self-play act leave no visible memory; only counters in drawers accumulate. · Two ledgers disagree with the duck: local feed credit and some pet credits are written before a core verdict or skipped by input path, while the core's vetbook stays honest. · Cause is invisible: the achievement cheer is unnamed (ContentView.swift:232-236, Shell.kt:154-161), the sleep cue is sound-only, and one amber ripple covers six voices and thirteen moods. · Android's shipped portrait has one body answer (Shell.kt:2695-2697) while iOS has three zones and the tickle; REPORT.md:867's parity claim is stale. · Fast-forward lies and leaks: 'a day in a minute' is an hour at 60x, with no timer and no stage readout (PlayMoreGames.swift:549-568, PlayMoreGames.kt:589-608, Copy.swift:469). · iOS duck-initiated behaviour can be recorded as the child's choreography (StageProps.swift:398-410 + DuckController.swift:3501-3502), contradicting REPORT.md:978.

### Mini-games & Play more — 2.25/5

> Verdict largely confirmed. Of 12 audited features, 3 score 3 (Echo, Kick Rally, Mood Charade) and 9 score 2; none reaches 4. The games do use the duck's real verbs and /state counters, so the honesty claim holds at the verb level, but the loop level is thin: most games are a single round that forgets when the sheet closes, with no best, no last score, no records and almost no link into quests, collection or the growth page. Three are displays rather than games (Mood Freeze, Little Ledger, Fast Forward), one asks for a single sound while calling itself Simon, and Red Light is a walk button whose green loop can outlive the card. Cross-feature ties stop at a conditional title on 4 of 14 cards; the published quest progress is parsed and unused. Every proposal below is shell-side UI plus existing /state fields and verbs; no core/** observation or safety change is proposed, and all reuse GameChip/PathChip, DuckTheme tokens, Copy keys and the existing accessibility patterns.

| 功能 | 深度 | 浅在哪（审计原文，截断） |
|---|---:|---|
| Echo game (voice memory) | 3 | A real five-round Simon with the duck's own four synth voices, but the song is random each visit and nothing is remembered: after 'You learned it!' the next Start begins at one not… |
| Rock-paper-scissors (bodily throw) | 2 | Three buttons and a hash: the duck's throw is a fixed function of the match number, not of what the child did; the tally resets when the sheet closes; there is no match to win and … |
| Kick rally (alternating-foot taps) | 3 | Six alternating taps with no beat at all: a child can tap as fast or slow as they like and only the foot is checked; after six it says done and forgets; the 'rally' never speeds up… |
| Mood charade (guess the mood) | 3 | A four-chip guess from only four of the duck's thirteen moods; one correct answer ends the round and the next visit starts from another seeded mood; there is no score, no harder ro… |
| Mood freeze (scripted mood show) | 2 | Press start and watch four scripted moods with a banner; the child never acts, so no one can freeze or be out; a mood the core refuses still shows Dance!/Freeze!; the sequence is i… |
| Sound Simon and Whisper (voice games) | 2 | Sound Simon asks for one clap or one whistle and then stops; the name promises a growing Simon but there is never a second symbol. Whisper chooses one of four voices from the wall-… |
| Reverse command / Posture mirror / Find it (prompt-copy sequences) | 2 | Three games that print the answer: '做同一个 · 坐' tells the child which chip to press, so the pose mirror is a caption-copy, not a mirror; reverse command is four fixed pairs with no c… |
| Red light, green light (drive pad) | 2 | Green is a hold-to-walk button and red is stop: there is no caller, no round, no winner, and the game itself never judges a stop; the child sees 'Green!'/'Red!' but never a verdict… |
| Fast-forward a day (care-clock switch) | 2 | A 60x switch with no goal and no feedback beyond 'on'; nothing guides the child to feed, pet or tuck in, and no calendar day passes, so the copy's 'a real day' is not true; close t… |
| Did It Happen Today / Little Ledger (today facts) | 2 | Did It Happen is a readout: the child taps a question and gets the fact, with nothing to guess and no reason to return. Little Ledger is a read button whose 'Tricks' line counts th… |
| Game cards naming today's quest | 2 | A one-line quest title on 4 of the 14 cards, shown only when that quest is on today's three-of-eleven board, so on most days a card says nothing; the progress the core already publ… |
| Play more shelf (Echo + RPS + the twelve inline games, area as a whole) | 2 | Fourteen games are a flat scroll: the project's own UI test swipes up to 40 times to reach the seventh game, there is no shelf, no last-played, no resume, and every game forgets wh… |

**Top gaps**: Memory: no game remembers anything between sessions. Echo's level, Kick Rally's steps, RPS's tally, every best and every last-played day vanish when the sheet closes; grep finds no best/highScore/record in the game files, and the growth page's only game-derived events are walks and roulade (DuckController.swift:2770-2801; Shell.kt:645-655). · Readiness and truth: RPS and Posture Mirror sit the duck; the core then refuses kicks and emotions from the seat (control.rs:440-452; runtime.rs:2269), and Charade/Reverse/Kick Rally label that refusal a wrong answer. The child is blamed for a physics state, and RPS can announce a throw the body never made. · State leaks out of modal games: Red Light's green loop can outlive the card (Android's LaunchedEffect cancels before input.vx is zeroed at PlayMoreGames.kt:552-560; iOS's Task at PlayMoreGames.swift:537-545 has no cancel), Fast Forward leaves care_time_scale=60 with no badge, and iOS Mood Freeze keeps posting moods after dismissal. The smoke presses red or stops the toggle before leaving, so CI never sees these. · Surface: fourteen games are a flat scroll with dividers; the project's own UI test swipes up to 40 times to reach the seventh game (DuckUITests.swift:814). There is no shelf, no last-played, no resume. The IA cap looks satisfied only because features.yaml:64-68 counts all fourteen as one entry. · Three displays: Mood Freeze has no child input, Little Ledger is a read button, Fast Forward is a switch, and Sound Simon asks for one sound. Their names promise loops the code does not run. · Quest link: /state.quests publishes progress and target, and both shells parse progress, yet gameQuestNote shows only a title and a done prefix on four of fourteen cards; with three of eleven blueprints per day, most days those four cards name nothing (quests.rs:100-137). · Honesty: Little Ledger's 'Tricks' is lifetime while the other four lines are today's deltas; Fast Forward's 'a real day' never advances a calendar day; refusals are shown as wrong guesses in Charade, Reverse, Posture and Kick Rally. · Rejected as shallow: participation badges or XP with no behavior predicate; extra praise microcopy or card skins/themes; a leaderboard or friend scores (second device, violates single-device offline-first); AI commentary as play; and any stored 'score' the core did not produce. The proposals above all earn their numbers from /state counters or a real session outcome.

### Creation tools: dance, rules/blocks, lights, timers (plus time machine and fast-forward) — 3/5

> The area is real, not fake: every action runs through the true core verbs, rules and dances survive relaunches, blocks validate and share as text, and the time machine drives real checkpoints. But the creation layer around that core is mostly 2-3 deep. A child can make one anonymous dance, cannot name or keep several, cannot send it anywhere, and playback silently skips steps while a fixed 800 ms beat outruns the duck. A 4-step 'then' chain is executed in a single tick, so all but the first move/mood is refused and sounds kill each other; only the final step is ever shown. Light programming has no visible payoff on the stage, and on Android the colour is not displayed anywhere even though /state.leds.color is parsed. Timers are four fixed periods whose period disappears from the UI after saving, with no countdown and silent skipping while asleep. Fast-forward is labelled 'a day in a minute' but 60x is an hour in a minute, never auto-stops, and leaves the core at 60x when the sheet closes. The time machine is a debug panel: iPhone rewind is 0.5 s, Android 4 s, forks are a count with no list/select despite GET /branches and POST /branch/select existing. Docs were checked against code: REPORT.md:960's 'Play now retries three times' is only the UI test retrying (DuckUITests.swift:959-979), not the product; the light feature's 'done' acceptance (REPORT.md:856) asserts /state.leds.color, not anything a child can see; the chain smoke (sim-drive.sh:533-555) proves the second step ran, not that steps ran in order.

| 功能 | 深度 | 浅在哪（审计原文，截断） |
|---|---:|---|
| Dance Studio: record and replay up to 12 real steps (skills, moods, sounds, feed, pet, sit, prop verbs) | 3 | A child records a dance and it is saved as 'the dance', with no name and no second slot. They replay it and the duck may skip a move, an emotion or a sit without any sign; the phon… |
| Dance Studio's quick-try row (audition chips) | 2 | The same seven chips, forever, and two of them read 'yellow'/'off' in the Chinese app. The duck's thirteen moods, its props and a treat are missing, so the audition row feels like … |
| Blocks rule editor: triggers, actions, values, prop picks, persistence | 3 | The editor is a wall: four triggers, four kinds, up to thirteen values, five prop chips, a chain button and an Add button in one column. A child cannot press 'try' to see what a bl… |
| Blocks chains: 'and then' up to four steps | 2 | The sequence is a lie in time: all steps are fired in one tick. The duck can only do one move at a time, so after the first roll the laugh is refused; sounds kill each other; only … |
| Blocks sharing and import (versioned text, merge, cross-phone) | 3 | Sharing is real but one-way and quiet: the child sees only 'added 1' and cannot see the incoming blocks first. If they already have the same first block, a shared chain is treated … |
| Feedback for what a block actually did (rule_event pill) | 2 | One five-second label, only the last thing that happened, in English wire words for lights, and it is replaced by the next sound or neighbour gift. If a chain step was refused, the… |
| LED light programming: rules light steps, flashlight, virtual face | 2 | A child programs 'clap -> blue', claps, and nothing on the stage turns blue. On iPhone the colour exists only as a line inside a tool sheet; on Android even that is missing, and it… |
| Timers: the 'timer' block trigger and its periods | 2 | A child sets a timer and the row immediately forgets whether it was 30 seconds or five minutes. There is no countdown and no indication of the next fire. If the duck is dozing, or … |
| Time machine: freeze, step, rewind, fork, speed | 3 | The panel is a debug tool wearing play clothes. Rewind means half a second on iPhone and four seconds on Android. Forks pile up as a number; there is no list of what each branch is… |
| Fast-forward a day (care clock at 60x) | 2 | The label promises a day in a minute; the duck actually ages an hour. If the child closes the sheet while it is on, the duck keeps aging 60x and the page reopens with the switch sa… |
| Cross-tool creation identity: names, several saves, sharing (area-wide) | 2 | There is no concept of 'my stuff'. A dance has no name and only one slot; blocks are one anonymous program; rules can travel but dances cannot; nothing is listed together. A child … |

**Top gaps**: Dance Studio has one anonymous, auto-saved creation: no name, no second slot, no share/export, not in backup; a refused step is silently skipped while the phone keeps highlighting tiles on a fixed 0.8 s beat; a sit step toggles instead of sitting; closing the sheet leaves the recorder armed with no indicator; the 12-step cap stops recording silently. · Blocks 'and then' chains are not sequential: runtime.rs:2677-2702 runs every step in one tick, so after a skill the next move/mood is refused, sounds replace each other, and /state.rule_event only ever shows the final step; the child builds a four-step program and hears one action with no explanation. · Light programming has no visible result where the child is: no LED on the live stage, iOS shows the colour only as text in a tool sheet, Android never displays leds.color at all (parsed into FaceUi.color and unused) and the duck panel's local flashlightState can say off while a rule has the lamp on; direct control is white-only. · The Blocks editor is a wall of controls with no Test button and no in-place edit: four triggers, four kinds, up to thirteen values, five prop chips, a chain button and Add in one column; a saved row hides its chain and timer period, and 'stand' is missing from the picker even though the core supports it. · Timers are four preset periods whose period disappears from the row after saving; no countdown/next-fire, no wall-clock honesty, and a sleeping or suspended duck skips them silently, so '定时' behaves unlike a clock. · Fast-forward a day is mislabelled: care_time_scale 60 turns a real minute into one care hour, not a day (a day would take 24 real minutes), it never auto-stops or resets when the sheet closes, and it shows no before/after of hunger/mood/bond, so the duck can keep aging 60x while the switch reopens as off. · The time machine is debug-grade and not at parity: single Rewind is 25 ticks (0.5 s) on iPhone and 200 ticks (4 s) on Android; forks are a local count with no list/name/select even though GET /branches and POST /branch/select exist; branchCount can go stale after a reload clears branches; Android lacks the iOS tick dial. · Cross-tool creation identity is missing: rules can be shared and backed up, but dances cannot leave the phone, neither kind has a name, and nothing lists a child's creations in one place, so 'play my dance' or 'keep this program' has no meaning.

### AI companion, chat, voice and speech — 2.4/5

> In code, the duck is a real command translator with an optional, stateless chat window, not a conversational companion. Chat sends exactly two messages (system + current state/question) on both ends and keeps no cross-turn history; the action brain re-asks from scratch every 30 s; persona is one appended sentence and never reaches the diary or the voice; model output is accepted after a trim only (QA-013 verified open); the diary calls lifetime metres plus a 40-event untimestamped window "Today" and is regenerated per open on Android (QA-012 verified open); taught words leave no trace; and speech is by design "a voice remote, not a language model" (speech.rs:13-15). Scores run 1-3 (area 2.4). Rejected as shallow: chat badges, persona microcopy, alternate TTS skins, or any cosmetic "companion" restyle — none changes behavior. Everything proposed below uses existing /state, /days, /heard, /config, /skills, /sound and /mouth data; no 61-dim observation, safety layer or core control behavior is touched, and core stays read-only.

| 功能 | 深度 | 浅在哪（审计原文，截断） |
|---|---:|---|
| Periodic action-decision brain (one validated JSON verb + say) | 3 | Every 30 seconds the duck wakes with amnesia. It never sees the last thing it said or did, so it cannot follow on from itself ('I rolled — now I'll look at you'), and the page keep… |
| Voice chat: one question, one plain-text answer, read aloud | 2 | It is a fortune cookie with a voice. Ask a follow-up and the duck has no idea what it just said; on iOS the previous answer is erased as soon as you ask again, and on Android the b… |
| Persona: one free-text string appended to the prompt | 2 | Persona is a caption, not a character: one free-text line, no identity/tone/never structure, no example and no preview, reaching only the LLM's prose. The diary speaks in a differe… |
| Model output validation and share provenance | 1 | The model can write 'today I was petted 12 times and met a neighbour called Wang Dali' and both the page and the share sheet repeat it as the duck's diary. QA-013's attack still pa… |
| Local TTS: the system voice speaking for the duck | 3 | The duck has two voices: its real formant quacks from the core, and a flat phone robot that reads sentences. Every mood is spoken at the same speed and pitch, the beak is binary op… |
| Teach it words (voice aliases) | 3 | Teaching a word is silent filing. The duck never acknowledges it learned; the row never says it was used; there is no first-time moment, no practice, no tie to the diary or collect… |
| The duck's diary (facts + model paragraph) | 2 | It is a diary that is not kept. 'Today' can be the duck's whole life (metres since purchase) plus a 40-event window that may span days; no date is ever shown; nothing is stored, so… |
| Spoken commands: heard phrases to real verbs | 3 | The duck hears you only to obey. What you say is not part of its day: no list, no count, no first-time moment, and last_heard is one slot the next sentence overwrites. Say '你好呀' an… |
| Room microphone as twin sensor (clap/whistle) | 3 | It is a truthful sensor, not a companion: the duck answers a clap with a chirp and counts it, but no one can see which sound it just heard or why it answered; the event exists in /… |
| Honest no-model / offline degradation | 2 | Honest, but a dead end. A child without a model sees a grey input and a developer-facing 'Set up a model first', not a duck that can still do something. Its own voice, moods and tr… |
| Area-wide: companion memory shared by chat, decisions and the diary | 3 | The duck has three mouths that never meet: a chat door that forgets, a 30-second impulse brain with no history, and a diary with no yesterday. A child who told the duck something a… |

**Top gaps**: No continuity anywhere: chat request has exactly 2 messages and the action brain has 2 per tick; iOS erases the previous reply (AISheet.swift:44), Android's visible bubbles are never sent to the model (VoiceChat.kt:191-199); the stateless shape is pinned by VoiceChatTest.kt:76-91. · The diary is not a record: 'Today, for real' uses lifetime life.metres and a 40-event untimestamped window (DuckController.swift:2303-2304; vetbook.rs:101,537-540), iOS freezes the first open for the whole app run (DuckController.swift:2266-2267) and Android rewrites the paragraph on every open (DiarySheet.kt:118-128) — QA-012 verified open. · Zero output guardrails: chat/diary acceptance is trim+non-empty (AIBrain.swift:309-313; AIBrain.kt:240-241,289-290), the model paragraph is shared without provenance or facts (DiarySheet.swift:99-104; DiarySheet.kt:146), and Android's chat prompt has no <state> data boundary while iOS does (AIBrain.kt:274-276 vs AIBrain.swift:392-396) — QA-013 verified open. · Persona is a caption, not a character: one free-text line appended to action/chat prompts (AIBrain.swift:74,383-386), absent from writeDiary (96-103) and from all voice/mood behavior. · 教它说话 leaves no trace: rows show phrase->target only (AliasSheet.swift:372-389; AliasSheet.kt:426-453), no usage count, first-understood date, practice or diary tie, and both shells discard the /heard response that names the matched phrase (MicFeed.swift:572-583; SpeechFeed.kt:301-323). · Speech is a keyword remote by design (speech.rs:13-15); what you say never enters the day — last_heard is one 200-char slot (runtime.rs:2759-2767) and no 'heard' event exists in the known event table (vetbook.rs:184-230). Negation inverts meaning ('我不开心' matches 开心 -> excited). · No-model mode is honest but a dead end: disabled input plus developer-facing 'Set up a model first' (AISheet.swift:236-241,272-280; VoiceChat.kt:291-298) and the rest of the AI page is a settings form. · One flat TTS voice for every mood and no chat stop control (Speaker.swift:58; Speaker.kt:71-94); the duck's real quacks and the phone's sentence voice sound like two creatures.

### Growth, records and identity — 2.5/5

> The area is durable but static. Everything counts real events honestly and most of it survives restarts (local 30-day ledger, core quests, core vetbook/day rows, collection first-days), yet almost nothing compounds into progression. The goals are fixed micro-chores, two different "streaks" contradict each other, the dex has no detail/how-to/recent layer, the nine collection badges are recomputed and forgotten, the ten achievements show conditions but not progress and saturate within about a week, and identity never emerges from behaviour: every duck is "MicroDuck" with the same card, and the only individuality (voice timbre, deterministic RPS throws) is invisible. The three record systems (core quests, local achievement ledger, core collection) never meet, so a child's play produces three unrelated scoreboards. The boss's verdict is substantially confirmed for this area: these are counters arranged as surfaces, not a progression. Average depth 2.5/5; the only live cross-feature wires are quest completion triggers excited (core) and an achievement unlock triggers excited + haptic (shell), both one-shot.

| 功能 | 深度 | 浅在哪（审计原文，截断） |
|---|---:|---|
| Core daily quests (/quests) | 3 | Three micro-chores chosen from 11 fixed templates by the date digits. A child gets no choice, no sense of getting better, and no answer to 'what does finishing all three earn?' oth… |
| Local growth ledger and fixed daily trio | 3 | A durable diary of six counters plus ten one-shot medals. Its three 'daily tasks' never change and earn nothing: a child can complete all three and the only feedback is a tick. The… |
| Ten-medal achievement wall | 3 | Ten medals; four (first trick, first feed, first postcard, first gift) unlock in the first session, then the wall freezes. The two long rows say '100 times' but never show that the… |
| Streaks (two parallel definitions) | 2 | Two numbers claim to be the same thing. The growth page's streak means 'opened the app and touched something'; the quest board's streak means 'finished all three goals'. They can d… |
| Emotion and skill dex (/collection) | 3 | A price list: 13 mood names plus manifest trick names, a count and a first date. There is no detail page, no picture or motion preview, no 'how do I make this happen', and no 'new … |
| Nine collection badges | 2 | Nine thresholds recomputed every time the sheet opens. Crossing 10 or 100 moods flips a grey row to a tick and nothing else: no date, no celebration, no record. Close and reopen an… |
| Vetbook lifetime record and share card | 3 | A receipt. Eight counters, three care percentages, hours and a build hash, in the same layout from the first day to the hundredth. It cannot say who this duck is, what it is known … |
| Days parent board (/days) | 3 | A spreadsheet of nine counters per day plus a week sum. A parent cannot answer 'is play growing or fading?', 'what was the best day?', or 'is the time allowance being hit?'. There … |
| Bond / affection | 3 | A 0-100% bar that moves 2% per pet and 3% per feed, and two canned lines that fire once at 50% and 80% ('it trusts you more') and are then never mentioned again. The child cannot t… |
| Heart rate reading and haptics | 2 | A bpm number and a haptic toggle. The pulse is honest but amnesiac: it has no past, no resting baseline and no link to the day record, and it changes nothing. A child can feel a he… |
| Duck identity and personality | 1 | Every duck is called MicroDuck, gets the same card and is described only by counters. Its only individuality is a voice timbre derived from the build fingerprint (never shown) and … |
| Cross-system progression spine (area-wide) | 2 | Three record systems run in parallel and never meet: core quests (streak, excited), the phone's achievement ledger (ten medals, dates), and the collection (counts, first days, nine… |

**Top gaps**: No record gates or changes content: collection badges, achievement medals and vetbook milestones unlock only labels; the sole consequences are two one-shot excited celebrations (ContentView.swift:228-235, Shell.kt:151-161). Nothing you did yesterday changes what you can do today. · Two numbers both called 'streak' use one sentence for different rules: the local streak counts any touch (ProgressKit.swift:299-313) while the core streak requires all three quests (quests.rs:177-181); on Android they sit on the same page (MoreSheet.kt:293-297 vs Shell.kt:3168-3170). · The dex is a price list, not a discovery system: no detail page, no how-to, no recent-unlock highlight despite the plan (PRODUCT_LINES 2026-11-13:72-95), and a practice tap can be silently dropped when the core is already playing an emotion (CollectionSheet.swift:511-540; IntentClient.kt:36-38). · The nine collection badges are ephemeral: recomputed on every load with no earned date, no celebration and no persistence (CollectionSheet.swift:204-287; CollectionBadges.kt:50-76). 'All 13 moods' can be permanently unreachable on a build that loads fewer moods and never explains why. · The ten-medal wall shows only the condition sentence, not 37/100 (ProgressKit.swift:623-657), four medals unlock in the first session and the remaining two are 100-pet/100-m grinds, so the wall saturates within about a week and stops offering a next goal. · Identity is absent: every duck is 'MicroDuck' (Copy.swift:31), the vetbook card has the same shape on day 1 and day 100 (VetbookCard.swift:114-239), and the only individuality is hidden voice timbre plus deterministic RPS throws. Official Space-card traits are not implemented (COMPARISON_2026-11-18.md:461). · The parent's days board is a raw nine-counter table with no week-over-week comparison, no best/quiet day and no link to the parent's own time allowance (DaysSheet.swift:236-324; DaysSheet.kt:232+). It reports numbers but does not help a parent decide anything. · Bond is an invisible percentage with two one-time lines at 0.5/0.8 (ContentView.swift:237-254), and heart_bpm is an amnesiac reading with no day history (care.rs:217-225; Heart.swift:44-79). Neither becomes a record a family can look back on. · A dead second dex still exists: DexSheet/DexStore are unrouted (DuckRouteSheets.swift:151-152; Shell.kt:1482) yet DuckController.swift:1437-1459 and DexStore.kt:24-66 keep writing a local first-seen map that contradicts the core's first_day if ever revived.

### Social, postcards and camera — 2.4/5

> The boss's verdict holds for this area, with a precise shape: every social verb is real, but almost nothing persists. Discovery waits for a "Look again" tap even while the screen says "Looking…"; pairing is retyped on both phones every launch because the core mints a new id (lan.rs:914-918) and starts with no code (lan.rs:163); gifts, choruses and ensembles leave one string in a 40-event ring; postcards are a local grid of at most 30 images with silent eviction, no route memory, no replay, and an Android build that never composes the card it shares. The core does honest work — real peck for a treat, real emotion timelines, real 1.5 s chorus count-in, real renderer frames — but the phone layers do not turn any of it into a relationship or a memory. A child gets a handshake, a song and a photo; tomorrow they start as strangers. Depth 2.4/5.

| 功能 | 深度 | 浅在哪（审计原文，截断） |
|---|---:|---|
| Neighbour discovery and greeting | 2 | A child opens Neighbours, reads 'Looking for ducks on this Wi-Fi…', and nothing is looking until they find a small 'Look again' button. When a name appears it is a row of chips; ei… |
| Pairing code gate | 2 | Two children must agree six digits out loud and type them on both phones — today, tomorrow, after every app restart — because neither phone remembers the code and each duck is re-b… |
| Neighbour gifts (treat and cheer) | 2 | A gift is a two-tap chip that makes the other duck peck or play one mood. The sender gets no receipt, the receiver keeps one line in a 40-event buffer, and the 'exchange a gift' ac… |
| Room chorus | 2 | The room sings two fixed moods on a 1.5 s count-in nobody can see. The lead's pill says 'with N ducks' where N is every duck heard on the Wi-Fi, paired or not, so a child can be to… |
| Room ensemble (formation, role dance, voice choir) | 2 | Three preset buttons (formation, role dance, voice choir). The core can take up to eight chosen moods and sounds and split them into per-duck parts, but the UI never asks the child… |
| Phone-as-pad (DKPD sender) | 3 | Tapping 'Be the pad' does not give the child a pad: the sender reads the same joystick that drives their own duck, so steering Sunny's duck steers theirs too, and nothing on the ma… |
| Two-player airport (second-player verbs) | 2 | A switch adds three buttons at the right edge. There is no goal, no turn, no score, no name for player 2, and nothing in the duck's records says a second person played; the same th… |
| Director camera capture and photo preview | 3 | The shutter is real and the room is real, but the photo is a dead end unless the child finds Keep: it carries no mood, no sleep state, no real odometer reading and no honest distin… |
| Postcard composition and caption | 3 | On iOS the card is a real postcard — caption band, date and brand burned into the PNG — but on Android 'Keep' writes the bare composite and 'Share' sends that bare frame, so the sa… |
| Postcard shelf and collection | 3 | It is a grid of at most 30 local PNGs, newest first. When the 31st is kept the oldest is silently deleted, there is no delete or detail, and the documented move to a new phone leav… |
| Path-completion postcard | 2 | Winning a walk lights '存成明信片' for 15 seconds; the switch called 'Auto postcard' does not auto-save anything, it only opens the same preview, so the child still has to press Keep. T… |
| Area-wide: memory of people across sessions | 1 | The whole area has no memory of people. Everyone is a name that appears for eight seconds, a gift is a line that falls out of a 40-item buffer, and the duck itself has no lifetime … |

**Top gaps**: No persistent identity or pairing: fresh_id() every launch (lan.rs:914-918), pair_code None on every start (lan.rs:163), no shell stores the code — every evening starts from zero. · Social actions leave no durable record: gift/chorus/ensemble write one string into a 40-event ring (vetbook.rs:177,536-540); Life has no gift/chorus counters; the diary counts only `gift:` in that ring; the 'exchange a gift' achievement unlocks on receiving one (ProgressKit.swift:174-176,385-387) while its own header says send-or-receive (ProgressKit.swift:35-37). · Postcards are a dead end: max 30 with silent eviction (PostcardShelf.swift:21,77-86; PostcardShelf.kt:21,49-51), no delete/detail/send, excluded from the app's move file (Copy.swift:683-684), Android keeps and shares a bare frame (MainActivity.kt:655-665; PhotoCapture.kt:120-135), and the caption counts a 40-event window plus lifetime metres with 'A quiet night.' as the unread fallback (PhotoPreviewSheet.swift:116-129; Copy.swift:510). The first_postcard achievement fires at the shutter, not at Keep (DuckController.swift:2413; MainActivity.kt:526-531). · The UI promises more than the core will do: discovery is not started while the screen says 'Looking…' (PeersSheet.swift:71-77); chorus/ensemble are enabled with unpaired peers and the chorus count includes every announced stranger (lan.rs:415-425; PeersSheet.swift:195-229; Shell.kt:2014); gift chips are enabled for strangers; 'Auto postcard' does not keep; 'In the room' means on the Wi-Fi (Copy.swift:709-711). · Shared moments are illegible: the 1.5 s count-in and each duck's role/moves are published in /state.chorus but never shown — iOS parses role/moves and drops them, and does not parse started_tick (DuckController.swift:3052-3069); Android does not parse moves/sounds (Companion.kt:503-519). · Explicitly rejected as shallow, do not build: a neighbour wall / visit-log page / chorus leaderboard (display-only), postcard skins or filters with no behaviour, extra caption microcopy, and any pairing badge not backed by a persistent pair. The proposals above earn their surface by changing what the child can do tomorrow, not by adding another screen.

### Shell, tools, settings and polish — 2.3/5

> Twelve features scored across the cabinet, every tools/settings sheet, the record page and the route table: 3,3,3,3,3 for the core-backed records and 2 or lower for the surfaces a parent actually touches to change something. The deep parts (backup, days, alias teaching) use the true core but do not close their loops: backup overwrites with no preview and reports a partial restore as "Restored" (iOS) or "refused" (Android); days has no retry; alias teaching never shows the duck hearing the taught word. The settings layer is the shallowest: iOS action rows all wear Copy.stateOff, Android's room lamp is a dead tap on any phone with a light sensor, compass rows render on phones with no compass, flashlight can only be white although the core and both Copy dictionaries have seven colours, parent time silently cycles 0/15/30/60 and never shows /state.care.parent.used_s, and the Record page is Chinese-only on an English app while counting a different set of goals than the drawer badge. The shell is wired to the core but rarely shows the wiring: most settings have no memory, no confirmation and no observable consequence, so the cabinet feels administered rather than alive.

| 功能 | 深度 | 浅在哪（审计原文，截断） |
|---|---:|---|
| More cabinet (4 groups x 16 rows) | 3 | A child pulls 合唱 and lands on the 邻居 page with nothing singing; on Android the AI row carries a check mark while it is asking to be set up; the Tools door mentions only the lamp. I… |
| Tools page (parent time, room lamp, backup, ToF, big buttons, days) | 2 | The parent's one control room reads like a row of switches that are all off: Backup, ToF, Big buttons and Days each say 'off' on iOS while Android shows nothing. The most consequen… |
| Parent time (daily play allowance) | 2 | A parent taps a row and a number changes, but there is no moment of consent and no picture of the day: four fixed values only, no used-vs-left, and nothing on the page says the duc… |
| Room lamp | 2 | The one control that visibly changes the world forgets on relaunch (iOS) or cannot be turned at all on a phone with a light sensor (Android), and the row never says whether the roo… |
| Back up & move | 3 | One tap replaces the duck's care, quests and block program with no preview of what is in the file, and the two phones disagree about what happened: iOS says 'Restored' even when th… |
| Days board | 3 | The one honest record of the duck's life is a wall of nine numbers per day and, when the core is not answering, a sentence with no button. A parent cannot see whether this week is … |
| Head ToF / depth row | 2 | A row of ASCII symbols that means nothing until you tap, and even then a dash could mean 'no depth camera', 'permission denied' or 'nothing published yet'. A parent sees a broken-l… |
| Big buttons | 2 | The grandparent mode is buried under Tools, and after pressing 喂食 nothing in the page answers: no fullness, no 'it ate', no reason to press again. The person it is designed for can… |
| This duck panel (heart, flashlight, language, compass, tilt, words) | 2 | Five switches that each do one thin thing: the flashlight cannot be any of its seven official colours from here, the compass looks live on phones that have no compass, and the lang… |
| Teach your words (voice aliases) | 3 | You teach the duck a word and the page goes silent: there is no line where the duck hears that phrase and does the thing, and on Android Save never says it saved. A child cannot te… |
| Record page (Daily quests / growth book) | 3 | On the English app the whole 记录 page is still Chinese, and the drawer can say '1 quest left' while the page says 'Today 3/3' because they count two different things. The record rea… |
| Stick-modes page (DuckRoute.modes) | 1 | A whole page exists that nobody can reach; it is a stub that inflates the route contract and the UI-test vocabulary without giving a child anything. It is the purest dead end in th… |

**Top gaps**: iOS action rows wear a switch word: PageRow (MorePages.swift:46-64) renders Copy.stateOff for Backup, ToF, Big buttons, Days, Language, Teached words, AB and Push - every destination page lies about being switched off, and the dense-sheet test skips missing ids so CI stays green (DuckUITests.swift:1827-1829,1979-1993). · Settings have no observable truth: no shell parses /state.care.parent.used_s; the lamp resets on iOS and is a dead tap on Android phones with a light sensor; compass rows toggle on phones with no compass; the flashlight is hardcoded white although seven official colours and Copy names already exist. · Backup is destructive and dishonest: no preview before POST /backup/restore, iOS flattens per-part verdicts into one 'Restored', Android treats a nested rules refusal as a total failure, and Android export can remain 'Working…' forever. · Failure has no exit: the Days sheet shows Copy.aiOffline with no retry on both ends, the ToF row starts as a bare '-' and never explains no-sensor vs no-depth, and Alias Save on Android never says it saved. · The Record page contradicts itself: iOS hardcodes the whole page (titles, tasks, achievements, dates) in Chinese while Android is localised, and iOS counts a local task catalog while the drawer badge counts /state.quests, so '1 left' and 'Today 3/3' can both be on screen. · Taught words never come back: both Alias sheets save through the real core but neither shows /state.last_heard, so a child cannot see the duck hear the word they taught. · The cabinet has fake doors and a mislabeled AI state: 合唱 and 互送礼物 both open the same Neighbours page at the top (not the control), and Android turns the unconfigured-AI attention dot into a 'selected' checkmark. · A dead route survives: DuckRoute.modes / DuckRoute.Modes is rendered on both ends but no caller opens it, and check-routes.py pins the dead case while the live stick-mode choices already sit on the play-more page.

### Core capability coverage & product-line leftovers — 3/5

> Code-first audit at 2026-11-29 (docs used only as leads; every claim below was re-checked in source). The core is a deep 4/5 system: care ages hunger/mood/bond on the simulated clock, drives sad/doze/night/parent-budget, publishes heart_bpm and celebrates real bond milestones; the vet book counts 30+ genuine facts including dated first unlocks; there are 71 HTTP (method,path) routes, 39 top-level /state keys, a 10-policy manifest, 13 official emotions, 52 built-in speech phrases plus 64 teachable aliases, 7 LAN verbs (announce/greet/hello/pair/gift/chorus/ensemble), and daily quests persist streak/best_streak and celebrate completion with a real excited mood. The phone, however, exposes a narrow and duplicated slice. Nine published pieces are never read by either shell: health, limited_by, notice, last_emotion_sound, last_ride_segment, pet_detect, the /state performance copy, proprioception, and life.sound_pets. About a dozen routes are FFI-only rather than user-facing (head/body/ground_pick/shutdown/power/mode/fingerprint/wheee/carry/time/step/export/trajectory); the deepest verbs (fork/branch/checkpoint/seek, trajectory export, look, carry, mouth, push, floor, MCP) live on agent/tool surfaces. The area verdict is therefore: core 4, shipped product surface about 2.5, and the biggest shallowness is not a missing feature but two parallel progress books. /state.quests (core) coexists with ProgressKit.swift / ProgressStore.kt (shell) whose 今日任务 is a different pet/feed/walk trio and a different streak; the drawer's 每日任务 badge counts the core board but the page it opens on iOS shows the shell board; Android shows both on one page. The achievement 'first_trick' only counts roulade because .trick is recorded solely from life.skills.roulade deltas, so a kick or ground pick never unlocks it. Other precise thin spots: AI chat is stateless (one system + one user message per request, no history, no streaming, prompt-only guardrails); self-play chooses its prop by FNV(fingerprint,tick) and never consults life counters; LAN social is two canned gifts and three canned ensemble songs while the core accepts any loaded emotion, 1-3 chorus moves and up to 8 ensemble moves + sounds; pet_detect and sound_pets are invisible (the pill even prints the raw token 'pet'); health reasons, limited_by and notice are hidden behind a face colour; product line ① outfits and line ② widgets are absent; ③ collection has counts/first_day/9 badges but no detail page or reward; ④ shipped chat + honest degradation but not memory/streaming/guardrails; ⑤ is nearly done, not the 11-13 gap. Doc corrections verified in code: timer rules now fire independently of the budget (runtime.rs:3806-3838, test 8129), Android shake→push is wired (MainActivity.kt:254-321 + ShakeDetector.kt), /state.care.idle_s is published (runtime.rs:2594-2599), Android has the growth ledger (ProgressStore.kt), and collection first_day lives in core (intent.rs:513-564); COMPARISON §5 #19/#23, PRODUCT_LINES ⑤ and the idle_s note in PLAY_IDEAS are stale. Ranked by depth-per-cost: (1) one source per fact / achievements derived from /life (M, low); (2) AI memory + guardrails (S/M, low); (3) weakest-trick self-play (S, low); (4) one daily board (S/M, low); (5) gift/chorus composer (S/M, low); (6) pet-detect surfaced (S, low); (7) collection detail + badge celebration (S, low); (8) care surfaced as a readable state (S, low); (9) Android tilt-to-look (S, low); (10) one honest widget (L, medium); (11) record collar (L, medium). Explicitly rejected as shallow or untruthful: paid/cosmetic wardrobe and any store; badges with no counter or behavioural tie; achievements on soft_landings (declared at vetbook.rs:40 and published at :602 but written by nothing in the mobile core); widgets that invent values when the app is dead; AI-authored block rules without a model-output trust boundary; any fake 'low battery' or weather-like behaviour. Area-level recommendation: make each fact have one owner (core counts it or a real local artifact does), delete the parallel daily checklist, and derive every badge/progress surface from /state.life, /collection and /state.quests; that is implemented by F2-P1 plus F1-P1 and F3-P2 below.

| 功能 | 深度 | 浅在哪（审计原文，截断） |
|---|---:|---|
| Daily quests (/state.quests and the shell daily pages) | 3 | A child does three goals, sees a check and gets one excited mood; tomorrow the same adjacent trio comes back because the board is an 11-card carousel with constant targets. Worse, … |
| Achievement wall and the shell growth ledger | 3 | Ten badges, but the phone counts them, not the duck: 'first trick' only fires on a roll, a kick or ground pick never unlocks it; a badge's only consequence is one excited mood, and… |
| Collection / Dex (GET /collection, first_day, badges) | 3 | The book knows the first day of every move, yet nothing happens when a row or badge is completed: the ninth badge is another grey-to-colour line and the only verb is 'do it again'.… |
| AI companion: acting loop and voice chat | 2 | You can ask it one question and it answers; ask a follow-up and it has no idea what it just said. It never streams, never remembers yesterday, and a model that invents a number is … |
| Stage props and room reactions (product line ①, room half) | 3 | Five toys forever in the same places; the duck's own choice of toy is a hash, so a duck that has never rolled goes to the hoop as often as the ball. The room is a stage with toys t… |
| Costumes and wardrobe (product line ①, outfit half) | 1 | There is nothing to put on the duck and nothing in the room to change; line ① has been open since 11-13 and a child sees the same duck in the same five-prop stage. A cosmetic wardr… |
| Home/lock-screen widgets (product line ②) | 1 | The duck has no presence outside the app: no lock-screen line, no home-screen tile. A parent must launch the app to learn whether it is asleep or what today's goal is, and the 'com… |
| LAN social verbs: gifts, chorus, ensemble | 3 | A child can send exactly two gifts (a treat or 'excited') and start one of three canned songs. The core accepts any of the 13 official moods, a 1-3 move chorus and an up-to-8 move … |
| Self-play autonomy (switch, props, show, stroll) | 3 | It moves on its own, but never because of what it has done: the same FNV hash picks the prop, the show is always the same three beats, and nothing it practises changes what it will… |
| Microphone petting (official pet_detect CNN) | 2 | The official pet-detect model really hears a hand - the duck coos, wakes and counts it - but the child sees a raw English 'pet' in the pill and never sees the counter or a badge. A… |
| Safety and gate telemetry (/state.health, limited_by, notice) | 1 | When the duck refuses or clamps a move, the UI shows a coloured face; it never says why - no deadman, no policy-not-driving, no core reason. A parent cannot tell a safety gate from… |
| Android capability parity (product line ⑤) | 3 | On Android, tilting the phone does nothing while iOS looks around. Shake, achievements, days, postcards and the stage now match, so this is the last input gap, not the old 'Android… |

**Top gaps**: One duck, two books: core /state.quests + vetbook vs shell ProgressKit/GrowthTasks. The drawer's 每日任务 badge counts the core board; iOS opens a different pet/feed/walk checklist and streak; Android shows both on one page (ProgressKit.swift:113-127,520-522; ProgressStore.kt:304-313; MoreSheet.kt:227-263). · Achievement conditions are counted by the phone: first_trick only fires on roulade because .trick is recorded only from life.skills.roulade (DuckController.swift:2773-2800; Shell.kt:636-651), so a kick or ground pick never unlocks 'first trick'. · AI chat forgets each turn: requests carry only system + current message, no history, streaming or enforced guardrail (AIBrain.swift:353-414; AIBrain.kt:249-300). · Self-play is a hash, not a habit: prop = FNV(fingerprint,tick); it never reads life.skills/ground_picks, and the show is a fixed roulade-curious-kick trio (StageProps.swift:46,428-448; StageProps.kt:156-190). · LAN social is canned: two gifts (treat or excited) and three fixed ensemble presets plus one default chorus, although the core accepts any loaded emotion, 1-3 chorus moves and up to 8 ensemble moves + sounds (PeersSheet.swift:131-230; Shell.kt:1843-1900,2010-2050; intent.rs:1382-1443). · Real core signals are hidden: pet_detect and life.sound_pets are unread by both shells (the sound pill prints raw 'pet'); health.reasons, limited_by and notice are unread; soft_landings is published but writerless (ffi.rs:3964-4059; vetbook.rs:40,602; Copy.swift:588-592). · Product lines: ① outfits absent and room limited to five fixed props + time-of-day light; ② widgets absent; ③ collection is collectable but inert (no detail page, no reward); ④ two of five items shipped; ⑤ one input still iOS-only (tilt-to-look) after shake→push was wired. · Docs lag code: timer rules are fixed (runtime.rs:3806-3838 + test 8129), Android shake→push is wired (MainActivity.kt:254-321), care.idle_s is published (runtime.rs:2594-2599), Android has the growth ledger; do not repeat COMPARISON §5 #19/#23, PRODUCT_LINES ⑤ or PLAY_IDEAS' idle_s note. · Quest completion is not in the duck's own record: /state.quests.completed_today and streak are board state, and no quest event enters life.events or a day row; a completed goal disappears at the next rollover (ffi.rs:4115-4131; vetbook.rs:399-412).
