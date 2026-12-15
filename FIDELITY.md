# MicroDuck 数字版 · 1:1 保真度报告（v0.1）

> 目标：iOS / Android 上的数字 MicroDuck，外形与机械运动 1:1，AI 可自行配置，使用手机传感器感知真实世界。
>
> 本文只回答一件事：**哪些能做到 100%，哪些做不到，为什么。**

---

## 0. 一句话结论

- 对**官方模型 + 官方 duck-sim**：外形、关节结构、动力学、策略、状态机、安全阈值可以做到**行为等价**（唯一可验证的"100%"）。
- 对**某一台真实鸭子 + 真实物理世界**：做不到 100%。不是工程能力问题，是信息与定义问题（见 §3）。
- 手机传感器可以全部接入，但**不能直接当成鸭子的本体感知**——那样反而会破坏 1:1（见 §4）。

### 0.1 当前实现状态（2026-12-15）

> 这一节以前停在 2026-11-12（iOS 192/192 检查、相机与麦克风已做）。下面按仓库现状重写；
> 逐项的验证证据见 [REPORT.md](REPORT.md)，玩法见 [COMPANION.md](COMPANION.md)。

| 项 | 状态 |
|---|---|
| 官方 MJCF / BAM M6 / ONNX / 61 维 / 50 Hz | ✅ 桌面 + 端内 MuJoCo 验证；BAM 与官方 Python 对拍 < 1e-9 |
| 全技能调度（walk / sit / rise / roulade / kick / ground pick） | ✅ 模拟器实测逐项通过 |
| manifest 解析 / 自定义策略热加载 | ✅（walk 槽支持 manifest 条目与配置覆盖；manifest 声明校验 model_api / robot.model / obs_len / action_len 于 2026-11-17 补齐） |
| 本地 intent API（HTTP） | ✅ 71 个 (方法, 路径) 匹配臂 / 64 条唯一路径（同一路径 GET+POST 记两臂、按路径去重；`/time /life /mcp /backup /care /heard /rules` 双动词）：`/state /skills /twist /head /body /skill /sit /posture /ground_pick /push /reload /checkpoint /restore /fork /branches /branch/select /branch/drop /seek /step /care /feed /pet /night /rules /quests /quests/day /days /collection /life /export/vetbook.{json,md} /export/trajectory /peers /peers/name /peers/start /peers/pair /peers/greet /peers/gift /chorus /path /path/cancel /heard /sound /mouth /look /wheee /flashlight /mode /power /fingerprint /sensor /sensors /timeline /config /time /carry /shutdown /backup /backup/restore /floor /parent /pad /ensemble /mcp` |
| 官方 robot.* 协议面（JSON-RPC 2.0 + NDJSON，`robot.move /head /do /health /subscribe`，robot.subscribe 按订阅者 hz 服务器端降频的 50 Hz robot.state 推送） | ✅ 端内 TCP 兼容层（2026-11-17 补齐，回环监听；官方客户端可按 API_VERSION=51 语义驱动数字鸭） |
| iOS SwiftUI + Metal + C ABI | ✅ CI 模拟器 **205/205** 会话断言（run 49445046440 @ 15d40dcd）+ XCUITest + 设备切片 + 未签名 IPA（详见 REPORT.md） |
| 3D 外观 | ✅ 几何直接取 MuJoCo `mesh_vert`+`mesh_face`，颜色按 `mat_rgba` 解析；PBR + 接触阴影 + 两 tick 位姿插值；与官方渲染对照一致（白壳、橙嘴/橙脚） |
| Android（Kotlin + GLES3）| ⚠️ main 的 15d40dcd 上冒烟红（run 49445046462：帧率 95.75% 越过 95% 上限），本分支 feature/sensor-depth-and-mic-cadence 已修（run 49505918858 绿）+ 16 KB 页对齐检查 + 可安装 debug APK |
| 官方声音合成 | ✅ `sounds/` 原样编译进核心（7 个音色：greet/chirp/coo/peck/inquire/alarm/wheee；变体按官方配方分配，greet 与 chirp 各 12、wheee 6、其余各 10），两端接扬声器 |
| 麦克风 | ✅ 两端真实拾音（RMS + 过零主频；iOS 10 Hz、Android 同为 10 Hz、分析窗 128 ms（相邻窗重叠），带真实时间戳进 `/sensor`） |
| 相机 | ✅ Director 模式：系统相机取静帧 + 鸭子按屏幕取景合成；无相机时走棚拍背景，不假死 |
| 手机 IMU 扰动 | ✅ 两端已接：iOS 走 CoreMotion `userAcceleration`，Android 走 `TYPE_LINEAR_ACCELERATION`（无此传感器时用裸加速度计 + 重力低通），同一套 1.2 g / 0.4 s / ×0.8 规则，都汇入 `duck_core_push` 的躯干冲量 |
| 深度障碍 / AR | ✅ 深度障碍已做（真机限定）：iOS 用 ARKit world tracking + `sceneDepth` + 水平面检测，Android 用 Camera2 后置 DEPTH16（刻意不用 ARCore）；两端各生成 `obstacles.xml`，核心把静态 AABB 并入 MuJoCo 世界，鸭子会真的撞上真家具。⚠️ 仍未做：鸭子原点没有 AR 锚点（iOS floor 偏移恒为 0.0）、两个壳都不把深度读数 POST 成 depth 读数，所以 `/sensors` 的 depth 行与 8×8 ToF 网格在实机上仍是空的（ToF 降采样只有单元测试在调） |
| 真机 | 未验证（iOS 需签名凭据、Android arm64 未跑；CI 无物理设备） |

