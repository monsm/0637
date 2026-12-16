# 全维度审计修复 · QA 记录（2026-12-16）

> 小盯（测试兼 CI）· 对照 `docs/AUDIT_2026-12-15.md`（78 条存活发现）
> 复核对象：`feature/sensor-depth-and-mic-cadence` 尖端 `cf8d6faa`（含审计修复、QA 记录与两笔门禁修复），审计基线 `main`（`15d40dcd`；之后 main 只多一笔截图提交 `574d1b43`，已并入分支）
> 发布前一票否决权在本记录末尾。

## 一、结论先行

**放行**。四个 workflow 在尖端（及其所属的最后一次触发提交）上全绿；本地十道门禁与三个自检全绿；红线未越（§四）。「双端 + CI 全绿」达成，可合回 `main`——合前只差把 main 上那笔截图提交并进来（§六）。

## 二、CI 状态（每个 workflow 的最新 run）

| 工作流 | run | 提交 | 结论 |
|---|---|---|---|
| Core | 49735793092 | `62dcfa5c` | success |
| Android | 49735185534 | `93086039` | success |
| Contracts | 49762188098 | `1a0c68c7` | success |
| iOS | 49762188195 | `1a0c68c7` | success |

> 之后分支又并入了同事的三笔 iOS `@MainActor` 修复（`94892ebb`、`3e9abe15`、`3fe58a46`：动词重试、prop 动词、控制器 teardown 都在主 actor 上，核心不再是多线程共用）与两笔门禁修复（`62dcfa5c` D0 在 dispatch 上只判最后一笔、`515aa59a`+`1a0c68c7` 半速检查量速率），尖端由截图机器人的 `cf8d6faa` 收尾。

`d0383268` 之后不再有 `core/`、`patches/`、`scripts/` 改动；`f28f68d6` 之后只有 `ios/` 下的测试改动，不触发 Android 的 path 过滤。

## 三、本轮落地的东西

两波修复工作流（48 + 9 = **57 条**审计发现，每条都过了一个只看证据的复核者，三态：CONFIRMED / INCOMPLETE / WRONG）加本会话的后续补丁：

- **核心** `923c5a12` + `d0383268`：sensor mode 只属于核心保留的四类读数；fork 带 vetbook；wake_ups / starts 真计数；restore_days 去重；RestoreBackup 额度基线；意图队列每 tick 只吃一条昂贵意图；LAN peer_count 只数已配对、greet 洪水；连接上限原子占位 + 请求总时限；manifest 名字的冒号检查；MCP move 边界；61 维观测 / 安全层钉形状测试（`OBS_LEN == 61`、`ACTION_LEN == 14`、非有限值拒绝、行程夹紧）。
- **iOS** `19aa880c`：walk 会话累积（一次取整、settle 才进位）；取消不再被吞；PlayMoreGames 任务生命周期；RPS 门；备份导出回主线程；相机竞态；vetbook 有界读；麦克风耳朵释放；语音开关先守门再持久化；pad sender 生命周期；pushCompare 先 drop 旧 branch-b 再 fork；Director 不叠房间灯；三个新测试文件。
- **Android** `70d9ebd9` + `5c666fcd`：pad sender 随生命周期停；away recap 改为 lifetime 计数差分包基线；rewind 25 tick 与 iOS 对齐；Director NO CAMERA；语音隐私提示；任务板等待文案；HUD 状态；传感器监听注销；心跳 / 照护轮询下主线程；ProgressStore 同步；SpeechFeed 执行器；pushCompare drop；重载门；DaysSheet KDoc；两个新 JVM 测试（`BranchVerdictTest`、`DuckInputStateTest`）。
- **上游补丁** `e9945209`：odometry 的 restore 先把整份快照读进局部变量、校验脚索引再落笔。
- **脚本与契约** `21e47865`：check-protected-paths 从「点名」变成「拒绝」门（带理由的 `[protected-reviewed: …]` 才放行）；check-ui-baseline 的指标集合（`--retire NAME`）；check-ui-features 的门锚点与改名自测；check-ui-scope 读整段推送；check-copy-values 的 `String(format:)` 包裹；check-routes 的 show*；workflow 的 bionic-stub 与 iOS smoke-log；`contracts/ui-baseline.json` 与 `contracts/ui-entries.json` 的日期化记录。
- **CI 稳健性**：`a351019d`（拍手 15 ms 连发 8 次）；`66d710e6`（quack 检查认鸭子的任何一种声音）；`bfbd3461`（iOS build job 上限 60→90 分钟，并把归因写对）。
- **today 卡片** `02a718f8`、`6e1a1f45`：事实先写、鸭子点头在后；取不到记录明说「鸭子的今天还没到」而不是空白；读重试 3 次；`duckState()` 只认 2xx。
- **镜子测试** `79803e5c`、`83eca910`、`d2cc8ca4`、`b811406e`：第二次及以后的镜子 tap 改 ask-until-taken（30 秒预算、2 秒一次），重试只在 verdict 仍说 curious 时继续（被拒的 tap 不推进脸序，被接下的会）。
- **文档**：`5f955977` 及其之前各 docs 提交（FIDELITY / REPORT / README / contracts 文案）。

