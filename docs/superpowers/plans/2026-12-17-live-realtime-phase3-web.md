# 直播间实时互动 Phase 3：前端接入、联调与压测 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在 `cognora-aura-web` 实现直播 WebSocket 客户端（一次性票据换连接、指数退避重连、HTTP `afterId` 补洞、25s 心跳、3 次失败降级轮询、乐观 UI + `clientMsgId` 对账），接入买家直播间 `shop-live-room.tsx`；补齐 Vitest/Playwright；准备压测脚本、联调冒烟脚本与容量报告模板，并在本地完成前后端联调冒烟。

**Architecture:** 前端在 `features/ecommerce/lib/live-socket.ts` 放纯函数（帧解析/编码、URL 解析、退避、消息合并），`live-chat-state.ts` 放纯 reducer（历史/WS 合并去重、乐观消息、确认/失败/回退），`features/ecommerce/hooks/use-live-room-socket.ts` 管连接状态机与降级轮询；`shop-live-room.tsx` 只负责渲染与 HTTP 兜底（发送失败/超时回退 `POST /messages`、点赞/详情/榜单仍走 HTTP）。压测/冒烟脚本放在本仓库 `scripts/perf/live-realtime/`，文档放 `docs/operations/LIVE_REALTIME_LOAD_TEST.md`。

**Tech Stack:** Next.js 16.4 App Router、React 19、TypeScript 7（`npm run typecheck`）、TanStack Query v5、axios 客户端（`src/lib/api/client.ts`，自动带 JWT/租户）、Vitest + Testing Library、Playwright 1.64（`page.routeWebSocket`）、Node 22 冒烟脚本、k6（`k6/ws`）压测脚本。

**Spec:** `docs/superpowers/specs/2026-12-16-live-realtime-design.md` §8、§12、§16、§18

**Prerequisite:** Phase 1（`ecom-live`）与 Phase 2（`ecom-live-realtime` + 网关路由/安全 + 部署）已完成并可本地启动；`POST /ecom-live/api/v1/live/rooms/{id}/ws-ticket` 返回 `{ticket, expiresIn, wsPath}`；WS 协议为 `{type, data}` 信封（见 spec §8.3）。

## Global Constraints

- 前端仓库 `cognora-aura-web` **不存在于本仓库的 git index**。本机已有未跟踪副本在 `D:\ProgramProject\cognora-aura-platform\cognora-aura-web`（当前分支 `feat/supplier-shadcn`），但 **直播页面与 `liveApi` 只在远端分支 `origin/feat/shop-shadcn` 上，`origin/main` 没有**。Phase 3 一律基于 `origin/feat/shop-shadcn` 新建分支，不要改 `feat/supplier-shadcn` 或 `main`。
- 目标工作目录优先使用用户指定的 `D:\ProgramProject\cognora-aura-web`：若不存在，用已有副本 `git worktree add D:\ProgramProject\cognora-aura-web -b feat/live-realtime-web origin/feat/shop-shadcn` 创建（或 `git clone` 后 `git switch -c feat/live-realtime-web origin/feat/shop-shadcn`），并在其中 `npm install`。
- 所有 JS/TS 代码遵循仓库现有风格：双引号、无分号缺失（照抄文件现状）、`@/` 路径别名、中文 UI 文案；不新增运行时依赖（WebSocket 用浏览器原生，测试用内置 `vi`/`@testing-library/react`，e2e 用 `@playwright/test` 自带 `page.routeWebSocket`）；不要新增 Ant Design 页面。
- 协议信封：客户端发 `{"type":"chat","data":{"content":"...","clientMsgId":"..."}}`、`{"type":"ping","data":{"clientTime":"..."}}`；服务端帧 `type` ∈ `ready|message|viewer-count|like|room-status|product-pin|pong|error`，`data` 为 spec §8.3 字段。关闭码：`4401` 票据无效/过期/已用、`4403` 房间/Origin 不允许、`4404` 房间已结束、`4429` 限流/超限、`1013` 过载/慢客户端。`message` 帧的 `data.id` 是 `live_message.id`（字符串，18 位雪花 ID，**不要 `Number()` 转换**）。
- 前端默认走同源相对路径调用网关（`apiClient.baseURL` 来自 `NEXT_PUBLIC_API_BASE_URL`，空串时走 Next rewrite）；WebSocket 地址解析优先级：`NEXT_PUBLIC_LIVE_WS_BASE` > 由 `NEXT_PUBLIC_API_BASE_URL` 把 `http(s)` 换成 `ws(s)` > `window.location` 的 `ws(s)://host`。本地开发在 Web 仓库 `.env.example` 注明 `NEXT_PUBLIC_LIVE_WS_BASE=ws://localhost:8761`（直连网关 `/ecom-live-realtime/**`，不依赖 Next dev server 代理 WebSocket 升级）。
- 测试命令在 `cognora-aura-web` 目录运行：`npm test -- src/...`、`npm run typecheck`、`npm run lint`、`npx playwright test e2e/shop-live-realtime.spec.ts`（e2e 首次需 `npx playwright install chromium`）。
- 每个 Task 结束在 Web 仓库提交（`feat(live-realtime-web): ...` / `test(live-realtime-web): ...`）；压测脚本/文档在本仓库提交（`feat(live-realtime): ...`）。

## Review Focus

- **一次性票据**：每次建连（含重连）都必须重新调用 `wsTicket` 取新票；不得缓存或复用旧 ticket。连接 URL 中不得出现 JWT。
- **补洞不丢消息、不重复**：连接前先拉最近 50 条历史；重连时先 `GET /messages?afterId=<lastMessageId>` 补齐再建连；所有来源（历史/WS/回退 HTTP 响应）统一走 `mergeMessages` 按 `id` 去重并保持升序，最多保留 200 条。
- **降级**：连续失败 3 次（初连失败计第 1 次）或开关关闭时切轮询（3s `afterId` 增量拉取），UI 显示「实时连接已降级」；`4404`/收到 `room-status ENDED` 属于正常结束，**不重连**、不显示降级。
- **乐观 UI**：`sendChat` 立即插入 pending 并生成 `clientMsgId`；收到带同一 `clientMsgId` 的 `message` 帧后移除 pending 并以服务端消息为准；`error` 帧（带 `clientMsgId`）或 10s 超时则移除 pending、提示错误并回退 HTTP `POST /messages`（超时场景），HTTP 成功/失败通过 `confirmFallback`/`failChat` 收尾。
- **心跳**：`ready` 后每 25s 发 `ping`；60s 未收到任何服务端帧（含 `pong`）视为断线并进入重连计数。
- **不变的东西**：管理端 5 个薄壳页不改；点赞继续 `POST /like`，WS `like` 只更新总数；打赏支付轮询与榜单刷新逻辑保持不变；轮询降级模式下 `POST /view` 仍被调用。

---

### Task 1: 建立 Web 仓库工作分支与环境配置

**Files:**
- Working repo: `D:\ProgramProject\cognora-aura-web`（从 `origin/feat/shop-shadcn` 创建 `feat/live-realtime-web`）
- Modify: `.env.example`

