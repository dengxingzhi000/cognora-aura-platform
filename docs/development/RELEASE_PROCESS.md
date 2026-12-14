# 发布与版本管理流程

> 唯一受支持的版本变更入口是 `scripts/release/cut-release.sh|ps1`；
> 唯一受支持的发布入口是 **v* tag**。手工改 pom 版本、手工写 CHANGELOG 都不受支持。

---

## 1. 版本规则

- SemVer，不带 `v` 前缀（`2.6.0`、`2.6.0-rc.1`）；tag 带 `v`（`v2.6.0`）。
- 所有 Maven 模块版本由 `versions-maven-plugin` 在全 reactor（bom + platform + scm + ecom + lms）
  一次性修改，任何模块不允许单独改版本。

## 2. 切版本（cut a release）

```bash
scripts/release/cut-release.sh 2.6.0          # 或 cut-release.ps1 2.6.0
```

脚本行为（见脚本头注释）：

1. `versions-maven-plugin` 全仓 bump 到目标版本；
2. `scripts/ci/check_release_version.py` 复核所有 `pom.xml` 都声明该版本；
3. commit → tag `v<version>` → push（含 tag）。

可选 `--skip-ci-check` 仅用于本地演练，CI 侧 gate 不会被绕过。

## 3. 发布流水线（tag 触发）

`.github/workflows/release-docker.yml`：

```
release-gate（三道门）
  1. tag 必须指向 master 上的提交
  2. 该提交的 CI（maven-build）必须是绿色
  3. 每个 pom.xml 的版本必须等于 tag（check_release_version.py --expected）
        │
        ▼
docker-build 矩阵：16 个可部署镜像，版本 tag
        │
        ▼
GitHub Release：Release Notes 由 PR 标签自动分类生成
```

- **Release Notes 自动生成**：`.github/release.yml` 定义分类（Breaking Changes 等），
  排除 `ignore-for-release / duplicate / invalid / question / wontfix` 标签与
  dependabot/renovate。仓库**不再**维护手写 `CHANGELOG.md`。
- PR 标签由 `.github/workflows/labeler.yml`（`pull_request` 触发）维护，
  新增标签必须先存在于仓库 Settings → Labels。

## 4. 日常 CI（push / PR）

`.github/workflows/maven-build.yml` 的 job 链：

```
build（按模块矩阵跑测试）
  ├─ coverage-gate（JaCoCo 70% 行 / 60% 分支）
  ├─ code-quality（SonarCloud 等）
  ├─ security-scan（CodeQL 等）
  └─ docker-build（PR 上验证可构建）
deploy-dev  →  deploy-prod（按分支/环境门控）
```

## 5. 常见错误

| 现象 | 原因 |
|---|---|
| release-gate: "CI not green" | tag 指向的提交在 master 上 CI 未通过，或 tag 不在 master |
| "Every pom must declare the tag version" | 有模块漏 bump（手工改 pom 的典型后果） |
| 镜像构建数不足 16 | 新服务没有加入 docker-build 矩阵 / 没有 `<skip>false</skip>` |
| Release Notes 缺分类 | PR 没打 label，或 label 不在 `.github/release.yml` 分类里 |
