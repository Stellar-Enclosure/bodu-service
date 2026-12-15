# bodu-service · 帛度（会员订阅与权益配额账本中心）

> **星垣 · 天市经营域（`tianshi`）**
> 星官出处：天市垣「帛度」二星（武仙座），*《晋书·天文志》*：“帛度二星，主度量，平货交易”。掌管 C 端产品的会员等级阶梯、功能开关权益与算力/存储配额计量账本。

## 核心职责

`bodu-service` 为 `Smart Reader` 等 C 端产品提供精细化会员订阅与额度核算底座，采用 **Stellar-Enclosure COLA-Web 7 模块架构**（JDK 25 + Spring Boot 4）：

1. **四层会员与配额模型**：
   - **会员套餐（`bd_plan` & `bd_plan_entitlement`）**：定义 `FREE`（免费版）、`PRO`（专业版）、`SCHOLAR`（高校教育版）等套餐的功能开关（如深度综述模型、云同步）与数值上限（如 `max_online_devices`、跨文献问答单次篇数 `cross_paper_qa_max_docs`、月度 AI 积分 `ai_credits_monthly`）。
   - **会员订阅（`bd_subscription`）**：管理客户生效订阅周期，支持购买、兑换码、营销活动、后台发放等多来源时长自动顺延叠加。
   - **双池配额钱包（`bd_quota_wallet`）**：严格区分 **周期重置额度（`periodic_balance`）** 与 **永久加油包/奖励额度（`permanent_balance`）**；扣减时优先消耗周期额度，不足时自动扣减永久额度。
   - **幂等额度账本（`bd_quota_ledger`）**：所有额度发放、AI 问答预扣/核销与退回均以幂等键（`idempotency_key`）落库留痕，并同步刷新 Redis 权益快照缓存 `stellar:bd:ent:{tid}:{cid}`。
2. **三平面 RESTful 接口**：
   - **C 端应用面**（`/api/v1/bodu/app/**`）：验证 `宗人（zongren）` 签发的 C 端客户 Access JWT，提供套餐查询、个人当前会员权益与实时额度查询、幂等额度核扣接口。
   - **运营管理面**（`/api/v1/bodu/admin/**`）：验证 `天权（tianquan）` 企业职员 JWT，供星垣 Portal 工作台管理会员套餐、查看客户订阅、手工补发会员或 AI 额度及审计账本流水。
   - **内部服务面**（`/api/v1/bodu/internal/**`）：验证天权 OAuth2 `client_credentials` M2M JWT，供 `列肆（liesi）` 发放营销奖励以及网关/业务服务核扣配额。

## 本地验证

```bash
./mvnw -B -ntp clean verify
```