**Interfaces:**
- `.env.example` 追加：
  ```dotenv
  # Live realtime websocket (Phase 3). Leave the switch on by default; set to false to
  # force the legacy polling fallback. WS base points directly at the gateway in dev
  # (Next rewrites do not reliably proxy WebSocket upgrades).
  NEXT_PUBLIC_LIVE_REALTIME=true
  NEXT_PUBLIC_LIVE_WS_BASE=ws://localhost:8761
  API_LIVE_TARGET=http://localhost:8309
  ```

- [ ] **Step 1: 准备工作分支与依赖**

```powershell
$src = "D:\ProgramProject\cognora-aura-platform\cognora-aura-web"
$web = "D:\ProgramProject\cognora-aura-web"
if (-not (Test-Path $web)) {
  git -C $src fetch origin --prune
  git -C $src worktree add $web -b feat/live-realtime-web origin/feat/shop-shadcn
  Push-Location $web; npm install; Pop-Location
}
git -C $web status --short
git -C $web log --oneline -1
```
Expected: `feat/live-realtime-web` 基于 `origin/feat/shop-shadcn`（其上有 `src/features/shop/components/shop-live-room.tsx`、`src/lib/api/services/ecommerce.ts` 的 `liveApi`）。若 `$web` 已存在但 `src/features/shop/components/shop-live-room.tsx` 缺失，先 `git -C $web switch -c feat/live-realtime-web origin/feat/shop-shadcn` 或重新建 worktree。

- [ ] **Step 2: 修改 `.env.example`**（写文件）

- [ ] **Step 3: Commit**

```powershell
git -C $web add .env.example
git -C $web commit -m "chore(live-realtime-web): document live websocket environment variables"
```

---

### Task 2: 补充 WS 票据契约与 `liveApi.rooms.wsTicket`

**Files:**
- Modify: `src/lib/api/contracts/ecommerce.ts`
- Modify: `src/lib/api/services/ecommerce.ts`
- Modify: `src/lib/api/services/ecommerce.live.test.ts`

**Interfaces:**
- `src/lib/api/contracts/ecommerce.ts`：
  ```ts
  /** 一次性 WS 票据响应：60 秒有效，只可消费一次 */
  export interface LiveWsTicket {
    ticket: string;
    expiresIn?: number;
    wsPath?: string;
  }
  ```
  `LiveMessage` 追加可选字段 `clientMsgId?: string;`（仅 WS 上行转发的弹幕事件回显）。
- `src/lib/api/services/ecommerce.ts`：`liveApi.rooms` 新增方法（在 `like` 之后）：
  ```ts
  wsTicket: (roomId: string) =>
    post<LiveWsTicket>(`${LIVE_BASE}/rooms/${roomId}/ws-ticket`),
  ```
  并在文件顶部 `import type { ... } from "../contracts/ecommerce";` 的 `Live*` 类型清单中加入 `LiveWsTicket`（注意文件有两个 import 块，`Live*` 在第二个块）。
- `liveApi.messages.list(roomId, { afterId, limit })` 已存在（`get<LiveMessage[]>(`${LIVE_BASE}/rooms/${roomId}/messages`, params)`），不需改动。

- [ ] **Step 1: 写失败测试**

在 `src/lib/api/services/ecommerce.live.test.ts` 追加：
```ts
it("requests a one-time websocket ticket for the room", () => {
  liveApi.rooms.wsTicket("930000000000000301");

  expect(h.post).toHaveBeenCalledWith(
    "/ecom-live/api/v1/live/rooms/930000000000000301/ws-ticket",
    undefined
  );
});
```

- [ ] **Step 2: 运行测试确认失败**

Run: `npm test -- src/lib/api/services/ecommerce.live.test.ts`
Expected: FAIL（`liveApi.rooms.wsTicket` 不存在）。

- [ ] **Step 3: 实现**

按 Interfaces 修改契约与 service。

- [ ] **Step 4: 运行测试确认通过**

Run: `npm test -- src/lib/api/services/ecommerce.live.test.ts`
Expected: PASS。

- [ ] **Step 5: Commit**

```powershell
git -C $web add src/lib/api/contracts/ecommerce.ts src/lib/api/services/ecommerce.ts src/lib/api/services/ecommerce.live.test.ts
git -C $web commit -m "feat(live-realtime-web): add websocket ticket contract and live api call"
```

---

### Task 3: 纯函数协议库与聊天状态 reducer

**Files:**
- Create: `src/features/ecommerce/lib/live-socket.ts`
- Create: `src/features/ecommerce/lib/live-chat-state.ts`
- Test: `src/features/ecommerce/lib/live-socket.test.ts`
- Test: `src/features/ecommerce/lib/live-chat-state.test.ts`

