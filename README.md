# iov-cloud-afs-asc
从零开始练手车联网云端售后服务中心

## 模块
- `afs-asc-api`：对外契约（枚举、VO、错误码 501000~501011、Feign `AscServiceNetworkService` 与 fallback）。
- `afs-asc-service`：服务实现（Spring Boot 入口 `AscApplication`、MPT/Mobile/Service 控制器、服务网络状态判定器、能力配置、Flyway `db_asc` 迁移）。

## 服务网络模块（AFS-ASC-REQ/DSN-CR-001）
- 数据库：`db_asc`（Flyway `V1.0.0__create_service_network_tables.sql` 创建 `tb_service_network`、`tb_service_network_capability`）。
- 管理后台：`/api/mpt/service-network/v1`（网关/MPT-UI 前缀 `/afs-asc/api/mpt/service-network/v1`），权限点 6 个。
- 移动端契约基线：`/api/mobile/service-network/v1`（仅 `effectiveVisible=true`，不可见/不存在/未知统一 `SERVICE_NETWORK_NOT_FOUND`）；完整查询筛选、分页与展示标签文案待与 UFR-09-002 对应 CR 对齐（未实现/未联调）。
- 移动端附近网点查询（AFS-ASC-REQ/DSN-CR-002）：`GET /api/mobile/service-network/v1/list` 可选 `lng`/`lat`/`radiusMeters`；无定位保持既有全量行为且 `distanceMeters=null`；带定位按 WGS84 椭球测距（`GeodeticCalculator` + `Ellipsoid.WGS84`，取整米 Long），仅返回 `effectiveVisible=true`、坐标合法可算且 `distanceMeters <= radiusMeters`（缺省 5000，100~50000）的网点，按 `distanceMeters ASC, dealershipCode ASC` 排序；坐标缺失/非法门店排除并 WARN；参数非法返回业务异常 `501011 SERVICE_NETWORK_INVALID_QUERY_PARAM`（HTTP 200 + ApiResponse code=501011，无 data）；ORG 上游不可用仍 `501005`；详情契约不变；无 DDL/新表。
- 内部 Feign：`/service/service-network`（单查 `/{dealershipCode}/status`、批量 `/status/batch`；fallback 返回 null，调用方必须安全处理）。
- 服务能力配置：由 Nacos 配置项 `asc.service-network.capabilities` 维护（元素 `{code,label,sort,enabled}`，支持动态刷新），不依赖外部数据字典服务、不建字典表。代码内置默认 10 项：`MAINTENANCE` 保养、`MECHANICAL_REPAIR` 机电维修、`SHEET_METAL` 钣金、`PAINT` 喷漆、`ACCIDENT_REPAIR` 事故车维修、`EV_HIGH_VOLTAGE` 三电/高压电维修、`ROADSIDE_ASSIST` 道路救援、`TIRE_SERVICE` 轮胎服务、`CAR_WASH` 洗车美容、`WARRANTY_CLAIM` 质保索赔。配置未提供（null）时使用默认清单，显式配置 `[]` 视为空清单；存在启用项时写入编码必须命中启用项（否则 `CAPABILITY_CODE_INVALID` 501010），无启用项时仅做结构校验；`enabled: false` 用于保留历史下架能力（不可写入，展示 label 仍可解析，缺项回退原 code 并告警）。`capabilities` 接口返回启用项并按 sort、code 升序。

## 构建与测试
```bash
# 单元测试（无需 MySQL；真实 MySQL 集成测试在未提供 it.mysql.password 时跳过）
mvn -o test

# 全量测试（含真实 MySQL + Flyway + Mapper + MockMvc 集成测试）
mvn -o test -Dit.mysql.password=<本机 MySQL root 密码>
```

## 未验证/待对齐项
- 真实 AFS-ASC → EDD-ORG 跨服务联调、EDD-MPT/MPT-UI 联调、EDD-SGW 路由配置、部署与灰度未执行（测试中 ORG 为 MockBean，不表述为真实跨服务 E2E）；Nacos 配置 `asc.service-network.capabilities` 需在环境落地（未配置时使用代码默认 10 项）。
- 移动端完整筛选/距离/分页/排序与展示标签最终文案待 UFR-09-002 对应 CR 对齐。
- 服务能力业务编码清单默认取评审建议的 10 项，后续由 Nacos 配置调整（含 `enabled: false` 下架历史能力），无需改代码发布。