> CI 证据与实跑号记录在 [REPORT.md](REPORT.md) §四之七十二 及其后的批次节；本节只写状态，
> 个别数字只为说清状态本身，不复述全部账目，免得两处各说各话。

---

## 1. 唯一可验证的基准

| 基准物 | 内容 |
|---|---|
| 身体 | 官方 MJCF：`robot_walk.xml` / `robot_allcollisions.xml` / `robot_allcollisions_rollers.xml` / 各自 backlash 变体 |
| 大脑 | 官方导出的 ONNX 策略（61 维观测 → 14 维动作，normalizer 已烘焙进图） |
| 回路 | `robotd` 50 Hz 控制循环、Limp → Homing（2 s 力矩爬升）→ Ready、安全与摔倒判定 |
| 行为 | velocity / velstand / standup / sitstand / groundpick / ballkick / roulade / roller 全技能集 |
| 接口 | JSON-RPC 2.0 + NDJSON、policy manifest、`duckctl`、官方手机 App 协议 |
| 孪生定义 | 官方 `scripts/duck-sim` 与 `docs/design/simulation.md`：*"Not a mock, and not a test harness. A twin, with a written-down boundary."* |

验收方式：同模型 + 同策略 + 同初始状态 + 同命令序列 → 与官方 duck-sim 的关节轨迹/接触事件逐步对齐。

---

## 2. 能做到（保真度分级）

> 百分比是工程估计，标注了对应的比较对象。

| 维度 | 保真度 | 说明 |
|---|---|---|
| 外形 / 几何 | **100%**（对官方 mesh） | 官方 MJCF + STL 公开；逐三角面一致 |
| 材质 / 颜色 | ~95% | 官方未发布完整材质规格，按产品图与实物照片校准 |
| 关节结构 / 运动学 | **100%** | 同一模型：关节轴、限位、连杆、质量、惯量 |
| 动力学 / 执行器 | **100%**（对官方模型） | MuJoCo + BAM M6（XL330 电压律、反电动势、Coulomb/Stribeck/负载摩擦）+ ±1° 齿隙 + 域随机化 |
| 动力学 / 执行器 | ~90–95%（对某一台真机） | 制造差异、磨损、温度、线缆柔性、地板微观差异无法完整建模 |
| 策略 / 步态 | **100%** | 直接运行官方 ONNX，不重训、不手写动画 |
| 行为 / 状态机 / 安全 | 官方常量逐字对齐（~26° 倾角、0.3 s 预测、3 tick 防抖、6.6 V 坐下关机、deadman、HOME_RAMP 2 s 线性爬升）；tick 主干顺序按官方 robotd 排布（2026-11-17 对齐：gate→bring-up→shutdown→limp-fall→pickup→平滑→idle→step→apply）。**与真机逐帧一致性做不到**（见 §3.1）。 |
| 交互映射 | 功能 **100%** | 手柄 → 触屏 / 蓝牙手柄；`duckctl` → 调试面板 |
| 软件协议 | **100%** | JSON-RPC 2.0 + NDJSON `robot.*` 方法面（含 robot.subscribe 订阅推送）、policy manifest、官方手机 App 协议语义已实现（详见 §5） |
| 手机传感器接入 | API 层 100% | 全部可读取；核心只长期保留 IMU / camera / microphone / depth 四类读数，其余类别既不落库也不改写 sensor mode（不会进观测、不会进记录）；语义映射见 §4，只有一部分与鸭子传感器同构 |
| AI 可配置 | **100%** | 策略槽 + manifest + intent API（详见 §5） |
| 真实世界物体交互 | ~60–90%（视场景） | 相机/LiDAR 能给几何，给不了质量、摩擦、柔顺性 |
| 跨平台一致性 | **100%** | 同一 Rust/C++ 核心 + MuJoCo + ONNX，iOS/Android 只分 UI 壳 |