**复核者标为 INCOMPLETE / WRONG 的 10 条**已逐条处理：两处 pushCompare（iOS / Android）补 `/branch/drop`；`ffi.rs` 的 PadSwitch 注释改正；`check-ui-features` 给三个门加自己的台账行并加改名自测；`check-protected-paths` 的 `resolve_base` 先验证 before-sha 可 diff；contracts README 与 workflow 文案改齐；DaysSheet KDoc 与 days-months 台账行；`Copy.kt` 对应的重载门补到 Shell.kt；`MicFeed` 遗留的 `setVoiceCommands` 持久化顺序。`Shell.kt` 那条 WRONG 的理由是「`state: String?` 传给 `parseLifeEvents(String)` 编译不过」——对照 CI：Android 的 Build APK 在 21e47865（第一个带上 70d9ebd9 Android 改动的 run）编译成功，该前提不成立。

## 四、红线复核

- **61 维观测**：零改动；`923c5a12` 新增的测试把形状与安全不变量钉住。
- **安全层**：唯一邻近改动是 `runtime.rs` 里 fall predictor 的 warm-up 闸门 `self.safety.imu_ready()` → `self.imu_ready()`（原来在 MuJoCo body 上恒开、与文档相反）；复核者 CONFIRMED，改动带 `[protected-reviewed: …]` 行，`check-protected-paths` 放行。
- **手机是外设**：`sensors.rs` 的边界说明与 `/sensors.note` 未变；手机传感器仍不进 61 维观测。
- **事实不编造**：文档改的都是对着代码当前状态；本轮无假数据。
- **D0**：每笔推送都按范围拆开（core、iOS、Android、scripts、patch 各自一笔），Contracts 的 UI-scope 门逐笔通过；本地无 before-sha 时 `check-ui-scope.py` 按设计回退到 `merge-base(origin/main)..HEAD`，读的是整条分支的混合范围（会报 FAIL）——CI 上每笔推送的 Contracts 都是绿的。

## 五、本地门禁（尖端复跑）

十道静态门禁全过：copy keys（544/544）、copy values（530 shared）、ui-baseline（`shell_kt_lines 4777 ≤ 4777`、`content_view_lines 1899 ≤ 1899`）、ui-entries（56 行、108 锚点）、routes、ui-components、contrast、hit-targets、ui-parity、ui-features；三个自检（ui-baseline、protected-paths、ui-features）全过。

## 六、遗留清单（诚实登记）

