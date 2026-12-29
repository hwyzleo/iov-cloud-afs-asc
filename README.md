# iov-cloud-afs-asc
从零开始练手车联网云端售后服务中心

## 模块
- `afs-asc-api`：对外契约（枚举、VO、错误码 501000~501010、Feign `AscServiceNetworkService` 与 fallback）。
- `afs-asc-service`：服务实现（Spring Boot 入口 `AscApplication`、MPT/Mobile/Service 控制器、服务网络状态判定器、能力字典、Flyway `db_asc` 迁移）。

## 服务网络模块（AFS-ASC-REQ/DSN-CR-001）
- 数据库：`db_asc`（Flyway `V1.0.0__create_service_network_tables.sql` 创建 `tb_service_network`、`tb_service_network_capability`）。
- 管理后台：`/api/mpt/service-network/v1`（网关/MPT-UI 前缀 `/afs-asc/api/mpt/service-network/v1`），权限点 6 个。
- 移动端契约基线：`/api/mobile/service-network/v1`（仅 `effectiveVisible=true`，不可见/不存在/未知统一 `SERVICE_NETWORK_NOT_FOUND`）；完整查询筛选、距离、分页与展示标签文案待与 UFR-09-002 对应 CR 对齐（未实现/未联调）。
- 内部 Feign：`/service/service-network`（单查 `/{dealershipCode}/status`、批量 `/status/batch`；fallback 返回 null，调用方必须安全处理）。
- 服务能力字典：EDD-DICT 字典 code `afs_service_capability`（可配置）；未配置/为空/故障时 `capabilities` 返回 `[]`，写入仅做结构校验；已配置时编码必须命中启用项。

## 构建与测试
```bash
# 单元测试（无需 MySQL；真实 MySQL 集成测试在未提供 it.mysql.password 时跳过）
mvn -o test

# 全量测试（含真实 MySQL + Flyway + Mapper + MockMvc 集成测试）
mvn -o test -Dit.mysql.password=<本机 MySQL root 密码>
```

## 未验证/待对齐项
- 真实 AFS-ASC → EDD-ORG / EDD-DICT 跨服务联调、EDD-MPT/MPT-UI 联调、EDD-SGW 路由配置、部署与灰度未执行（测试中 ORG/DICT 为 MockBean，不表述为真实跨服务 E2E）。
- 移动端完整筛选/距离/分页/排序与展示标签最终文案待 UFR-09-002 对应 CR 对齐。
- 服务能力业务编码清单由产品联调前提供；当前按字典驱动 + 结构校验，不硬编码枚举。