---

## 3. 做不到（直接列出）

### 3.1 与某一台真机逐帧 / 长期一致
- 没有该机的关节遥测与标定数据。
- 真机存在舵机个体差异、齿隙磨损、温度漂移、线缆柔性、地板差异。
- 真实世界本身不可重复：同一只真鸭走两次也不会逐帧相同。
- 官方项目自己也没有给出量化 sim2real 误差；其孪生文档明确写道，一整周的真机 bug *"The twin would have caught none of them."*
- **能做的是**：对官方模型 100%；若有真机 + 遥测，可做系统辨识标定，把差距压到较小范围，但长期仍会发散。

### 3.2 手机传感器 ≠ 鸭子的传感器
- 鸭子：14 个关节编码器 + 躯干 IMU（陀螺 + 四元数）+ 头部 8×8 ToF（45° FOV、4 m、15 Hz）+ 相机 + 麦克风。
- 手机：没有 8×8 ToF（多数机型）；LiDAR 只有部分 iPhone Pro / 安卓旗舰；IMU 噪声、安装位置、坐标系不同；相机 FOV 不同。
- 可以**统计匹配**（降采样、加噪、限幅），做不到**硬件级等价**。

### 3.3 真实世界物体的动力学
- AR 平面/物体识别能得到几何，得不到质量、摩擦、柔顺性、铰链自由度。
- 数字鸭可以"看见"你的桌子，但无法精确知道推杯子需要多大力。

### 3.4 物理存在感
- 800 g 的重量手感、真实接触力、电机发热、电池化学、磨损——无法数字化。

### 3.5 "所有手机传感器都参与"且仍然 1:1
- GPS、气压计、NFC、蜂窝、霍尔传感器在鸭子身上没有对应物。
- 硬把它们映射成鸭子行为是编造，不是复刻。它们只能用于场景/环境上下文。

### 3.6 逐帧复现某段真机视频
- 需要关节级遥测 + 同步视频；即使有，混沌系统也会很快发散。

### 3.7 法务（非技术，但会阻塞发布）
- 两个官方仓库是 Apache-2.0，但**许可证正文没有单独说明 3D 资产/mesh 的条款**，需要逐一审计。
- 硬件本身不开源；公开的是仿真模型与 mesh。
- Apache-2.0 不授予商标权：App 不能暗示 Pollen Robotics 官方背书。

---

## 4. 手机传感器怎么用才不破坏 1:1

关键事实：**鸭子的 61 维观测里没有手机传感器**。它只有：

```
陀螺 3 + 投影重力 3 + 关节位置 14 + 关节速度 14 + 上一动作 14 + 命令 13 = 61
```

如果把手机 IMU 直接替换鸭子的 IMU，你晃手机鸭子就会踉跄——真鸭不会，这**恰好破坏** 1:1。正确做法是：

| 手机传感器 | 鸭子对应 | 推荐用法 | 保真度 |
|---|---|---|---|
| IMU（加速度/陀螺/重力） | 躯干 IMU | 世界/相机稳定；可选的"扰动输入"（摇晃=外力）；AR 锚定 | 高 |
| 摄像头 | 头部相机 / mediad | AR 透视、环境纹理、光照估计、视觉感知 | 中高（FOV/位置不同） |
| LiDAR / ToF（部分机型） | 头部 8×8 ToF | 降采样为 8×8 + 距离相关噪声模型 | 中；无 LiDAR 机型用单目深度估计，低 |
| 麦克风 | 麦克风 | 声音事件、语音、quack 触发 | 高 |
| 触屏 | 无 | 推、摸、施力（在接触点施加外力） | 新增交互（非复刻） |
| 环境光 | 无 | 场景光照 / PBR 环境光 | 新增 |
| GPS / 气压计 / NFC / 蜂窝 | 无 | 场景选择、位置标签 | 非鸭子感官 |
| 振动马达 | 无 | 触觉反馈 | 新增 |
| 扬声器 | 扬声器（语音合成） | ✅ 官方 `sounds/` 合成器原文件编进核心：`greet`/`chirp`/`coo`/`peck`/`inquire`/`alarm`/`wheee`，按种子确定音色，变体轮换 | 高（同一套配方，同一采样率） |
| 蓝牙 / Wi-Fi | BLE / Wi-Fi 控制通道 | 连真机、连官方 App、连外设 | 高 |

