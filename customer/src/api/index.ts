import axios from "axios";
import { createApi } from "./client";
const http = axios.create({ timeout: 10000 });
export const api = createApi(
  async (request) => (await http.request(request)).data,
);
export function message(e: unknown): string {
  if (axios.isAxiosError(e)) {
    const body = e.response?.data;
    return (
      (typeof body?.message === "string" && body.message) ||
      (e.response
        ? `接口请求失败（HTTP ${e.response.status}）`
        : "无法连接服务器，请检查后端服务")
    );
  }
  return e instanceof Error ? e.message : "请求失败";
}
