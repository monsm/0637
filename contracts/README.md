# Contracts · UI 契约门禁（B1，2026-11-15）

> 来源：`docs/UIUX_REFACTOR_2026-11-15.md` §5 批次 B1。静态检查，零 UI 代码，Windows/ubuntu/macos 都能跑（纯 Python 标准库）。

## 这是什么

双端 UI 的静态护栏。规矩只有一条：**每个阈值由脚本从代码现场算出（`--update`），只许变好不许变坏**；想改基线必须带着解释单独提交。各脚本守多少条、多少项，以脚本自己的输出为准（`python3 scripts/check-ui-entries.py .` 会打印当前台账行数与锚点数），本文件不重复抄写会过期的数字。

| 脚本 | 守什么 | 基线/例外 |
|---|---|---|
| `../scripts/check-copy-keys.py` | 两端 Copy 键**集合**相等（B4 §6.4 原有） | 无 |
| `../scripts/check-copy-values.py` | 两端 Copy 键**值**一致（插值/格式占位归一后比较；`String(format:)` / `.format()` 包裹的 pick 同样读到字面量；单侧形状重组豁免） | `copy-exceptions.json`（platform_facts + pending，只缩不扩） |
| `../scripts/check-ui-baseline.py` | 债务棘轮：指标清单与数字全在 `ui-baseline.json`（固定字号、深色硬写、按压零反馈、模态布尔、god 文件行数、颜色字面量；saveable/BackHandler/customActions/播报/减动效等护栏只许增）。指标**集合**也是契约：新增指标必须手改 JSON 并单独提交；指标不再被计算时要用 `--update --retire NAME` 显式退役；改名与转向（max↔min）一律拒绝 | |
| `../scripts/check-ui-entries.py` | 功能台账——入口不许悄悄消失；not-implemented 行必须写明原因 | `ui-entries.json` |
| `../scripts/check-protected-paths.py` | **强制门禁**：本 push 触碰保真承载文件（sensors/mujoco/runtime/control/bam/pickup/upstream/policies）即失败，除非该 push 里任一 commit 带真实理由的 `[protected-reviewed: <理由>]` 行（理由 ≥ 8 字符，占位符不算），理由会回显在日志里。正当核心修 bug 照做，但复核必须留痕 | 无 |

## 已知边界（不藏着）

- **源码级锚点证不了运行时可达性**：iOS 的 pad-send chip 带合法 id 却嵌在永不渲染的闭包里（FE-1）——tag 断言对死链永远绿。可达性归 UI 测试（B2/B3 批补），台账是地图不是证明。
- **值比较的解析边界**：`pick("…","…")` 字面量（含嵌套引号、插值与 `String(format:)` / `.format()` 包裹）都覆盖；不经 pick 组装的字符串不可见（脚本头注释有写）。
- **棘轮防倒退不修已坏**：基线就是今天的债，锁它只保证不再恶化；把数字降下去是 B2–B8 批次的事。

## 跑法

```bash
python3 scripts/check-copy-values.py .            # 等同组各脚本；--self-test 自检解析器
python3 scripts/check-ui-baseline.py . --update   # 仅当有意重定基线；单独提交并解释
```

CI：`contracts.yml`（push 全仓路径 + workflow_dispatch）+ ios.yml/android.yml 各挂同组步骤（UI 推送就地验，失败归因单端）。