### 三种运行模式（必须明确区分）

1. **Twin 模式（1:1）**：鸭子的本体感知全部由 MuJoCo 产生；手机传感器只驱动世界/AR/扰动。行为与官方模型等价。
2. **AR 模式（身体 1:1，环境真实）**：鸭子渲染在你的房间里，相机/LiDAR 提供地面与障碍几何；物理仍由 MuJoCo 计算。环境是近似的。
3. **附身模式（非 1:1）**：手机 IMU/触摸直接充当鸭子的感官。同一个大脑，不同的身体输入——好玩，但不再是那只鸭子。

---

## 5. AI 可配置架构

- **低层策略槽**：导入任意 ONNX + manifest；校验 `obs_len=61` / `action_len=14` / `model_api` / `robot.model`（manifest 声明层，2026-11-17 起；张量形状由官方 duck-control 加载路径兜底）；热切换（替换正在驱动的网络时先回 home 再换，官方 disturb 门控语义）；加载失败保留当前正在运行的集合。
- **高层 intent API**：官方"客户端只发 intent"的设计——移动端暴露本地 HTTP intent API 与官方 `robot.move` / `robot.subscribe` / `robot.health`（JSON-RPC 2.0 + NDJSON，端内 TCP 兼容层）两条路；用户可用本地或云端 LLM/脚本/agent 驱动。
- **安全层始终权威**：自定义 AI 不能绕过关节限位、deadman、摔倒保护——这也是 1:1 的一部分。每次 tick 被安全层钳制的原因（Deadman/Range/NotFinite）通过 `movement.limited_by` 语义上报。
- **训练闭环**：`microduck_rl` 训练的自定义策略可直接导入。
- **模式标识**：官方策略 = 「1:1 大脑」；自定义策略 = 「同身体，不同大脑」，UI 明确标注，避免混淆。

---

## 6. 技术路线（最大保真）

- **共享核心**：MuJoCo（官方 MJCF，逐参数一致）+ ONNX Runtime（官方策略，逐权重一致）+ 移植 `robotd` 的 tick 顺序、状态机、安全常量（优先复用官方 Rust crates，而非重写）。
- **渲染**：官方 mesh，PBR；渲染 60 fps，物理固定 50 Hz，解耦。
- **移动壳**：iOS（CoreMotion / ARKit / Metal 或 Unity）、Android（SensorManager / ARCore / Filament 或 Unity）。
- **验证**：录制/回放 + 与官方 duck-sim 的轨迹对比；每个策略、每个技能单独验收。
- **性能目标**：物理 + 策略 < 2 ms/tick；中端机稳定 50 Hz，低端机降渲染不降物理。

---

## 7. 当前环境的现实约束

- 本机（Windows）已有：Node、.NET、Visual Studio、Git、Python。
- 本机缺少：Android SDK/NDK、Unity、Rust、Flutter、CMake/Ninja——可安装。
- **iOS 无法在 Windows 上编译/签名**：需要 macOS + Xcode，或云 CI（GitHub Actions macOS / Codemagic / Unity Build Automation）。
- 我这里没有 iPhone/Android 真机可测；传感器行为最终必须在真机上验收。

---

## 8. 里程碑（草案）

| 阶段 | 交付 | 验收 |
|---|---|---|
| M0 | 资产与许可证审计、保真度规格冻结 | 法务清单 + 参数对照表 |
| M1 | 桌面验证：官方 MJCF + 官方 ONNX 走路 | 与官方 duck-sim 轨迹对齐 |
| M2 | 移动核心：MuJoCo + ONNX + 50 Hz 循环 | 手机上稳定走路 |
| M3 | 全技能 + 状态机 + 安全 + 交互 | 每个技能逐项验收 |
| M4 | 手机传感器桥 + AR 模式 | IMU/相机/LiDAR/麦克风/触摸 |
| M5 | 策略管理 + intent API + 自定义 AI | 导入/热切换/回退 |
| M6 | 保真度回归 + 性能/功耗调优 | 设备矩阵报告 |

---

## 9. 待确认

1. 1:1 基准：官方模型/duck-sim（推荐），还是某一台真机（需要遥测标定）？
2. 是否拥有真机？能否导出关节遥测/视频用于标定？
3. 目标机型：是否有 LiDAR / ToF 设备？决定深度感知路线。
4. App 形态：虚拟房间 / AR / 两者？
5. AI 配置范围：只换低层策略，还是也要接入 LLM/agent 高层？
