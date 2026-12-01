# 真机硬件事实 · 孪生对照

> 老铁（硬件 / 嵌入式）整理，2026-11-13。只写真机的事实和孪生现在的差距。
> 改什么、怎么改归老周（核心 / 协议），界面归小鹿，真机与 CI 验证归小盯。
> 上游路径前缀 `upstream/microduck/`，核心路径前缀 `core/duck-mobile-core/`。
> 每一项都带出处；没有出处的一律写「未确定」，不猜。

## 0. 一句话

孪生在**控制语义**上是 1:1 的（上游 `duck-control` / `robotd` 的源码原样编译），差的全在**硬件边界**：
电流单位、电池曲线、热、没有足底力传感器、没有深度源、Android 没接 IMU。

## 1. 本体与电源

- 25 cm、800 g，Rockchip RK3566，50 Hz 控制回路（`README.md:29-30`、`deploy/robotd.toml:63`）。
- 电池 NP-F550，2S Li-ion，**直接喂舵机，没有稳压**（`duck-control/src/model.rs:159-171`）。
- 满电按带载 8.2 V、空电 6.6 V 算（`model.rs:171,175`）；电量百分比 = `(v−6.6)/1.6` 线性（`model.rs:186-191`），用 1 Hz、α=0.1 的 EMA 电压（约 10 s 时间常数，`robotd/src/main.rs:128-133,4374-4382`）。
- 空电 ≤ 6.6 V：坐下 → 道别叫声 → 断电（`main.rs:3111-3117,3150-3176`）。

## 2. 一条总线

- 15 个舵机 + 一块 IMU 板，**共用一条 UART，1 Mbps，Dynamixel 协议 v2**；没有第二条总线（`docs/design/robotd-design.md:23,32`、`duck-control/src/model.rs:103`）。
- ID：右腿 10–14，左腿 20–24，颈/头/嘴 30–34；IMU 板 200（`duck-ipc-proto/src/lib.rs:658-662`、`duck-control/src/model.rs:101`）。
- 每个 tick：一次 sync_read（位置/速度/电流等 12 字节，寄存器 124）＋ 一次 sync_write（15 个目标位置）；电压和温度 1 Hz 另读（`duck-control/src/bus.rs:36-37,50-51,574-578,653-659`）。
- XL330：4096 counts/rev，固件 kp 除数 256，PWM 上限 885（`bam` 锁定 `62bd8ce`，`bam/dynamixel/actuator.py:79-99`）；kp = 200（`duck-control/src/safety.rs:75`）。
- **固件电流限幅 1.75 A**（`bam/dynamixel/actuator.py:98`）→ 力矩上限 = kt × 1.75 A = **0.641 N·m**。
- 500 ms deadman，只清 twist，头部命令不动（`duck-control/src/safety.rs:74,366-395`）。

## 3. 传感器

- **IMU**：LSM6DSV16X，挂在舵机总线上，id 200（`duck-control/src/imu.rs:1-17`、`model.rs:101`）。每 tick 一次，50 Hz；陀螺 ±500 dps 原始计数（0.0175 °/s/LSB），姿态是片上 SFLP 出的半精度四元数；主机只做 3 点中值去尖峰，没有低通（`imu.rs:8-14,47-54,154-173`）。预热 25 帧（≈0.5 s）前不给安全层投票（`imu.rs:100-106`、`safety.rs:312-327`）。
- **足底：没有力传感器。** `Sensors` 只有位置、速度、电流、IMU 四项（`duck-control/src/io.rs:16-27`）。接触是运动学锚点推的：每只脚 4 个角点、锚点切换要连续 2 tick 确认（`odometry/src/lib.rs:25-31,47,123-278`）。
- **ToF**：VL53L5CX 或 VL53L8CX（板上可换，启动时读 revision 决定），原生 **8×8**、45°×45° FOV、**15 Hz 是硬件上限**（`tof/src/sensor.rs:79-102`、`kinematics/src/tof.rs:32-34,104-119`、`tof/vendor/vl53l5cx/vl53l5cx_api.h:563-564`）。
- ToF 的每一格带 ST 的状态字节：有效 [5,9]、无目标 255、其余不可用；**线上走毫米 i16 + 状态字节**，不是米（`tof/src/lib.rs:73-103`、`duck-ipc-proto/src/lib.rs:5330-5357`）。< 0.10 m 当盖板串扰丢掉（`kinematics/src/tof.rs:99-101`）。驱动不设量程、不做滤波。
- ToF **不在 61 维观测里**，50 Hz 回路不读深度（`tof/src/main.rs:6-12`、`duck-control/src/obs.rs:12-32`）。
- **头 IMU**：zero3 是 BMI088（Madgwick，100 Hz，默认关），beta 是另一颗 LSM6DSV16X（60 Hz）；只喂头部构图，不进 61 维（`tof/src/imu.rs:1-20`、`robotd/src/head_imu.rs:1-41`）。

## 4. 电流 / 电压 / 温度

- `present_current` 每个 tick 读，**单位毫安**，是整机**唯一的受力感知**（`duck-control/src/io.rs:21-25`、`bus.rs:36-37`）。
- `present_input_voltage`：0.1 V/计数，1 Hz，和温度同一次事务（`bus.rs:50-51,653-659`）。
- 温度：1 Hz，**不参与控制**；真正的保护在舵机固件自己身上——`shutdown` 寄存器 = 52（过载｜电冲击｜过热，刻意清掉输入电压位，免得满电 8.4 V 把舵机锁死）（`model.rs:118-129,238-249`）。
- 运行时**不用电流做任何限幅**：它是观测，不是执行器保护。