**Interfaces:**
- `src/features/ecommerce/lib/live-socket.ts`：
  ```ts
  import type { LiveMessage } from "@/lib/api/contracts/ecommerce";

  export interface ReadyData {
    roomId?: string;
    online?: number;
    serverTime?: string;
    instanceId?: string;
    sampleEvery?: number;
  }
  export type LiveServerFrame =
    | { type: "ready"; data: ReadyData }
    | { type: "message"; data: LiveMessage }
    | { type: "viewer-count"; data: { online: number; peak?: number } }
    | { type: "like"; data: { total: number } }
    | { type: "room-status"; data: { status: string; startedAt?: string; endedAt?: string } }
    | { type: "product-pin"; data: { linkId?: string; productId?: string; pinned?: boolean } }
    | { type: "pong"; data: { serverTime?: string } }
    | { type: "error"; data: { code: string; message: string; clientMsgId?: string } };

  export type LiveClientFrame =
    | { type: "chat"; data: { content: string; clientMsgId: string } }
    | { type: "ping"; data: { clientTime?: string } };

  const SERVER_FRAME_TYPES = new Set([
    "ready", "message", "viewer-count", "like", "room-status", "product-pin", "pong", "error",
  ]);

  export function parseLiveServerFrame(raw: string): LiveServerFrame | null;
  // JSON.parse 容错；非对象 / type 不在集合 / data 不是对象 → null；
  // message 帧要求 data.id 存在（字符串或数字都转为 string 处理，其余字段原样）。
  export function encodeLiveClientFrame(frame: LiveClientFrame): string;
  export function resolveLiveWsBase(options?: {
    wsBase?: string;
    apiBaseUrl?: string;
    location?: { protocol: string; host: string };
  }): string;
  // 未传 options 时读取 process.env.NEXT_PUBLIC_LIVE_WS_BASE / NEXT_PUBLIC_API_BASE_URL 与 window.location；
  // wsBase 非空 → 去尾部斜杠返回；
  // apiBaseUrl 非空 → apiBaseUrl.trim().replace(/^http/i, "ws").replace(/\/+$/, "")；
  // 否则 `${location.protocol === "https:" ? "wss" : "ws"}://${location.host}`。
  export function buildLiveSocketUrl(base: string, ticket: string, roomId: string, wsPath?: string): string;
  // root = base 去尾斜杠；path = wsPath 以 "/" 开头时用 wsPath，否则 `/ecom-live-realtime/ws?roomId=${encodeURIComponent(roomId)}`；
  // path 已含 "?" 用 "&" 否则 "?" 追加 `ticket=${encodeURIComponent(ticket)}`；返回 root + path。
  export function isLiveRealtimeEnabled(value?: string): boolean;
  // value 缺省取 process.env.NEXT_PUBLIC_LIVE_REALTIME；仅 "false"/"0"（忽略大小写/空白）为 false，其余为 true。
  export function computeReconnectDelay(
    attempt: number,
    options?: { baseMs?: number; maxMs?: number; jitter?: number; random?: () => number }
  ): number;
  // baseMs=1000、maxMs=30000、jitter=0.2、random=Math.random；exp = min(maxMs, baseMs * 2 ** attempt)；
  // delay = round(exp * (1 - jitter + random() * jitter * 2))；clamp 到 [0, maxMs]。
  export function compareMessageIds(a: string, b: string): number;
  // 两者都为纯数字串 → BigInt 比较；否则 localeCompare。
  export function mergeMessages(existing: LiveMessage[], incoming: LiveMessage[], max?: number): LiveMessage[];
  // max 默认 200；按 String(id) 去重（incoming 覆盖同 id 旧值），按 compareMessageIds 升序，取最后 max 条。
  export function maxMessageId(messages: LiveMessage[]): string | null;
  ```
- `src/features/ecommerce/lib/live-chat-state.ts`：
  ```ts
  import type { LiveMessage } from "@/lib/api/contracts/ecommerce";
  import { maxMessageId, mergeMessages } from "./live-socket";

  export interface PendingChat {
    clientMsgId: string;
    content: string;
    createdAt: string;
  }
  export interface LiveChatState {
    messages: LiveMessage[];
    pending: PendingChat[];
    lastMessageId: string | null;
  }
  export type LiveChatAction =
    | { type: "merge"; messages: LiveMessage[] }
    | { type: "optimistic"; item: PendingChat }
    | { type: "confirm"; message: LiveMessage }
    | { type: "ack"; clientMsgId: string; message: LiveMessage }
    | { type: "send-failed"; clientMsgId: string };

  export const initialLiveChatState: LiveChatState = { messages: [], pending: [], lastMessageId: null };
  export function liveChatReducer(state: LiveChatState, action: LiveChatAction): LiveChatState;
  // merge：messages=mergeMessages(state.messages, action.messages)；lastMessageId=较大者(state.lastMessageId, maxMessageId(action.messages))
  // optimistic：pending 按 clientMsgId 去重后追加 item
  // confirm：若 action.message.clientMsgId 存在则从 pending 移除同 id；messages=mergeMessages(state.messages, [action.message])；更新 lastMessageId
  // ack：从 pending 移除 action.clientMsgId；messages=mergeMessages(state.messages, [action.message])；更新 lastMessageId
  // send-failed：从 pending 移除 action.clientMsgId
  ```
- 组件/页面层使用：`isLiveRealtimeEnabled()`（页面判断开关）、`resolveLiveWsBase()` + `buildLiveSocketUrl(...)`（hook 建 URL）。

- [ ] **Step 1: 写失败测试**

`live-socket.test.ts`（至少覆盖）：
```ts
import { describe, expect, it } from "vitest";
import {
  buildLiveSocketUrl, compareMessageIds, computeReconnectDelay, encodeLiveClientFrame,
  isLiveRealtimeEnabled, maxMessageId, mergeMessages, parseLiveServerFrame, resolveLiveWsBase,
} from "./live-socket";

describe("live-socket", () => {
  it("resolves ws base from explicit override, api base, then location", () => {
    expect(resolveLiveWsBase({ wsBase: "ws://localhost:8761/", apiBaseUrl: "https://gw.example" })).toBe("ws://localhost:8761");
    expect(resolveLiveWsBase({ apiBaseUrl: "https://gw.example/", location: { protocol: "https:", host: "x" } })).toBe("wss://gw.example");
    expect(resolveLiveWsBase({ apiBaseUrl: "", location: { protocol: "http:", host: "localhost:3000" } })).toBe("ws://localhost:3000");
  });
  it("builds one-shot ticket url from server wsPath or default path", () => {
    expect(buildLiveSocketUrl("ws://localhost:8761", "abc+/=", "9", "/ecom-live-realtime/ws?roomId=9"))
      .toBe("ws://localhost:8761/ecom-live-realtime/ws?roomId=9&ticket=abc%2B%2F%3D");
    expect(buildLiveSocketUrl("ws://localhost:3000/", "t1", "9"))
      .toBe("ws://localhost:3000/ecom-live-realtime/ws?roomId=9&ticket=t1");
  });
  it("parses the {type,data} envelope and rejects garbage", () => {
    const msg = parseLiveServerFrame('{"type":"message","data":{"id":"123","content":"hi","type":"CHAT"}}');
    expect(msg?.type).toBe("message");
    expect(parseLiveServerFrame('{"type":"ready","data":{"online":3,"sampleEvery":10}}')?.type).toBe("ready");
    expect(parseLiveServerFrame("not json")).toBeNull();
    expect(parseLiveServerFrame('{"type":"unknown","data":{}}')).toBeNull();
    expect(parseLiveServerFrame('{"type":"message","data":{}}')).toBeNull(); // 缺 id
  });
  it("encodes client frames in the envelope", () => {
    expect(encodeLiveClientFrame({ type: "chat", data: { content: "hi", clientMsgId: "m1" } }))
      .toBe('{"type":"chat","data":{"content":"hi","clientMsgId":"m1"}}');
    const ping = JSON.parse(encodeLiveClientFrame({ type: "ping", data: { clientTime: "2026-01-01T00:00:00.000Z" } }));
    expect(ping.type).toBe("ping");
  });
  it("computes exponential backoff with jitter and caps at 30s", () => {
    const opts = { random: () => 0.5 };
    expect(computeReconnectDelay(0, opts)).toBe(1000);
    expect(computeReconnectDelay(1, opts)).toBe(2000);
    expect(computeReconnectDelay(2, opts)).toBe(4000);
    expect(computeReconnectDelay(10, opts)).toBe(30000);
    expect(computeReconnectDelay(0, { random: () => 0 })).toBe(800);
    expect(computeReconnectDelay(0, { random: () => 1 })).toBe(1200);
  });
  it("reads the realtime switch (default on)", () => {
    expect(isLiveRealtimeEnabled(undefined)).toBe(true);
    expect(isLiveRealtimeEnabled("true")).toBe(true);
    expect(isLiveRealtimeEnabled("false")).toBe(false);
    expect(isLiveRealtimeEnabled(" 0 ")).toBe(false);
  });
  it("dedupes, sorts by numeric snowflake id and caps at 200", () => {
    const a = { id: "930000000000000002", content: "b" };
    const b = { id: "930000000000000001", content: "a" };
    const merged = mergeMessages([a], [b, { ...a, content: "b2" }]);
    expect(merged.map((m) => m.id)).toEqual([b.id, a.id]);
    expect(merged[1].content).toBe("b2");
    expect(compareMessageIds(b.id, a.id)).toBeLessThan(0);
    expect(mergeMessages([], Array.from({ length: 205 }, (_, i) => ({ id: String(1000 + i) })))).toHaveLength(200);
    expect(maxMessageId(merged)).toBe(a.id);
  });
});
```

`live-chat-state.test.ts`（至少覆盖）：
```ts
import { describe, expect, it } from "vitest";
import { initialLiveChatState, liveChatReducer } from "./live-chat-state";

