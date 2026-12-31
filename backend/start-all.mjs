// Start sibling packages after the API is ready. No npm install required.
import { spawn } from "node:child_process";
import { existsSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { join, resolve, basename } from "node:path";
import { setTimeout as wait } from "node:timers/promises";
import { createServer } from "node:net";
const here = fileURLToPath(new URL(".", import.meta.url));
const folders = ["customer", "merchant"].map((name) => {
  const candidates = [
    resolve(here, "..", name),
    resolve(here, "..", name, name),
    ...(basename(resolve(here,"..")).startsWith("backend") ? [resolve(here,"../..",name,name)] : []),
  ];
  const dir = candidates.find(
    (dir) =>
      existsSync(join(dir, "start.mjs")) &&
      existsSync(join(dir, "dist/index.html")),
  );
  if (!dir)
    throw Error(
      "找不到 " +
        name +
        "，请把 backend、customer 和 merchant 三个目录放在一起，或分别启动。",
    );
  return dir;
});
const jobs = [];
let stopping = false;
function stop(exitStatus) {
  if (stopping) return;
  stopping = true;
  process.exitCode = exitStatus;
  for (const job of jobs) if (job.exitCode === null) job.kill();
}
function launch(command, args, cwd) {
  const child = spawn(command, args, { cwd, stdio: "inherit" });
  jobs.push(child);
  child.on("error", (e) => {
    console.error("启动失败，请检查 Java 21 和 Node.js 环境", e.message);
    stop(1);
  });
  child.on("exit", (code) => {
    if (!stopping) {
      console.error("服务已停止", command, code);
      stop(code || 1);
    }
  });
}
for (const sig of ["SIGINT", "SIGTERM"]) process.on(sig, () => stop(0));
try {
  for (const port of [8080, 8081, 8082])
    await new Promise((ok, fail) => {
      const server = createServer();
      server.once("error", () => fail(Error("请先释放端口 " + port)));
      server.listen(port, "127.0.0.1", () => server.close(ok));
    });
  launch("java", ["-Dfile.encoding=UTF-8", "-jar", "tea.jar"], here);
  let ready = false;
  for (let i = 0; i < 100 && !stopping; i++) {
    await wait(750);
    try {
      const res = await fetch("http://127.0.0.1:8080/api/menu/drinks", {
        signal: AbortSignal.timeout(1500),
      });
      if (res.ok && Array.isArray(await res.json())) {
        ready = true;
        break;
      }
    } catch {}
  }
  if (!stopping && !ready) throw Error("后端未就绪，请查看上面的启动日志。");
  if (!stopping) {
    for (const dir of folders) launch(process.execPath, ["start.mjs"], dir);
    console.log("顾客端 http://127.0.0.1:8081  商家端 http://127.0.0.1:8082");
    console.log("店员登录码见上方 Staff code。按 Ctrl+C 一起停止。");
  }
} catch (e) {
  console.error(e.message);
  stop(1);
}
