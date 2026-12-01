# _archive · 桌面版时代的遗物（2026-11-23 建立，2026-12-01 补归档）

产品只有 iOS 与 Android 两端（README「产品只有 iOS 和 Android 两端」）。
M1 阶段曾用 Windows 桌面跑通完整策略回路（Python + MuJoCo + ONNX 逐 tick
对比官方 duck-sim），桌面 sim harness 的代码已随桌面版移除；这里归档的是
它的报告、本机构建产物，以及 2026-12-01 从工作树移走的最后一批桌面时代
脚本与资产——仅作历史留痕，不再维护、不再运行。

| 目录 | 内容 |
|---|---|
| `desktop-m1/` | M1 桌面验证报告、MUJOCO_LOG.TXT |
| `desktop-m1/scripts/` | 桌面 MuJoCo 试验脚本（jaw_*、GLSL 着色器、traces/ 轨迹 CSV）——本机留痕，不入库 |
| `desktop-m1/archive/reference-render.py` | MuJoCo 离线参考渲染脚本（原 `scripts/reference-render.py`，不在 CI） |
| `desktop-m1/archive/audit_fp/` | MuJoCo / STL / XML 桌面资产审计资料 139 件、约 69 MB（原 `work/audit_fp/`） |
| `desktop-m1/archive/verify_odom_roller/` | MuJoCo 里程计与滚筒验证脚本、CSV 6 件（原 `work/verify_odom_roller/`） |
| `builds/` | 桌面版时代的构建残留：mujoco-3.10 源码与 cmake 构建、桌面 sim 的 Rust target 目录（target-mj-r2/3/4）、参考渲染、杂项试验 |

`builds/` 与 `desktop-m1/scripts/` 是二进制/草稿，已加入 .gitignore——本机留痕，不入库；
`desktop-m1/M1_REPORT.md` 与 `desktop-m1/archive/` 全部入库（2026-12-01 的 146 个文件
由 git 识别为纯重命名，内容零改动）。

## 仍然在用、没有归档的（两端共用，勿删）

- `work/mingw-binutils/`、`work/ort-win/`、`work/shim/`、`work/mujoco-lib/`、`work/.venv/` —
  **Rust 核心本机测试**所需（`cargo test` 在 Windows 上链接 MuJoCo/ORT；见记忆
  local-core-test-loop）。
- `work/macho-tool/`、`work/measure_frame.py`、`work/measure_region.py`、`work/ci-shot-1/` —
  移动端（iOS/Android）产物检视与截图测量工具，不属于桌面产品代码。

## 本机软件（2026-11-23 已按老板确认卸载）

全局 pip 的 mujoco/mujoco-studio/glfw 桌面栈与全局 rustup（MSVC）已删除；
`work/.venv` 保留——它是核心测试回路（`build.rs` 头文件兜底 + 运行时 mujoco.dll）
的 MuJoCo 3.10 来源。渲染脚本已随本次归档，`.venv` 不再承担渲染后端角色。
详见 REPORT.md 四之三十七与四之六十一。