## 5. LED 与音频

- **12 颗离散 LED**：`face:rgb:red|green|blue`（手电）、`face:cam:red`、`face:gr2:green|red`（状态）、`face:gb:green|blue`（网络）、`face:gr1:green|red`（电量低）、`face:green1|green2:green`（电量中/高）（`duck-ipc-proto/src/led.rs:23-43`）。
- 只有 Off / On / Blink 三态，写值只在变化时发生；Blink 用内核 timer 触发器（默认 500/500 ms）（`led.rs:45-125`）。
- 刷新：robotd 1 Hz（手电按下立即），configd 网络灯 2 s，mediad 相机灯 250 ms（`robotd/src/leds.rs:1-9,21` 等）。
- 电量灯 5 档，阈值 [5,15,40,70] %，±3 % 回差（`robotd/src/leds.rs:39-85`）。
- 手电 7 色：白、红、绿、蓝、黄、青、品红（`robotd/src/leds.rs:134-142`）。
- 音频：TLV320AIC3104 声卡，**48 kHz**，`sounds` crate **现场合成**（不发货 WAV 素材），单客户端播放，新声音掐掉旧的（`robotd-params/src/lib.rs:1405-1433`、`sounds/src/synth.rs:13`、`robotd/src/sound.rs:1-28`）。
- 13 个官方情绪：`.json` 关键帧 + `.wav`，驱动的是策略命令（颈/头/身/嘴/twist），不是关节（`robotd/src/emotion.rs:22-87`）。

## 6. 网络口

- **UDP 手柄**：`netpadd`，端口 4210，28 字节 `DKPD`（magic/version/flags/seq/t_ms/6 轴/按键），回执 24 字节 `DKST`，健康 `DKRB`；seq 必须单调递增、超前 >1000 丢；静默即放手（`docs/robot/udp-pad.md`）。
- 这是**唯一**能让手机驱动真机的口；BLE 走 `btd`，ToF 流不走 BLE（`btd/src/route.rs:525-530`）。

## 7. 孪生对照（差距 + 归属）

| # | 项 | 真机 | 孪生现在 | 影响 | 归谁 |
|---|---|---|---|---|---|
| 1 | 电流单位 | 毫安（`io.rs:21-25`） | ~~力矩 × 100~~ → 已改 τ/kt×1000 | 抓取分类器原本永远判不出「被握住」 | 老周过目（已落） |
| 2 | 力矩上限 | 1.75 A → 0.641 N·m | 0.963 N·m（`bam.rs:123-125`） | 腿比真鸭硬 1.5 倍，孪生撑得住的姿势真机撑不住 | 老周 |
| 3 | 电池曲线 | `(v−6.6)/1.6` | `(v−6.0)/2.4`（`runtime.rs:2285`） | 6.6 V 时真机 0 %、孪生 25 %；整条曲线偏乐观 | 老周 |
| 4 | 电池会不会耗完 | 会，≤6.6 V 坐下断电 | 没有库仑积分，`vin` 恒 7.4 V | 停在 58 % 永远；断电只能靠重载压降触发 | 老周 |
| 5 | 热 | 舵机自报温度，固件 shutdown=52 保护 | 恒温 25 °C（`mujoco.rs:962-977`） | 不会热、不会降额、不会 lock | 老周 |
| 6 | 足底接触 | 无传感器，运动学锚点推 | 上游 odometry 原样编译 | 无差距（这是事实，不是缺陷） | — |
| 7 | ToF 数据源 | 8×8 @15 Hz，毫米 + 状态 | **没有深度源**；`to_tof_grid` 无调用方 | 客户端问「鸭子看到什么」永远是空 | 老周（实现）/ 我（规格） |
| 8 | ToF 降采样算法 | 原生 8×8 | 线性下标，256×192 时 64 格全取最左一列 | 一接线就是错的 | 老周 |
| 9 | 手机 IMU | —（真机没有手机） | iOS 已接（g，1.2 门限×0.8）；Android 没接 | 两端手感会差约 10 倍（g vs m/s²） | 小鹿（Android）/ 我（口径） |
| 10 | 手电 7 色 | 7 色 | 界面只会切白色（`Shell.kt:245`、`DuckController.swift:1998`） | 功能缩水 | 小鹿 |
| 11 | Blink 语义 | 状态/低电会闪 | 界面只画常亮/空条 | 显示不一致 | 小鹿 |
| 12 | 模式切换提示音 | 走一声、滚轮两声 | 没有 | 少了提示 | 老周 |
| 13 | theremin / chorale | 有（手距合成、多鸭合唱） | 没有（`/chorus` 只同步动作） | 玩法缺失，FIDELITY 未列 | 小满定优先级 |

## 8. 我做了 / 没做

- 做了：第 1 行（电流单位）的修正 + 单测；`REPORT.md`、`FIDELITY.md` 两处不实的描述改为属实。
- 没做：第 2–5 行是核心与步态验证，归老周；第 9–11 行是界面，归小鹿；第 7–8 行的规格我出，实现归老周。
- 备件：真机 UDP 手柄发送端（28 字节 DKPD，含 seq/keepalive/放手语义）已写好并测过 8 项，属协议，交老周决定落不落。