describe("liveChatReducer", () => {
  it("merges history and ws frames with dedupe and cursor", () => {
    let s = liveChatReducer(initialLiveChatState, { type: "merge", messages: [{ id: "1", content: "old" }] });
    s = liveChatReducer(s, { type: "confirm", message: { id: "2", content: "new", clientMsgId: "c1" } });
    s = liveChatReducer(s, { type: "confirm", message: { id: "2", content: "new", clientMsgId: "c1" } });
    expect(s.messages.map((m) => m.id)).toEqual(["1", "2"]);
    expect(s.lastMessageId).toBe("2");
  });
  it("reconciles optimistic pending by clientMsgId on confirm and error", () => {
    let s = liveChatReducer(initialLiveChatState, {
      type: "optimistic", item: { clientMsgId: "c1", content: "hi", createdAt: "2026-01-01T00:00:00Z" },
    });
    expect(s.pending).toHaveLength(1);
    s = liveChatReducer(s, { type: "confirm", message: { id: "9", content: "hi", clientMsgId: "c1" } });
    expect(s.pending).toHaveLength(0);
    expect(s.messages).toHaveLength(1);
    s = liveChatReducer(s, { type: "optimistic", item: { clientMsgId: "c2", content: "bad", createdAt: "x" } });
    s = liveChatReducer(s, { type: "send-failed", clientMsgId: "c2" });
    expect(s.pending).toHaveLength(0);
  });
  it("acks an http fallback response for a timed-out optimistic message", () => {
    let s = liveChatReducer(initialLiveChatState, { type: "optimistic", item: { clientMsgId: "c3", content: "x", createdAt: "t" } });
    s = liveChatReducer(s, { type: "ack", clientMsgId: "c3", message: { id: "10", content: "x" } });
    expect(s.pending).toHaveLength(0);
    expect(s.messages.map((m) => m.id)).toEqual(["10"]);
  });
});
```

- [ ] **Step 2: 运行测试确认失败**

Run: `npm test -- src/features/ecommerce/lib/live-socket.test.ts src/features/ecommerce/lib/live-chat-state.test.ts`
Expected: 模块不存在/编译失败。

- [ ] **Step 3: 实现**

按 Interfaces 实现两个模块（注意 `parseLiveServerFrame` 对 `message` 帧把 `data.id` 强制转字符串；`mergeMessages` 按 `String(item.id)` 建 Map）。

- [ ] **Step 4: 运行测试确认通过**

Run: `npm test -- src/features/ecommerce/lib/live-socket.test.ts src/features/ecommerce/lib/live-chat-state.test.ts`
Expected: PASS。

- [ ] **Step 5: Commit**

```powershell
git -C $web add src/features/ecommerce/lib/live-socket.ts src/features/ecommerce/lib/live-chat-state.ts src/features/ecommerce/lib/live-socket.test.ts src/features/ecommerce/lib/live-chat-state.test.ts
git -C $web commit -m "feat(live-realtime-web): add socket protocol helpers and chat state reducer"
```

---

### Task 4: `useLiveRoomSocket` 连接状态机（重连/补洞/心跳/降级/乐观发送）

**Files:**
- Create: `src/features/ecommerce/hooks/use-live-room-socket.ts`
- Test: `src/features/ecommerce/hooks/use-live-room-socket.test.ts`

**Interfaces:**
```ts
import type { LiveMessage, LiveWsTicket } from "@/lib/api/contracts/ecommerce";

export type LiveSocketStatus = "idle" | "connecting" | "connected" | "degraded" | "closed";

export interface UseLiveRoomSocketOptions {
  roomId: string;
  /** false 时直接进入降级轮询（例如房间未开播、或调用方决定不走实时） */
  enabled?: boolean;
  /** 默认 liveApi.messages.list(roomId, { afterId, limit: 50 }) */
  fetchLatest?: (afterId?: string) => Promise<LiveMessage[]>;
  /** 默认 liveApi.rooms.wsTicket(roomId) */
  requestTicket?: () => Promise<LiveWsTicket>;
  onViewerCount?: (online: number, peak?: number) => void;
  onLike?: (total: number) => void;
  onRoomStatus?: (status: string, startedAt?: string, endedAt?: string) => void;
  onProductPin?: (productId?: string, pinned?: boolean) => void;
  onChatError?: (code: string, message: string, clientMsgId: string) => void;
  onChatTimeout?: (content: string, clientMsgId: string) => void;
  onDegraded?: () => void;
  pingIntervalMs?: number;   // 25000
  pongTimeoutMs?: number;    // 60000
  pollIntervalMs?: number;   // 3000
  chatTimeoutMs?: number;    // 10000
  maxFailures?: number;      // 3
  /** 可注入假 WebSocket 供单测，默认 window.WebSocket */
  WebSocketImpl?: typeof WebSocket;
}

export interface UseLiveRoomSocketResult {
  status: LiveSocketStatus;
  messages: LiveMessage[];
  pending: PendingChat[];
  sampleEvery: number;
  online: number | null;
  /** WS 未连上或 send 抛错返回 false（调用方回退 HTTP POST） */
  sendChat: (content: string) => boolean;
  /** HTTP 兜底取到的历史/消息并入状态（更新 cursor、去重） */
  mergeHistory: (messages: LiveMessage[]) => void;
  /** HTTP 回退发送成功后收尾超时的乐观消息 */
  confirmFallback: (clientMsgId: string, message: LiveMessage) => void;
  /** HTTP 回退发送失败后移除乐观消息 */
  failChat: (clientMsgId: string) => void;
}

