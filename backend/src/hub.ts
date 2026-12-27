import type { WebSocket } from "ws";
import type { WsMessage } from "./types.js";

/**
 * In-process pub/sub of app WebSocket connections, keyed by userId.
 * For multi-instance deployments swap this for Redis pub/sub (same interface).
 */
export class Hub {
  private sockets = new Map<string, Set<WebSocket>>();

  add(userId: string, ws: WebSocket): void {
    let set = this.sockets.get(userId);
    if (!set) this.sockets.set(userId, (set = new Set()));
    set.add(ws);
    ws.on("close", () => {
      set!.delete(ws);
      if (set!.size === 0) this.sockets.delete(userId);
    });
  }

  broadcast(userId: string, msg: WsMessage): void {
    const set = this.sockets.get(userId);
    if (!set) return;
    const data = JSON.stringify(msg);
    for (const ws of set) {
      if (ws.readyState === ws.OPEN) ws.send(data);
    }
  }

  count(userId: string): number {
    return this.sockets.get(userId)?.size ?? 0;
  }

  closeAll(): void {
    for (const set of this.sockets.values()) for (const ws of set) ws.close();
    this.sockets.clear();
  }
}
