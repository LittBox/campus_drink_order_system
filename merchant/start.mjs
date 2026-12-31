// Zero-dependency launcher for the bundled Vue build.
import http from "node:http";
import { readFile } from "node:fs/promises";
import { extname, resolve, sep } from "node:path";
import { fileURLToPath } from "node:url";
const root = fileURLToPath(new URL("./dist/", import.meta.url));
const port = 8082;
const mime = {
  ".js": "text/javascript",
  ".css": "text/css",
  ".html": "text/html; charset=utf-8",
  ".png": "image/png",
  ".svg": "image/svg+xml",
  ".woff2": "font/woff2",
};
const target = new URL(
  process.env.VITE_BACKEND_TARGET || "http://127.0.0.1:8080",
);
http
  .createServer(async (req, res) => {
    try {
      const path = decodeURIComponent(req.url.split("?")[0]);
      if (path.startsWith("/api/")) {
        if (
          req.headers.origin &&
          new URL(req.headers.origin).host !== req.headers.host
        ) {
          res.writeHead(403).end();
          return;
        }
        const proxy = http.request(
          {
            host: target.hostname,
            port: target.port || 80,
            path: req.url,
            method: req.method,
            headers: { ...req.headers, host: target.host },
          },
          (r) => {
            res.writeHead(r.statusCode, r.headers);
            r.pipe(res);
          },
        );
        proxy.on("error", () => {
          if (!res.headersSent)
            res.writeHead(502, { "content-type": "application/json" });
          res.end(JSON.stringify({ message: "请先启动 8080 后端" }));
        });
        req.pipe(proxy);
        return;
      }
      const file = resolve(root, "." + (path === "/" ? "/index.html" : path));
      if (!file.startsWith(root) || !mime[extname(file)]) throw Error();
      const data = await readFile(file);
      res.writeHead(200, {
        "Content-Type": mime[extname(file)],
        "Cache-Control": "no-cache",
      });
      res.end(data);
    } catch {
      res.writeHead(404).end();
    }
  })
  .listen(port, "127.0.0.1", () => console.log("http://127.0.0.1:" + port));