export function useLiveRoomSocket(options: UseLiveRoomSocketOptions): UseLiveRoomSocketResult;
```

**行为细则（实现必须满足）：**
1. **初始/开关关闭**：`enabled === false` → `status = "degraded"`（若本 hook 是因未开播而不启用，调用方自行决定是否展示降级标记），立即拉一次 `fetchLatest(lastMessageIdRef.current)` 并按 `pollIntervalMs` 轮询；把拉到的批次 `dispatch({type:"merge"})` 并更新 `lastMessageIdRef`。
2. **启用建连**：
   - 先 `fetchLatest(undefined)` 种入最近 50 条历史（失败不阻断连接，`catch(() => [])`），再 `requestTicket()`（失败计入一次失败并走重试/降级）。
   - `resolveLiveWsBase()` + `buildLiveSocketUrl(base, ticket.ticket, roomId, ticket.wsPath)` 生成 URL；用 `new WebSocketImpl(url)` 建连。
   - 每次建连（含重连）必须重新 `requestTicket()`；`requestTicket` 抛错也按一次连接失败处理。
   - `onopen`：启动 25s `ping` 定时器（`{"type":"ping","data":{"clientTime": ISO}}`），状态保持 `connecting` 直到收到 `ready`。
   - `onmessage`：更新 `lastServerFrameAt`；`parseLiveServerFrame` 返回 null 忽略；`ready` → `status = "connected"`、`attemptRef = 0`、记录 `sampleEvery`（`data.sampleEvery ?? 1`）与 `online` 并回调 `onViewerCount(online)`；`message` → `dispatch({type:"confirm", message})`、若带 `clientMsgId` 清理对应 pending 超时定时器、更新 `lastMessageIdRef`；`viewer-count` → 回调 `onViewerCount(online, peak)`；`like` → `onLike(total)`；`room-status` → `onRoomStatus(status, startedAt, endedAt)`，若 `status === "ENDED"` 则置 `intentionalClose = true`、`status = "closed"`、关闭 socket（不重连、不进降级）；`product-pin` → `onProductPin(productId, pinned)`；`error` → 若 `data.clientMsgId`：清理超时定时器、`dispatch({type:"send-failed"})`、`onChatError(code, message, clientMsgId)`。
   - 心跳超时：ping 定时器每次触发时若 `Date.now() - lastServerFrameAt >= pongTimeoutMs` 则视为断线（关闭当前 socket 并触发一次失败处理，确保只计一次）。
3. **重连与补洞**：
   - `onclose`（非主动关闭、非 `4404`）进入失败处理。关闭码 `4404` → `onRoomStatus?.("ENDED")`、`status = "closed"`、不重连。
   - `onerror` 不单独计数，交给随后的 `onclose`（若调用 `ws.close()` 确保触发 onclose；测试 FakeWebSocket 需实现）。
   - 失败处理：清理 socket/定时器，`attemptRef.current += 1`；若 `attemptRef.current >= maxFailures`（默认 3）→ `status = "degraded"`、`onDegraded?.()`、启动轮询（同 1）；否则 `status = "connecting"`，`setTimeout(retry, computeReconnectDelay(attemptRef.current - 1))`。`retry` 先 `fetchLatest(lastMessageIdRef.current)` 补洞并 merge，再 `requestTicket()` + 建新连。
   - 卸载/`roomId` 变化时清理所有定时器并关闭 socket（标记 `disposed`，不触发重连/降级回调）。
4. **发送**：
   - `sendChat(content)`：仅当 `socketRef.current?.readyState === 1` 时可用；`clientMsgId` 用 `createRandomId()`；`dispatch({type:"optimistic", item:{clientMsgId, content, createdAt: new Date().toISOString()}})`；启动 `chatTimeoutMs` 定时器，超时仍未确认则 `dispatch({type:"send-failed"})` 并 `onChatTimeout?.(content, clientMsgId)`；`ws.send(encodeLiveClientFrame({type:"chat", data:{content, clientMsgId}}))`；`send` 抛错则清定时器、`dispatch(send-failed)` 并返回 `false`。返回 `true`。
   - `confirmFallback(clientMsgId, message)`：清对应定时器、`dispatch({type:"ack", clientMsgId, message})`、更新 cursor。
   - `failChat(clientMsgId)`：清定时器、`dispatch({type:"send-failed", clientMsgId})`。
   - 定时器/Pending 映射用 `useRef(new Map<string, ReturnType<typeof setTimeout>>())`，确认/失败/卸载时清理。
5. 竞态：`attemptRef` 只在收到 `ready` 时清零，因此「连接成功立即被服务端关闭」会连续计数直至降级；每次重试前检查 `disposed` 与 `roomId` 未变。

- [ ] **Step 1: 写失败测试**

`use-live-room-socket.test.ts`（`renderHook` + `act` + `vi.useFakeTimers()`；用 `vi.hoisted` 或类内静态数组实现 `FakeWebSocket`）：
```ts
import { act, renderHook } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

