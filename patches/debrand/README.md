# debrand/ — 去品牌补丁集

把 LineageOS/第三方 ROM 的命名痕迹从构建产物里去掉（包名、权限、服务、HAL、广播、SELinux 类型、资源）。

## 用法

```bash
# 在一棵干净的 repo sync 上应用（幂等，已应用的会跳过）
bash apply-patches.sh debrand

# 回退（本地想用回 lineage 原名调试时）
bash apply-patches.sh debrand-revert
```

## 注意

- `packages_apps_ParanoidSense` 的补丁带 **二进制**（`lib/vendorImplPrebuilt.jar` 的常量池被重写过），
  必须用 `git diff --binary` 导出，否则 apply 会失败。
- 改名前请确认对应仓的 `git status` 是干净的，回退时按补丁逆序应用。
- 与 `upstream/` 分开：`upstream/` 放功能性改动（MiuiCamera、telephony、pixel_gms 等），
  与本开关无关。
