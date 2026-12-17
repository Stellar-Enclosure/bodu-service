# bodu-service · 帛度（统一会员中台与权益配额账本服务）

> **星垣 · 天市经营域（`tianshi`）**
> 星官出处：天市垣「帛度」二星（武仙座），*《晋书·天文志》*：“帛度二星，主度量，平货交易”。统一管理多业务线会员体系、会员套餐、动态权益字典、客户订阅与双池配额账本。

## 核心职责

`bodu-service` 采用 **Stellar-Enclosure COLA-Web 7 模块架构**（JDK 25 + Spring Boot 4）：

1. **统一会员中台数据模型**：
   - **会员体系（`bd_membership_scheme`）**：定义不同业务线/会员体系（产品订阅 `PRODUCT_SUBSCRIPTION`、接口计量 `API_METERING`、团队席位 `TEAM_SEAT`、积分权益卡 `VIP_CLUB`）及其主周期配额科目（`primary_quota_code`）。
   - **权益项字典（`bd_entitlement_definition`）**：按会员体系定义周期配额（`QUOTA`）、容量限额（`LIMIT`）、功能开关（`FEATURE`）、服务保障（`SERVICE`）等动态权益元数据（布尔、数值、枚举/文本及单位）。
   - **会员套餐（`bd_membership_plan`）**：支持个人（`INDIVIDUAL`）、教育认证（`ACADEMIC`）、团队席位（`TEAM`）、企业定制（`ENTERPRISE`）、VIP 权益卡（`VIP`）等多类型套餐及跨套餐权益矩阵批量原子更新。
   - **会员订阅（`bd_customer_subscription`）**、**双池配额钱包（`bd_quota_wallet`）** 与 **幂等流水账本（`bd_quota_ledger`）**。
2. **三平面 RESTful 接口**：
   - **C 端应用面**（`/api/v1/bodu/app/**`）：验证 `宗人（zongren）` C 端客户 Access JWT。
   - **运营管理面**（`/api/v1/bodu/admin/**`）：验证 `天权（tianquan）` 企业职员 JWT 与 RBAC3 DataScope。
   - **内部服务面**（`/api/v1/bodu/internal/**`）：验证天权 OAuth2 `client_credentials` M2M JWT。

## 本地验证

```bash
./mvnw -B -ntp clean verify
```