class FakeWebSocket {
  static OPEN = 1;
  static CLOSED = 3;
  static instances: FakeWebSocket[] = [];
  readyState = 0;
  url: string;
  sent: string[] = [];
  onopen: (() => void) | null = null;
  onmessage: ((event: { data: string }) => void) | null = null;
  onerror: ((event: unknown) => void) | null = null;
  onclose: ((event: { code: number }) => void) | null = null;
  constructor(url: string) { this.url = url; FakeWebSocket.instances.push(this); }
  send(data: string) { this.sent.push(data); }
  close(code = 1000) { this.readyState = 3; this.onclose?.({ code }); }
  // 测试助手：open(), receive(obj), serverClose(code)
}
```
用例（至少）：
1. **连接 + 历史 + 实时消息去重**：`fetchLatest` 返回 `[id=1]`，`requestTicket` 返回 `{ticket:"tk1", wsPath:"/ecom-live-realtime/ws?roomId=9"}`；触发 open + 发送 `ready`（online=5, sampleEvery=10）→ `status === "connected"`、`sampleEvery === 10`、`online === 5`、`onViewerCount` 被调用；发两次同 id 的 `message` → `messages` 只有一条；`FakeWebSocket.instances[0].url === "ws://localhost:3000/ecom-live-realtime/ws?roomId=9&ticket=tk1"`（给 `resolveLiveWsBase` 打桩或设置 `NEXT_PUBLIC_LIVE_WS_BASE`）。
2. **异常断开重连并补洞**：`connected` 后 `serverClose(1013)` → 推进 1000ms → `fetchLatest` 以 `afterId="1"` 被调用并返回 `[id=2]`；`requestTicket` 被再次调用；第二个 `FakeWebSocket` 建立；`ready` 后 `status === "connected"`。
3. **连续 3 次失败降级轮询**：每次 `requestTicket` 成功但新 socket 立刻 `serverClose(1013)`；推进 1s、2s 后第三次失败 → `status === "degraded"`、`onDegraded` 调用一次；再推进 3000ms → `fetchLatest` 被轮询调用且返回消息合并进 `messages`。
4. **4404 正常结束不重连**：连接后 `serverClose(4404)` → `status === "closed"`、推进 10s 后 `FakeWebSocket.instances` 仍只有 1 个、`onRoomStatus("ENDED")` 被调用。
5. **心跳与 pong 超时**：`ready` 后推进 25s → `sent` 含 `{"type":"ping",...}`；60s 无服务端帧 → 触发重连（`requestTicket` 次数增加或进入降级计数）。
6. **乐观发送、确认、错误、超时回退**：`sendChat("hi")` 返回 true 且 `pending` 有 1 条；服务端回 `message` 带同 `clientMsgId` → `pending` 清空且 `messages` 1 条；再次发送后服务端回 `error` frame（code RATE_LIMITED, 同 clientMsgId）→ `onChatError` 调用且 `pending` 清空；再次发送后推进 10000ms 无响应 → `onChatTimeout(content, clientMsgId)` 被调用且 `pending` 清空；未连接时 `sendChat` 返回 false。
7. **开关关闭**：`enabled:false` → 不创建 `FakeWebSocket`，`status === "degraded"`，推进 3000ms 轮询 `fetchLatest`。

- [ ] **Step 2: 运行测试确认失败**

Run: `npm test -- src/features/ecommerce/hooks/use-live-room-socket.test.ts`
Expected: 模块不存在/编译失败。

- [ ] **Step 3: 实现**

按 Interfaces 与行为细则实现。注意所有状态更新放在 `act` 可触发的事件回调里；effect 依赖 `[roomId, enabled]`，回调 ref 化或用 `useLatest` 避免重连。`window.WebSocket` 只在浏览器存在，测试必须注入 `WebSocketImpl`。

- [ ] **Step 4: 运行测试确认通过**

Run: `npm test -- src/features/ecommerce/hooks/use-live-room-socket.test.ts`
Expected: PASS。

- [ ] **Step 5: Commit**

```powershell
git -C $web add src/features/ecommerce/hooks
git -C $web commit -m "feat(live-realtime-web): add live room websocket hook with reconnect, catch-up and polling fallback"
```

---

### Task 5: 接入买家直播间 `shop-live-room.tsx`

**Files:**
- Modify: `src/features/shop/components/shop-live-room.tsx`

**Interfaces / 改动要点：**
- 删除本地 `messages` state、`lastMessageId` ref 与旧 3s 轮询 effect；保留 `POLL_INTERVAL = 3000` 供支付状态轮询使用，保留 `MAX_KEPT_MESSAGES` 仅在必要时删除（reducer 内部已按 200 截断）。
- 引入：
  ```ts
  import { useQueryClient } from "@tanstack/react-query";
  import { isLiveRealtimeEnabled } from "@/features/ecommerce/lib/live-socket";
  import { useLiveRoomSocket } from "@/features/ecommerce/hooks/use-live-room-socket";
  ```
- 页面内 `const isLive = room?.status === "LIVE";` 计算在 hook 调用之前（若现有顺序在后面，把它提前到 `const room = ...` 之后）。使用：
  ```ts
  const queryClient = useQueryClient();
  const realtimeEnabled = isLiveRealtimeEnabled() && isLive;
  const socket = useLiveRoomSocket({
    roomId,
    enabled: realtimeEnabled,
    onViewerCount: (online) => setViewers(online),
    onLike: (total) => setLikes(total),
    onRoomStatus: (status) => {
      if (status === "ENDED" || status === "LIVE") {
        void queryClient.invalidateQueries({ queryKey: ["shop", "live", roomId] });
      }
    },
    onProductPin: () => {
      void queryClient.invalidateQueries({ queryKey: ["shop", "live", roomId] });
    },
    onChatError: (_code, message) => toast.error(message),
    onChatTimeout: (content, clientMsgId) => {
      sendMessage.mutate({ content, clientMsgId });
    },
  });
  ```
  注意 `sendMessage` 在使用处之前用 `const sendMessage = useMutation(...)` 声明（放在 hook 之前，避免 TDZ；`useMutation` 的 `mutationFn` 接收 `{content, clientMsgId?}`）：
  ```ts
  const sendMessage = useMutation({
    mutationFn: (vars: { content: string; clientMsgId?: string }) =>
      liveApi.messages.post(roomId, { content: vars.content }),
    onSuccess: (created, vars) => {
      if (vars.clientMsgId) {
        socket.confirmFallback(vars.clientMsgId, created);
      } else {
        socket.mergeHistory([created]);
      }
    },
    onError: (error, vars) => {
      if (vars.clientMsgId) socket.failChat(vars.clientMsgId);
      toast.error(toApiError(error).message);
    },
  });
  ```
  `socket` 在 `sendMessage` 的闭包中引用，需先声明 `socket` 再声明 `sendMessage`；而 `socket` 的 `onChatTimeout` 又调用 `sendMessage.mutate` — 用 `const sendMessageRef = useRef<...>` 或在 `onChatTimeout` 里直接用 `liveApi.messages.post`？为避免循环依赖，可先声明 `socket`（`onChatTimeout` 里调用一个 `sendMessageRef.current?.mutate(...)`），再声明 `sendMessage` 并 `sendMessageRef.current = sendMessage`；或把 `mutationFn` 抽成普通函数 `sendMessageFallback(vars)` 用 `useMutation` 包装，`onChatTimeout` 调 `sendMessageFallbackRef`。推荐：
  ```ts
  const sendFallbackRef = useRef<((content: string, clientMsgId: string) => void) | null>(null);
  const socket = useLiveRoomSocket({ ..., onChatTimeout: (content, clientMsgId) => sendFallbackRef.current?.(content, clientMsgId) });
  const sendMessage = useMutation({ ... });
  sendFallbackRef.current = (content, clientMsgId) => sendMessage.mutate({ content, clientMsgId });
  ```
- 发送表单 `onSubmit`：
  ```ts
  const content = draft.trim();
  if (!content) return;
  setDraft("");
  if (socket.status === "connected" && socket.sendChat(content)) return;
  sendMessage.mutate({ content });
  ```
  （发送失败时保留草稿？乐观 UI 场景草稿先清空符合直觉；若 HTTP 失败在 `onError` toast 提示即可。）
- `POST /room/{id}/view` effect：仅在 `socket.status === "degraded"` 时调用（实时模式由 `ready`/`viewer-count` 驱动在线数），依赖 `[roomId, socket.status]`。
- 渲染：
  - 顶部房间信息行加状态标记：
    ```tsx
    {isLive && socket.status === "connected" && <Badge variant="success">实时已连接</Badge>}
    {isLive && socket.status === "degraded" && <Badge variant="warning">实时连接已降级</Badge>}
    ```
  - 互动区消息列表改为 `socket.messages.map(...)`，保留 `textStatusMeta(liveMessageTypeMap, item.type)` 与标签渲染；消息计数/overlay 用 `socket.messages`。
  - 消息列表末尾（或顶部按时间）渲染 `socket.pending`：
    ```tsx
    {socket.pending.map((item) => (
      <div key={item.clientMsgId} className="flex items-start gap-2 text-xs leading-5 opacity-60">
        <span className="text-[var(--color-text-tertiary)]">我</span>
        <span className="min-w-0 break-words">{item.content}</span>
        <span className="text-[10px] text-[var(--color-text-tertiary)]">发送中</span>
      </div>
    ))}
    ```
  - 其他（点赞按钮/排行榜/礼物/打赏弹窗/房间详情 15s 刷新）保持原样；`roomQuery.data?.room` 变为 ENDED 时由 `isLive` 自动切换 UI。
- 注意 hook 的 `enabled` 在 `room.status !== "LIVE"` 时为 false，会让 `status` 变 `degraded` 并启动轮询——这对 PENDING/ENDED 页面等价于旧行为（3s 增量拉取），可接受；但降级 Badge 用 `isLive && socket.status === "degraded"` 控制，所以不会在非直播状态误报。

- [ ] **Step 1: 编译与类型检查（先改后测）**

先按上述改动实现，再运行：
Run: `npm run typecheck`
Expected: PASS。

- [ ] **Step 2: 跑相关单测与 lint**

Run: `npm test -- src/lib/api/services/ecommerce.live.test.ts src/features/ecommerce/lib src/features/ecommerce/hooks`
Run: `npm run lint`
Expected: PASS。

- [ ] **Step 3: 手动核对**（代码审阅式）
- 确认页面不再有旧 `pull`/`setInterval(pull, POLL_INTERVAL)` 弹幕轮询（只有降级时 hook 内部轮询）。
- 确认 `liveApi.messages.post` 仍被 HTTP 回退路径调用；`like`/`tips` 仍走 HTTP。
- 确认没有 `Number(id)` 转换，消息 key 为字符串 id；乐观 pending key 为 `clientMsgId`。

- [ ] **Step 4: Commit**

```powershell
git -C $web add src/features/shop/components/shop-live-room.tsx
git -C $web commit -m "feat(live-realtime-web): wire realtime websocket into the shop live room"
```

---

### Task 6: Playwright E2E：实时弹幕、断线重连补洞、降级轮询、乐观 UI

**Files:**
- Create: `e2e/shop-live-realtime.spec.ts`

**Interfaces / 测试基础设施：**
- 路由与鉴权：`page.context().addCookies([{ name: "access_token", value: "e2e-token", url: "http://localhost:3000" }])` 绕过 `src/proxy.ts` 的登录重定向；访问 `/zh-CN/shop/live/930000000000000301`（若 locale 重定向，使用 `waitForURL`；以实际 `src/i18n/routing.ts` 默认 locale 为准，也可用 `/shop/live/...` 并等待跳转）。
- HTTP mock：`await page.route("**/ecom-live/api/v1/live/**", handler)`，根据 `url.pathname` + method 返回 `{ code: 200, message: "success", data: ... }`：
  - `GET /ecom-live/api/v1/live/rooms/930000000000000301/detail` → `{ room: { id:"930000000000000301", roomNo:"LIVE-E2E", title:"E2E 直播间", status:"LIVE", anchorName:"主播", viewerCount:1, peakViewerCount:10, likeCount:3 }, products: [], pinnedProductId: null }`
  - `GET /ecom-live/api/v1/live/gift-catalog` → `[]`
  - `GET /ecom-live/api/v1/live/rooms/930000000000000301/tips/rank` → `[]`
  - `GET /ecom-live/api/v1/live/rooms/930000000000000301/messages` → 根据 `afterId` 返回历史/补洞消息（`?afterId` 存在时返回 `[补洞消息]`，否则 `[历史消息 id="930000000000000101", content="历史消息"]`）
  - `POST /ecom-live/api/v1/live/rooms/930000000000000301/ws-ticket` → `{ ticket: "ticket-" + counter++, expiresIn: 60, wsPath: "/ecom-live-realtime/ws?roomId=930000000000000301" }`
  - `POST .../messages` → 返回创建的消息（HTTP 回退用）
  - `POST .../view` → `1`
- WebSocket mock：使用 Playwright `page.routeWebSocket(/\/ecom-live-realtime\/ws/, ws => { ... })`（Playwright ≥1.48 内置；`ws.onMessage(msg => ...)` 收客户端帧，`ws.send(JSON.stringify(frame))` 推服务端帧；用 `ws.close({ code, reason })` 模拟异常关闭，若 API 为 `ws.close()` 带参差异按实际 @playwright/test 版本调整——先写测试跑一下确认 API）。连接建立后立即发 `ready` 帧：`{type:"ready", data:{roomId:"930000000000000301", online:2, serverTime:new Date().toISOString(), instanceId:"e2e", sampleEvery:1}}`。

- [ ] **Step 1: 写失败测试**（4 个用例）
  1. **`实时弹幕`**：mock WS 服务端在收到 ready 确认后主动推一条 `{type:"message", data:{id:"930000000000000102", roomId:"930000000000000301", userId:"u2", nickname:"观众B", content:"实时弹幕来了", type:"CHAT", createdAt:"2026-01-01T00:00:01"}}`；断言页面可见「历史消息」与「实时弹幕来了」，且可见「实时已连接」。
  2. **`断线重连补洞`**：首个 WS 连接发送 ready；随后服务端 `close({ code: 1013 })`；客户端重连时（第二个 WS 连接）断言 `fetchLatest` 请求带 `afterId=930000000000000101`（通过 `page.on("request")` 或 route handler 记录 query），route handler 返回补洞消息 `{id:"930000000000000103", content:"断线期间的消息"}`；断言页面出现「断线期间的消息」且第二个 WS 连接收到 ready；`waitForTimeout(1000)` 后断言至少两次 ws-ticket 请求。
  3. **`连续失败降级轮询`**：`page.routeWebSocket` 每次连接建立后立即 `close({ code: 1013 })`；断言页面最终出现「实时连接已降级」；之后轮询 `GET .../messages?afterId=...` 被调用并返回 `{id:"930000000000000104", content:"降级轮询消息"}`，断言该消息出现在页面。
  4. **`乐观 UI 与错误回执`**：mock WS 收到 `chat` 帧后不立即回显；在输入框输入「我的弹幕」并点击发送 → 立即断言页面出现「我的弹幕」与「发送中」；然后 WS 服务端发送 `{type:"message", data:{id:"930000000000000105", content:"我的弹幕", clientMsgId: 捕获到的 clientMsgId, type:"CHAT", userId:"u1", nickname:"我"}}` → 断言「发送中」消失且「我的弹幕」只出现一次；再发送「坏消息」，服务端回 `{type:"error", data:{code:"MESSAGE_BLOCKED", message:"消息包含敏感词", clientMsgId}}` → 断言 `toast` 文案「消息包含敏感词」可见且「发送中」消失。
  - 若 `page.routeWebSocket` 在本版本不支持自定义关闭码或对 `ws.close` 行为不稳定，可退而使用 `page.addInitScript` 注入一个可编程的 `FakeWebSocket`（记录到 `window.__e2eWs`）来驱动相同的四个场景；计划实现者选择更稳定的一种，但用例语义不变。

- [ ] **Step 2: 运行测试确认失败/通过迭代**

Run: `npx playwright test e2e/shop-live-realtime.spec.ts --project=chromium`
Expected: 初次失败（功能未完成或选择器不稳定）；按实际 DOM 调整后全绿。注意页面 SSR 已由 `npm run dev` 启动（`playwright.config.ts` 的 webServer）；首次运行需 `npx playwright install chromium`。

- [ ] **Step 3: 若为 dev 环境需要，在测试内临时设置 `NEXT_PUBLIC_LIVE_WS_BASE`**：`resolveLiveWsBase()` 在 jsdom/browser 默认取 `ws://localhost:3000`，`page.routeWebSocket` 匹配 `/\/ecom-live-realtime\/ws/` 即可拦截，无需改 dev server 启动参数；如遇到 WebSocket 未被拦截，改用直接构造 `ws://localhost:8761` 或注入构造器。