| # | 遗留 | 原因 | 去向 |
|---|---|---|---|
| 1 | `duck-emotion`：把当前情绪暴露成一个 UI 元素（`controller.propCues.emotion` 已有） | 测试靠时间猜情绪时间线何时结束；`duck-last-skill` 是「最后一次被接受的动词」，不反映时间线是否仍在播 | 已排进队列，单独一笔（动 app 的 UI 层，触发 iOS + Contracts，单独验证） |
| 2 | `loadPolicyOnBranchB` 在载入中途关掉 sheet 会被协程取消 | 与 pushCompare 同形；pushCompare 已用 NonCancellable 收尾，A/B 载入的收尾语义（要不要回 trunk）待定 | 单独一笔 |
| 3 | `fetchBackup` 的根修在 `DuckController.swift`（回调线程） | `BackupSheet` 侧已修完；控制器侧留给 iOS 壳的下一笔 | 单独一笔 |
| 4 | 心跳在面板关闭后的真机拍击；冷启动后心跳开关需开过一次面板才生效（与 iOS 对齐） | 模拟器无触觉；行为与 iOS 一致 | 真机 QA |
| 5 | 深度读数 POST 成 `/sensor` 的 depth（REPORT 已记「本轮未做」） | 深度障碍已并入 MuJoCo | 独立任务 |
| 6 | `postBranchVerdict` 的 catch-all 在 reload 超时下显示 "no local server" | 仅文案 | 小额跟进 |

## 七、QA 结论

**放行，可合回 `main`**：`main` 上多出的截图提交 `574d1b43` 已并入分支（`41afb2b9`，只冲突在 `dist/*.png`，按分支这版解决，合并后的树与合并前的尖端逐字节相同），所以 `main` 已是分支的祖先，合回去是纯快进——不用 force、`main` 上不留 merge commit。合入后确认 `main` 上四个 workflow 的最新 run 全绿即可。遗留 1 已排进队列；2–6 不阻塞放行。


签字：小盯（测试 / 兼 CI）· 2026-12-16

## 八、合入 `main` 后的 D0 红（记录与豁免）

快进推送到 `main`（`574d1b43..b7cf5723`，78 笔）之后 main 上四个 workflow 的结论：

| 工作流 | run | 提交 | 结论 |
|---|---|---|---|
| Core | 49811665045 | `b7cf5723` | success |
| Android | 49811665200 | `b7cf5723` | success |
| iOS | 49811665096 | `b7cf5723` | success |
| Contracts | 49811665052 | `b7cf5723` | failure — 第 13 步 UI batches stay out of the core (D0) |

原因：快进把分支上的各笔推送并成了一个推送范围；D0 门读 `github.event.before..HEAD`，也就是 `574d1b43..b7cf5723` 整条分支，范围里同时有壳层文件和 7 笔 `core/`、`patches/` 提交（§四 D0 那条：它们在分支上是各自单独推的，逐笔绿），范围内没有任何 `[scope-exempt: …]` 行，于是被拒。同一推送上 `check-protected-paths` 放行（`[protected-reviewed: …]` 在范围内）。红线未越：61 维观测零改动（§四）。

处理：不改 `main` 的历史、不 force；按门禁自己的豁免方式补一笔文档提交，提交信息里带 `[scope-exempt: 真实理由]` 记录这次快进合入，门禁本身不动。这一笔只改 `docs/`：推送范围 `b7cf5723..新提交` 里没有壳层文件也没有受保护文件；整段 `574d1b43..新提交` 在本地用 `check-ui-scope.py` 复跑时按豁免行放行。

教训：特征分支快进合入 `main` 时，`github.event.before..HEAD` 是**整条分支**而不是分支上的最后一次推送——分支上逐笔绿不等于合入那次 push 绿。合入前就应把 `[scope-exempt: 真实理由]` 写进合入范围里某笔提交的信息；dispatch 只判最后一笔，所以分支上的 dispatch 复核（以及本地 `merge-base(origin/main)..HEAD` 的 FAIL）都挡不住这一条。