- [ ] **Step 4: Commit**

```powershell
git -C $web add e2e/shop-live-realtime.spec.ts
git -C $web commit -m "test(live-realtime-web): cover realtime chat, reconnect catch-up, fallback polling and optimistic ui"
```

---

### Task 7: 冒烟脚本、压测脚本与容量报告模板（本仓库）

**Files:**
- Create: `scripts/perf/live-realtime/smoke.mjs`
- Create: `scripts/perf/live-realtime/live-ws.js`
- Create: `scripts/perf/live-realtime/README.md`
- Create: `docs/operations/LIVE_REALTIME_LOAD_TEST.md`
- Modify: `AGENTS.md`（在 Agent integration / 端口说明附近加一行指向脚本与文档，可选）

**Interfaces:**
- `scripts/perf/live-realtime/smoke.mjs`（Node ≥ 22，使用全局 `fetch` 与 `WebSocket`，无依赖）：
  - 环境变量：`API_BASE`（默认 `http://localhost:8761` 或直连 `http://localhost:8309`；需按部署选择）、`WS_BASE`（默认 `ws://localhost:8310`）、`ROOM_ID`、`JWT`、`TENANT_ID`、`SECOND_JWT`（第二个用户，可选；缺省用同一 JWT）。
  - 流程：用户 A `POST ${API_BASE}/ecom-live/api/v1/live/rooms/${ROOM_ID}/ws-ticket`（Header `Authorization: Bearer ${JWT}`、`X-Tenant-Id`）取票 → `new WebSocket(${WS_BASE}/ws?roomId=${ROOM_ID}&ticket=${ticket})`，等待 `ready`；用户 B 同样取票建连等待 `ready`；A 发送 `{"type":"chat","data":{"content":"smoke-"+Date.now(),"clientMsgId":"smoke-1"}}`；断言 B 在 3s 内收到 `type=message` 且 `content` 包含该文本；A 发送 ping 断言收到 pong；B 以 `4404` 场景可选（跳过）。输出 `SMOKE OK` 并以 0 退出；任何超时/错误打印原因以 1 退出。
- `scripts/perf/live-realtime/live-ws.js`（k6 脚本，`import ws from 'k6/ws'; import http from 'k6/http'; import { check, sleep } from 'k6'; import { Trend, Rate, Counter } from 'k6/metrics';`）：
  - 环境变量：`API_BASE`、`WS_BASE`、`ROOM_ID`、`JWT`、`TENANT_ID`、`CHAT_EVERY_MS`（0 表示只收不发）、`SAMPLE_RATE` 等；k6 option 通过 `VUS`/`DURATION` 环境变量或 scenario 覆盖（`export const options = { scenarios: { ... } }` 支持 `env.VUS`、`env.DURATION` 与 `env.VUS` 分档：`ROOM_10K`/`ROOM_30K`/`ROOM_50K` 也可以用不同 scenario 的 `exec` 或外部 shell 多次执行并传 `VUS`；计划采用 `options = { vus: Number(__ENV.VUS || 100), duration: __ENV.DURATION || '1m', thresholds: { ws_connect_failed: ['rate<0.01'], chat_latency: ['p(99)<200'] } }`，把大 VU 数由外部 `k6 run -e VUS=10000` 或多个 k6 实例分片执行，脚本内部 `__VU`/`__ITER` 生成唯一 `clientMsgId`/`content`，客户端 `chat` 后通过匹配收到同 `content` 的广播帧计算 `chat_latency` Trend；同时记录 `ws_connecting`、`ws_session_duration`、`ws_msgs_received` Counter、`ws_errors` Rate）。
  - 每个 VU 的 `setup`/default 里用 `http.post(`${API_BASE}/ecom-live/api/v1/live/rooms/${ROOM_ID}/ws-ticket`, null, { headers: { Authorization: `Bearer ${JWT}`, "X-Tenant-Id": TENANT_ID } })` 取票（若 HTTP 返回 401/429 记失败并 `sleep` 重试一次），再 `ws.connect(`${WS_BASE}/ws?roomId=${ROOM_ID}&ticket=${ticket}`)`；收到 `ready` 后按 `CHAT_EVERY_MS` 间隔 `socket.send(JSON.stringify({type:"chat", data:{content, clientMsgId}}))`；每 25s 发 ping；`socket.on('close', () => {})`；`socket.setTimeout(() => socket.close(), DURATION + 1000)`。
  - 脚本头部注释给出三档执行命令（单房间 1 万/3 万/5 万连接、50/100 条/秒弹幕、1 万连接重连风暴：可在外部同时启动 N 个 k6 实例或 k6 operator，脚本本身只按 VU 数扩展）。
- `scripts/perf/live-realtime/README.md`：环境准备（`ecom-live` + `ecom-live-realtime` + `platform-gateway` + Redis）、如何取 JWT / 创建 LIVE 房间 / 造数据、`smoke.mjs` 用法、k6 安装与三档场景命令、观察指标（`live.realtime.*`、`live.*`、Redis `INFO`/Pub/Sub 延迟）、已知限制（k6 单实例 5 万连接需调高 ulimit；k6 WebSocket 连接是协程，建议分片部署）。
- `docs/operations/LIVE_REALTIME_LOAD_TEST.md`：压测目标与 SLO（引用 spec §12：单房间 1/3/5 万连接，50/100 条/s 弹幕 p99<200ms，1 万连接同时重连 2 分钟内恢复，滚动重启不丢 HTTP 业务）；场景表；采集项（每节点 CPU/内存/连接数/发布延迟、Redis CPU/内存/单分片吞吐、网关 WS 连接数）；结果记录模板（日期、版本、环境、并发、p50/p99、错误率、结论、是否触发切换 Kafka 阈值）；验收清单（安全验收：票据一次性/过期/房间不匹配/Origin 拒绝/连接上限/内部接口无签名 401 或 403/商城令牌访问管理端 403）。

- [ ] **Step 1: 创建脚本与文档**（无需跑单测）
- [ ] **Step 2: 静态检查**

Run: `node --check scripts/perf/live-realtime/smoke.mjs`
Expected: 语法通过；`node --check scripts/perf/live-realtime/live-ws.js` 对 ESM/import 可能报错（k6 运行时模块），可跳过或只做文本审阅。
Run: `python scripts/ci/check_port_conflicts.py` 确认 8310 端口配置未受影响。

- [ ] **Step 3: 本地联调冒烟（需要 Phase 1/2 服务与 Redis 运行）**

启动顺序：infra（PostgreSQL/Redis/Nacos）→ gateway → auth → system → ecom-live → ecom-live-realtime。用 `scripts/db/seed` 的数据或管理端创建 LIVE 房间，从登录响应取 JWT 与 `X-Tenant-Id`；按 `README.md` 运行 `smoke.mjs`。若环境在本机不可用，记录为待执行并在交付说明中标注未执行的验证与原因（遵循 verification-before-completion，不能声称已通过）。

- [ ] **Step 4: Commit**

```powershell
git add scripts/perf/live-realtime docs/operations/LIVE_REALTIME_LOAD_TEST.md AGENTS.md
git commit -m "feat(live-realtime): add smoke, k6 load test scripts and capacity report template"
```

---

### Task 8: 前端全量校验

- [ ] **Step 1: 运行 Web 仓库门禁**

```powershell
cd D:\ProgramProject\cognora-aura-web
npm run typecheck
npm run lint
npm test
npx playwright test e2e/shop-live-realtime.spec.ts --project=chromium
```
Expected: 全部 PASS（若已有存量用例失败，记录失败清单与本改动无关的证据，不掩盖新失败）。

- [ ] **Step 2: 若 `npm run build` 在本地可行（Next 16 构建）**

Run: `npm run build`
Expected: 构建成功（如因环境变量/网络问题失败，记录原因）。

- [ ] **Step 3: 提交**（若无额外改动则跳过；有修复则 `git -C $web commit -m "fix(live-realtime-web): ..."`）

---

## 完成标准（Phase 3）

- `cognora-aura-web` 分支 `feat/live-realtime-web`（基于 `origin/feat/shop-shadcn`）包含：`live-socket.ts`、`live-chat-state.ts`、`use-live-room-socket.ts` 及单测；`shop-live-room.tsx` 已接入实时客户端，实时模式显示「实时已连接」，降级显示「实时连接已降级」，乐观消息带「发送中」并可被确认/失败/超时回退。
- Vitest 覆盖去重、排序、截断、重连补洞、3 次失败降级轮询、心跳/pong 超时、乐观发送确认/错误/超时；Playwright 覆盖实时弹幕、断线重连补洞、降级轮询、乐观 UI。
- `scripts/perf/live-realtime/` 含 `smoke.mjs`、`live-ws.js`、`README.md`；`docs/operations/LIVE_REALTIME_LOAD_TEST.md` 含压测场景、SLO、结果模板与安全验收清单。
- 本地联调（如环境可用）已跑通 `smoke.mjs` 并记录结果；未执行项在汇总中明确标注。

## 后续（不在 P0 实施范围）

- 两节点集群互通/杀节点无感重连/滚动重启的集成验证与 1/3/5 万连接正式压测数据（文档已给出方法与模板）。
- 若压测超过 Redis 单分片阈值再评估 Kafka 总线替换（事件模型不变）。
- 管理端直播 5 个页面实时化、回放/连麦/弹幕审核队列等 P1/P2 能力。
